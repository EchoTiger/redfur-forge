package com.fissal.forge.relay

import com.fissal.forge.auth.CredentialRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Zero-bloat HttpURLConnection client for the 24/7 Fissal Forge Control Plane
 * (`https://forge.ech-o.net` or configured LAN/Tailscale Gateway).
 */
class FissalForgeApiClient(private val authVault: RelayAuthVault) {

    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    internal val patchJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

    private fun isAllowedServerUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (scheme == "https") return true
        return scheme == "http" && (host == "localhost" || host == "127.0.0.1")
    }

    private fun extractErrorMessage(raw: String, fallbackCode: Int): String {
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val errEl = parsed?.get("error")
        val msg = when (errEl) {
            is JsonPrimitive -> errEl.contentOrNull
            is JsonObject -> (errEl["message"] as? JsonPrimitive)?.contentOrNull
                ?: (errEl["error"] as? JsonPrimitive)?.contentOrNull
                ?: errEl.toString()
            else -> (parsed?.get("reason") as? JsonPrimitive)?.contentOrNull
        } ?: raw.take(200).ifBlank { "HTTP $fallbackCode" }
        return CredentialRedactor.sanitizeDiagnostic(msg, 180)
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
            require(isAllowedServerUrl(base)) {
                "Relay server URL must use HTTPS (except localhost/127.0.0.1)."
            }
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
            val serverForgeBase = data.forgeBaseUrl.trim().trimEnd('/').ifBlank { base }
            val expectedHost = runCatching { URI(base).host?.lowercase() }.getOrNull()
            val returnedHost = runCatching { URI(serverForgeBase).host?.lowercase() }.getOrNull()
            val validReturnedBase = isAllowedServerUrl(serverForgeBase) && returnedHost != null && (
                returnedHost == expectedHost ||
                    returnedHost == "ech-o.net" ||
                    returnedHost.endsWith(".ech-o.net")
                )
            val finalBase = if (validReturnedBase) serverForgeBase else base
            authVault.saveSession(
                baseUrl = finalBase,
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
            require(isAllowedServerUrl(base)) {
                "Relay server URL must use HTTPS (except localhost/127.0.0.1)."
            }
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
                error(extractErrorMessage(raw, 401))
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
                "${authVault.currentBaseUrl()}/api/v1/forge/projects/${enc(projectId)}",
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
                    error(extractErrorMessage(raw, 400))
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
                "${authVault.currentBaseUrl()}/api/v1/forge/projects/${enc(projectId)}/entities",
                body.toString(),
                authVault.currentBearerToken()
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(extractErrorMessage(raw, 400))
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
                put("visual_bible", patchJson.encodeToJsonElement(VisualBibleDto.serializer(), visualBible))
                put("voice_profile", patchJson.encodeToJsonElement(VoiceProfileDto.serializer(), voiceProfile))
            }
            val raw = executeJson(
                "PATCH",
                "${authVault.currentBaseUrl()}/api/v1/forge/entities/${enc(entityId)}",
                body.toString(),
                authVault.currentBearerToken()
            )
            val obj = json.parseToJsonElement(raw).jsonObject
            if (obj["ok"]?.jsonPrimitive?.content != "true") {
                error(extractErrorMessage(raw, 400))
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
                    "${authVault.currentBaseUrl()}/api/v1/forge/projects/${enc(projectId)}/shots",
                    body.toString(),
                    authVault.currentBearerToken()
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(extractErrorMessage(raw, 400))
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
                error(extractErrorMessage(raw, 400))
            }
            json.decodeFromJsonElement(ForgeRenderJobDto.serializer(), obj["job"]!!)
        }
    }

    suspend fun cancelRenderJob(jobId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            executeJson("DELETE", "${authVault.currentBaseUrl()}/api/v1/forge/render-jobs/${enc(jobId)}", null, authVault.currentBearerToken())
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
            val qs = if (!projectId.isNullOrBlank()) "?project_id=${enc(projectId)}" else ""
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
                    "${authVault.currentBaseUrl()}/api/v1/forge/copilot/threads/${enc(tid)}/message",
                    body.toString(),
                    authVault.currentBearerToken()
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(extractErrorMessage(raw, 400))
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
                    put("async", true)
                }
                val raw = executeJson(
                    "POST",
                    "${authVault.currentBaseUrl()}/api/v1/forge/copilot/plans/${enc(planId)}/execute",
                    body.toString(),
                    authVault.currentBearerToken(),
                    readTimeoutMs = 60_000
                )
                val obj = json.parseToJsonElement(raw).jsonObject
                val planEl = obj["plan"] ?: error(extractErrorMessage(raw, 400))
                json.decodeFromJsonElement(CopilotPlanDto.serializer(), planEl)
            }
        }

    suspend fun cancelCopilotPlan(planId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            executeJson(
                "POST",
                "${authVault.currentBaseUrl()}/api/v1/forge/copilot/plans/${enc(planId)}/cancel",
                "{}",
                authVault.currentBearerToken()
            )
            Unit
        }
    }

    suspend fun uploadLocalFileToProject(
        file: File,
        projectId: String?,
        entityId: String?,
        bindAs: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.length() in 1L..(60L * 1024L * 1024L)) {
                "File must exist and be under 60 MB for mobile Relay upload"
            }
            val params = mutableListOf("filename=${enc(file.name)}", "pinned=true")
            if (!projectId.isNullOrBlank()) params += "project_id=${enc(projectId)}"
            if (!entityId.isNullOrBlank()) params += "entity_id=${enc(entityId)}"
            if (!bindAs.isNullOrBlank()) params += "bind_as=${enc(bindAs)}"
            val urlStr = "${authVault.currentBaseUrl()}/api/v1/forge/assets/upload-stream?${params.joinToString("&")}"
            val bearer = authVault.currentBearerToken()
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 120_000
                instanceFollowRedirects = false
                doOutput = true
                setChunkedStreamingMode(64 * 1024)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/octet-stream")
                if (!bearer.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearer")
                }
            }
            try {
                file.inputStream().use { input ->
                    conn.outputStream.use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 401 && !bearer.isNullOrBlank()) error("HTTP 401: Session expired or revoked — reconnect in Settings")
                if (code !in 200..299) error("HTTP $code: ${extractErrorMessage(raw, code)}")
                val obj = json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.content != "true") {
                    error(extractErrorMessage(raw, code))
                }
                obj["asset"]?.jsonObject?.get("id")?.jsonPrimitive?.content ?: error("Missing uploaded asset ID")
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAssetToFile(assetId: String, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("${authVault.currentBaseUrl()}/api/v1/forge/assets/${enc(assetId)}/file")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 60_000
                instanceFollowRedirects = false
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
        "${authVault.currentBaseUrl()}/api/v1/forge/assets/${enc(assetId)}/file"

    fun assetThumbUrl(assetId: String): String =
        "${authVault.currentBaseUrl()}/api/v1/forge/assets/${enc(assetId)}/thumb"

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
            instanceFollowRedirects = false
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
            if (code == 401 && !bearer.isNullOrBlank()) error("HTTP 401: Session expired or revoked — reconnect in Settings")
            if (code !in 200..299) {
                error("HTTP $code: ${extractErrorMessage(text, code)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val TOKEN_REGEX = Regex("""^[A-Za-z0-9_-]{32,128}$""")
        private val PAIR_PATH_REGEX = Regex("""/pair/([A-Za-z0-9_-]{32,128})/?$""")

        private fun parseQueryMap(rawQuery: String?): Map<String, String> {
            if (rawQuery.isNullOrBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (part in rawQuery.split("&")) {
                val eq = part.indexOf("=")
                if (eq <= 0) continue
                val k = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrDefault(part.substring(0, eq))
                val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault(part.substring(eq + 1))
                out[k] = v
            }
            return out
        }

        fun isTrustedRelayBaseUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (scheme == "https") return true
            return scheme == "http" && (host == "localhost" || host == "127.0.0.1")
        }

        fun parsePairingInput(rawInput: String, fallbackBaseUrl: String = RelayAuthVault.DEFAULT_FORGE_BASE_URL): Pair<String, String> {
            val fallback = RelayAuthVault.normalizeBaseUrl(fallbackBaseUrl)
            val withoutFragment = rawInput.trim().substringBefore("#").trim()
            if (withoutFragment.isBlank()) return fallback to ""

            // Direct standalone token
            if (TOKEN_REGEX.matches(withoutFragment)) {
                return fallback to withoutFragment
            }

            val uri = runCatching { URI(withoutFragment) }.getOrNull() ?: return fallback to ""
            val scheme = uri.scheme?.lowercase().orEmpty()
            val queryParams = parseQueryMap(uri.rawQuery)
            val rawBaseParam = queryParams["baseUrl"]?.takeIf { it.isNotBlank() }?.let { RelayAuthVault.normalizeBaseUrl(it) }
            val resolvedBase = if (rawBaseParam != null) {
                if (scheme == "redfurforge" && !isTrustedRelayBaseUrl(rawBaseParam)) {
                    return fallback to ""
                }
                rawBaseParam
            } else {
                fallback
            }

            val qTok = queryParams["token"]?.trim().orEmpty()
            if (TOKEN_REGEX.matches(qTok)) {
                return resolvedBase to qTok
            }

            val pTok = PAIR_PATH_REGEX.find(uri.rawPath.orEmpty())?.groupValues?.getOrNull(1).orEmpty()
            if (TOKEN_REGEX.matches(pTok)) {
                return resolvedBase to pTok
            }

            return resolvedBase to ""
        }
    }
}
