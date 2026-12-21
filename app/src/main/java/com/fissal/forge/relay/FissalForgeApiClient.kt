package com.fissal.forge.relay

import android.util.Base64
import com.fissal.forge.auth.CredentialRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Zero-bloat HttpURLConnection client for the 24/7 Fissal Forge Control Plane
 * (`https://forge.ech-o.net/api/v1/forge` or LAN/Tailscale Gateway).
 */
class FissalForgeApiClient(private val authVault: RelayAuthVault) {

    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    suspend fun redeemPairingLink(
        gatewayBaseUrl: String,
        rawPairLinkOrToken: String,
        deviceName: String
    ): Result<RelayConnectionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val (resolvedBase, cleanToken) = parsePairingInput(rawPairLinkOrToken, gatewayBaseUrl)
            if (cleanToken.isBlank()) {
                error("Paste a valid pairing link or tap Open ech-o.net/pair first.")
            }
            val base = RelayAuthVault.normalizeBaseUrl(resolvedBase)
            val payload = buildJsonObject {
                put("token", cleanToken)
                put("pairUrl", rawPairLinkOrToken.trim())
                put("deviceName", deviceName.take(80))
            }
            val raw = executeJson("POST", "$base/api/v1/identity/mobile-pair/redeem", payload.toString(), bearer = null)
            val parsed = json.decodeFromString<PairRedeemResponseDto>(raw)
            val data = parsed.data
            if (!parsed.ok || data == null || data.token.isBlank()) {
                error(parsed.errorMessage() ?: "Pairing link rejected")
            }
            authVault.saveSession(
                baseUrl = data.forgeBaseUrl.ifBlank { base },
                userId = data.user?.userId ?: "family",
                displayName = data.user?.displayName ?: "Household",
                role = data.user?.role ?: "family",
                deviceId = data.device?.id,
                bearerToken = data.token
            )
        }
    }

    suspend fun loginWithPin(
        gatewayBaseUrl: String,
        profileOrEmail: String,
        passcode: String
    ): Result<RelayConnectionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val base = RelayAuthVault.normalizeBaseUrl(gatewayBaseUrl)
            val payload = buildJsonObject {
                put("identifier", profileOrEmail.trim())
                put("email", profileOrEmail.trim())
                put("passcode", passcode.trim())
            }
            val raw = executeJson("POST", "$base/api/auth/login", payload.toString(), bearer = null)
            val obj = json.parseToJsonElement(raw).jsonObject
            val ok = obj["ok"]?.jsonPrimitive?.content == "true" || obj["authenticated"]?.jsonPrimitive?.content == "true"
            val token = obj["token"]?.jsonPrimitive?.content.orEmpty()
            if (!ok || token.isBlank()) {
                val msg = obj["error"]?.jsonPrimitive?.content ?: "Login failed"
                error(CredentialRedactor.sanitizeDiagnostic(msg))
            }
            val u = obj["user"]?.jsonObject
            authVault.saveSession(
                baseUrl = base,
                userId = u?.get("userId")?.jsonPrimitive?.content ?: profileOrEmail.trim(),
                displayName = u?.get("displayName")?.jsonPrimitive?.content ?: profileOrEmail.trim(),
                role = u?.get("role")?.jsonPrimitive?.content ?: "family",
                deviceId = null,
                bearerToken = token
            )
        }
    }

    suspend fun fetchBootstrap(probeRtx: Boolean = false): Result<ForgeBootstrapDto> = withContext(Dispatchers.IO) {
        runCatching {
            val path = if (probeRtx) "/api/v1/forge/bootstrap?probe=1" else "/api/v1/forge/bootstrap"
            val raw = executeJson("GET", "${authVault.currentBaseUrl()}$path", null, authVault.currentBearerToken())
            json.decodeFromString<ForgeBootstrapDto>(raw)
        }
    }

    suspend fun fetchProjectDetail(projectId: String): Result<ForgeProjectDetailDto> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = executeJson(
                "GET",
                "${authVault.currentBaseUrl()}/api/v1/forge/projects/$projectId",
                null,
                authVault.currentBearerToken()
            )
            json.decodeFromString<ForgeProjectDetailDto>(raw)
        }
    }

    suspend fun createProject(name: String, description: String, visibility: String, artStyle: String): Result<ForgeProjectDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = buildJsonObject {
                    put("name", name.trim())
                    put("description", description.trim())
                    put("visibility", visibility)
                    put("world_bible", buildJsonObject { put("artStyle", artStyle.trim()) })
                }
                val raw = executeJson("POST", "${authVault.currentBaseUrl()}/api/v1/forge/projects", body.toString(), authVault.currentBearerToken())
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(obj["error"]?.jsonPrimitive?.content ?: "Failed to create project")
                }
                json.decodeFromJsonElement(ForgeProjectDto.serializer(), obj["project"]!!)
            }
        }

    suspend fun createEntity(
        projectId: String,
        entityType: String,
        name: String,
        summary: String,
        traits: String
    ): Result<ForgeEntityDto> = withContext(Dispatchers.IO) {
        runCatching {
            val body = buildJsonObject {
                put("entity_type", entityType)
                put("name", name.trim())
                put("summary", summary.trim())
                put("visual_bible", buildJsonObject {
                    put("traits", traits.trim())
                    put("promptFragment", traits.trim())
                })
            }
            val raw = executeJson(
                "POST",
                "${authVault.currentBaseUrl()}/api/v1/forge/projects/$projectId/entities",
                body.toString(),
                authVault.currentBearerToken()
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(obj["error"]?.jsonPrimitive?.content ?: "Failed to create entity")
            }
            json.decodeFromJsonElement(ForgeEntityDto.serializer(), obj["entity"]!!)
        }
    }

    suspend fun updateEntity(
        entityId: String,
        name: String,
        summary: String,
        visualBible: VisualBibleDto,
        voiceProfile: VoiceProfileDto
    ): Result<ForgeEntityDto> = withContext(Dispatchers.IO) {
        runCatching {
            val body = buildJsonObject {
                put("name", name.trim())
                put("summary", summary.trim())
                put("visual_bible", json.encodeToJsonElement(VisualBibleDto.serializer(), visualBible))
                put("voice_profile", json.encodeToJsonElement(VoiceProfileDto.serializer(), voiceProfile))
            }
            val raw = executeJson(
                "PATCH",
                "${authVault.currentBaseUrl()}/api/v1/forge/entities/$entityId",
                body.toString(),
                authVault.currentBearerToken()
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(obj["error"]?.jsonPrimitive?.content ?: "Failed to update entity")
            }
            json.decodeFromJsonElement(ForgeEntityDto.serializer(), obj["entity"]!!)
        }
    }

    suspend fun createShot(projectId: String, title: String, prompt: String, groundedEntityIds: List<String>): Result<ForgeShotDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = buildJsonObject {
                    put("title", title.trim().ifBlank { "Mobile Shot" })
                    put("prompt", prompt.trim())
                    put("grounded_entity_ids", buildJsonArray { groundedEntityIds.forEach { add(JsonPrimitive(it)) } })
                }
                val raw = executeJson(
                    "POST",
                    "${authVault.currentBaseUrl()}/api/v1/forge/projects/$projectId/shots",
                    body.toString(),
                    authVault.currentBearerToken()
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(obj["error"]?.jsonPrimitive?.content ?: "Failed to create shot")
                }
                json.decodeFromJsonElement(ForgeShotDto.serializer(), obj["shot"]!!)
            }
        }

    suspend fun submitRender(payload: JsonObject): Result<ForgeRenderJobDto> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = executeJson(
                "POST",
                "${authVault.currentBaseUrl()}/api/v1/forge/render",
                payload.toString(),
                authVault.currentBearerToken()
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(obj["error"]?.jsonPrimitive?.content ?: obj["reason"]?.jsonPrimitive?.content ?: "Render failed")
            }
            json.decodeFromJsonElement(ForgeRenderJobDto.serializer(), obj["job"]!!)
        }
    }

    suspend fun cancelRenderJob(jobId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            executeJson("DELETE", "${authVault.currentBaseUrl()}/api/v1/forge/render-jobs/$jobId", null, authVault.currentBearerToken())
            Unit
        }
    }

    suspend fun polishPrompt(
        projectId: String?,
        entityIds: List<String>,
        modality: String,
        prompt: String
    ): Result<PolishPromptResponseDto> = withContext(Dispatchers.IO) {
        runCatching {
            val body = buildJsonObject {
                if (!projectId.isNullOrBlank()) put("project_id", projectId)
                put("entity_ids", buildJsonArray { entityIds.forEach { add(JsonPrimitive(it)) } })
                put("modality", modality)
                put("prompt", prompt)
            }
            val raw = executeJson(
                "POST",
                "${authVault.currentBaseUrl()}/api/v1/forge/copilot/polish",
                body.toString(),
                authVault.currentBearerToken()
            )
            json.decodeFromString<PolishPromptResponseDto>(raw)
        }
    }

    suspend fun listCopilotThreads(projectId: String?): Result<List<CopilotThreadDto>> = withContext(Dispatchers.IO) {
        runCatching {
            val qs = if (!projectId.isNullOrBlank()) "?project_id=$projectId" else ""
            val raw = executeJson("GET", "${authVault.currentBaseUrl()}/api/v1/forge/copilot/threads$qs", null, authVault.currentBearerToken())
            val obj = json.parseToJsonElement(raw).jsonObject
            val arr = obj["threads"] as? JsonArray ?: JsonArray(emptyList())
            arr.map { json.decodeFromJsonElement(CopilotThreadDto.serializer(), it) }
        }
    }

    suspend fun sendDirectorMessage(threadId: String?, projectId: String?, message: String): Result<CopilotThreadDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tid = threadId?.takeIf { it.isNotBlank() } ?: "new"
                val body = buildJsonObject {
                    if (!projectId.isNullOrBlank()) put("project_id", projectId)
                    put("message", message.trim())
                }
                val raw = executeJson(
                    "POST",
                    "${authVault.currentBaseUrl()}/api/v1/forge/copilot/threads/$tid/message",
                    body.toString(),
                    authVault.currentBearerToken()
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(obj["error"]?.jsonPrimitive?.content ?: "Fissal Director error")
                }
                json.decodeFromJsonElement(CopilotThreadDto.serializer(), obj["thread"]!!)
            }
        }

    suspend fun executeCopilotPlan(planId: String, threadId: String, mode: String, allowCloud: Boolean): Result<CopilotPlanDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = buildJsonObject {
                    put("thread_id", threadId)
                    put("mode", mode)
                    put("allow_cloud_fallback", allowCloud)
                }
                val raw = executeJson(
                    "POST",
                    "${authVault.currentBaseUrl()}/api/v1/forge/copilot/plans/$planId/execute",
                    body.toString(),
                    authVault.currentBearerToken(),
                    readTimeoutMs = 240_000
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                val planEl = obj["plan"] ?: error(obj["error"]?.jsonPrimitive?.content ?: "Plan execution failed")
                json.decodeFromJsonElement(CopilotPlanDto.serializer(), planEl)
            }
        }

    suspend fun uploadLocalFileToProject(
        file: File,
        projectId: String?,
        entityId: String?,
        bindAs: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.length() in 1L..(40L * 1024L * 1024L)) {
                "File must exist and be under 40 MB for mobile Relay upload"
            }
            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val body = buildJsonObject {
                if (!projectId.isNullOrBlank()) put("project_id", projectId)
                if (!entityId.isNullOrBlank()) put("entity_id", entityId)
                if (!bindAs.isNullOrBlank()) put("bind_as", bindAs)
                put("filename", file.name)
                put("data_base64", b64)
                put("pinned", true)
            }
            val raw = executeJson(
                "POST",
                "${authVault.currentBaseUrl()}/api/v1/forge/assets/upload",
                body.toString(),
                authVault.currentBearerToken(),
                readTimeoutMs = 90_000
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(obj["error"]?.jsonPrimitive?.content ?: "Upload failed")
            }
            obj["asset"]?.jsonObject?.get("id")?.jsonPrimitive?.content ?: error("Missing uploaded asset ID")
        }
    }

    suspend fun downloadAssetToFile(assetId: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("${authVault.currentBaseUrl()}/api/v1/forge/assets/$assetId/file")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 60_000
                authVault.currentBearerToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                if (conn.responseCode !in 200..299) error("Download failed (HTTP ${conn.responseCode})")
                targetFile.parentFile?.mkdirs()
                conn.inputStream.use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                }
                targetFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun assetFileUrl(assetId: String): String =
        "${authVault.currentBaseUrl()}/api/v1/forge/assets/$assetId/file"

    fun assetThumbUrl(assetId: String): String =
        "${authVault.currentBaseUrl()}/api/v1/forge/assets/$assetId/thumb"

    private fun executeJson(
        method: String,
        urlStr: String,
        body: String?,
        bearer: String?,
        readTimeoutMs: Int = 35_000
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 401 && !bearer.isNullOrBlank()) error("Session expired or revoked — reconnect in Settings")
            if (text.isBlank() && code !in 200..299) error("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val QUERY_TOKEN_REGEX = Regex("""[?&]token=([A-Za-z0-9_-]{32,128})(?:&|$)""")
        private val QUERY_BASE_URL_REGEX = Regex("""[?&]baseUrl=([^&]+)""")
        private val PATH_TOKEN_REGEX = Regex("""(?:/pair/)?([A-Za-z0-9_-]{32,128})/?$""")

        fun parsePairingInput(rawInput: String, fallbackBaseUrl: String = RelayAuthVault.DEFAULT_FORGE_BASE_URL): Pair<String, String> {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return RelayAuthVault.normalizeBaseUrl(fallbackBaseUrl) to ""
            val queryBase = QUERY_BASE_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { encoded ->
                runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrNull()
            }?.takeIf { it.isNotBlank() }
            val resolvedBase = RelayAuthVault.normalizeBaseUrl(queryBase ?: fallbackBaseUrl)
            val queryTok = QUERY_TOKEN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            if (!queryTok.isNullOrBlank()) return resolvedBase to queryTok
            val pathTok = PATH_TOKEN_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            return resolvedBase to (pathTok ?: trimmed)
        }
    }
}
