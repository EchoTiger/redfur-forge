package com.fissal.forge.relay

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class RelayConnectionSummary(
    val baseUrl: String,
    val userId: String,
    val displayName: String,
    val role: String,
    val deviceId: String?,
    val connectedAtMs: Long
)

/**
 * Android Keystore-backed AES/GCM/NoPadding vault for the optional Fissal Forge Relay session.
 * Public/offline Redfur Forge users never write anything here; Relay bearer tokens never enter
 * Room, DataStore, exports, or diagnostics.
 */
class RelayAuthVault(context: Context) {

    @Serializable
    internal data class StoredRelayCredentials(
        val baseUrl: String,
        val userId: String,
        val displayName: String,
        val role: String,
        val deviceId: String? = null,
        val bearerToken: String,
        val connectedAtMs: Long = System.currentTimeMillis()
    )

    private val appContext = context.applicationContext
    private val vaultFile = File(File(appContext.filesDir, "auth_vault"), "relay_session.enc")
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    private var cachedCreds: StoredRelayCredentials? = null

    private val _connectionFlow = MutableStateFlow<RelayConnectionSummary?>(null)
    val connectionFlow: StateFlow<RelayConnectionSummary?> = _connectionFlow.asStateFlow()

    init {
        scope.launch {
            mutex.withLock {
                val loaded = runCatching { readLocked() }.getOrNull()
                cachedCreds = loaded
                _connectionFlow.value = loaded?.toSummary()
            }
        }
    }

    fun currentBearerToken(): String? = cachedCreds?.bearerToken?.takeIf { it.isNotBlank() }

    fun currentBaseUrl(): String = cachedCreds?.baseUrl?.trimEnd('/') ?: DEFAULT_FORGE_BASE_URL

    suspend fun saveSession(
        baseUrl: String,
        userId: String,
        displayName: String,
        role: String,
        deviceId: String?,
        bearerToken: String
    ): RelayConnectionSummary = mutex.withLock {
        val normalizedBase = normalizeBaseUrl(baseUrl)
        val creds = StoredRelayCredentials(
            baseUrl = normalizedBase,
            userId = userId.trim(),
            displayName = displayName.trim().ifBlank { userId.trim() },
            role = role.trim().ifBlank { "family" },
            deviceId = deviceId?.trim()?.takeIf { it.isNotBlank() },
            bearerToken = bearerToken.trim(),
            connectedAtMs = System.currentTimeMillis()
        )
        writeLocked(creds)
        cachedCreds = creds
        val summary = creds.toSummary()
        _connectionFlow.value = summary
        summary
    }

    suspend fun disconnectAndWipe() = mutex.withLock {
        cachedCreds = null
        _connectionFlow.value = null
        runCatching { if (vaultFile.exists()) vaultFile.delete() }
    }

    private fun writeLocked(creds: StoredRelayCredentials) {
        vaultFile.parentFile?.mkdirs()
        val plaintext = json.encodeToString(creds).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        vaultFile.writeBytes(combined)
        runCatching {
            Files.setPosixFilePermissions(vaultFile.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }

    private fun readLocked(): StoredRelayCredentials? {
        if (!vaultFile.exists() || vaultFile.length() < 16L) return null
        val bytes = vaultFile.readBytes()
        val ivLen = bytes[0].toInt() and 0xFF
        if (ivLen < 8 || bytes.size <= 1 + ivLen) return null
        val iv = bytes.copyOfRange(1, 1 + ivLen)
        val cipherText = bytes.copyOfRange(1 + ivLen, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(cipherText).toString(Charsets.UTF_8)
        return json.decodeFromString<StoredRelayCredentials>(plain)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun StoredRelayCredentials.toSummary() = RelayConnectionSummary(
        baseUrl = baseUrl,
        userId = userId,
        displayName = displayName,
        role = role,
        deviceId = deviceId,
        connectedAtMs = connectedAtMs
    )

    companion object {
        const val DEFAULT_FORGE_BASE_URL = "https://forge.ech-o.net"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "fissal_forge_relay_session_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return DEFAULT_FORGE_BASE_URL
            return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
