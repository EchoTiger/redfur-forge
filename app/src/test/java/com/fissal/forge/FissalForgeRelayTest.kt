package com.fissal.forge

import com.fissal.forge.auth.CredentialRedactor
import com.fissal.forge.data.local.RemoteForgeJobEntity
import com.fissal.forge.relay.FissalForgeApiClient
import com.fissal.forge.relay.ForgeBootstrapDto
import com.fissal.forge.relay.ForgeProjectDetailDto
import com.fissal.forge.relay.PairRedeemResponseDto
import com.fissal.forge.relay.PolishPromptResponseDto
import com.fissal.forge.relay.RelayAuthVault
import com.fissal.forge.ui.screens.universe.derivePairPortalUrlForHost
import com.fissal.forge.ui.screens.universe.htmlEscapeAttr
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FissalForgeRelayTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun normalizeBaseUrlAddsHttpsAndStripsTrailingSlashes() {
        assertEquals("https://forge.ech-o.net", RelayAuthVault.normalizeBaseUrl("forge.ech-o.net/"))
        assertEquals("https://forge.ech-o.net", RelayAuthVault.normalizeBaseUrl("  "))
        assertEquals("http://192.168.68.50:8092", RelayAuthVault.normalizeBaseUrl("http://192.168.68.50:8092///"))
    }

    @Test
    fun credentialRedactorStripsRelayBearerTokens() {
        val leaked = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig failed for https://forge.ech-o.net/api?token=secret123"
        val clean = CredentialRedactor.sanitizeDiagnostic(leaked)
        assertFalse(clean.contains("eyJhbGci"))
        assertFalse(clean.contains("secret123"))
        assertTrue(clean.contains("[REDACTED"))
    }

    @Test
    fun forgeBootstrapDtoDeserializesProjectsAndRtxStatus() {
        val raw = """
            {
              "ok": true,
              "user": {"userId": "echo", "displayName": "Echo", "role": "admin"},
              "rtx": {"online": true, "gpu": {"name": "RTX 5070 Ti", "vram_free_mb": 12288, "vram_total_mb": 16303, "temp_c": 44.5}},
              "projects": [{"id": "proj_1", "owner_user_id": "echo", "visibility": "private", "name": "Clockwork Sands", "entity_count": 3, "shot_count": 2}],
              "render_jobs": [{"id": "rjob_1", "modality": "compose", "status": "queued_for_wake", "progress": 0, "stage_message": "Standby"}]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<ForgeBootstrapDto>(raw)
        assertTrue(parsed.ok)
        assertEquals("echo", parsed.user?.userId)
        assertTrue(parsed.rtx?.online == true)
        assertEquals(1, parsed.projects.size)
        assertEquals("Clockwork Sands", parsed.projects[0].name)
        assertEquals("queued_for_wake", parsed.renderJobs[0].status)
    }

    @Test
    fun polishPromptResponseDeserializesCleanly() {
        val raw = """
            {
              "ok": true,
              "engine": "gemini-free:gemini-helium",
              "original": "fox tinkerer",
              "polished": "Ginger desert fox tinkerer in sunlit clockwork loft",
              "negative_polished": "blurry",
              "changes_summary": ["Added lighting"],
              "reasoning": "This one refined framing."
            }
        """.trimIndent()
        val parsed = json.decodeFromString<PolishPromptResponseDto>(raw)
        assertTrue(parsed.ok)
        assertEquals("fox tinkerer", parsed.original)
        assertEquals(1, parsed.changesSummary.size)
    }

    @Test
    fun remoteForgeJobIsActiveReflectsQueuedRunningAndWakeStates() {
        val base = RemoteForgeJobEntity(
            id = "j1", projectId = "p1", entityId = null, shotId = null,
            modality = "compose", backend = "rtx_local", status = "queued_for_wake",
            progress = 0, stageMessage = "", resultAssetId = null, error = null, createdAt = 1L
        )
        assertTrue(base.isActive)
        assertTrue(base.copy(status = "running").isActive)
        assertFalse(base.copy(status = "completed").isActive)
        assertFalse(base.copy(status = "failed").isActive)
    }

    @Test
    fun parsePairingInputExtractsTokenAndBaseUrlFromDeepLinksAndWebUrls() {
        val tok = "abcdefghijklmnopqrstuvwxyz0123456789ABCD"
        val deep = FissalForgeApiClient.parsePairingInput(
            "redfurforge://pair?token=$tok&baseUrl=https%3A%2F%2Fforge.ech-o.net"
        )
        assertEquals("https://forge.ech-o.net", deep.first)
        assertEquals(tok, deep.second)

        val web = FissalForgeApiClient.parsePairingInput("https://ech-o.net/pair/$tok")
        assertEquals("https://forge.ech-o.net", web.first)
        assertEquals(tok, web.second)

        val raw = FissalForgeApiClient.parsePairingInput(tok)
        assertEquals(tok, raw.second)
    }

    @Test
    fun pairRedeemResponseDecodesStructuredGatewayErrorObject() {
        val raw = """{"ok":false,"error":{"code":"REDEEM_FAILED","message":"This pairing link has expired."}}"""
        val parsed = json.decodeFromString<PairRedeemResponseDto>(raw)
        assertFalse(parsed.ok)
        assertEquals("This pairing link has expired.", parsed.errorMessage())
    }

    @Test
    fun parsePairingInputRejectsMissingTokenFragmentsAndInsecureDeepLinks() {
        val tok = "abcdefghijklmnopqrstuvwxyz0123456789ABCD"
        assertEquals("", FissalForgeApiClient.parsePairingInput("https://ech-o.net/pair").second)
        assertEquals("", FissalForgeApiClient.parsePairingInput("redfurforge://pair").second)
        assertEquals(
            tok,
            FissalForgeApiClient.parsePairingInput("https://ech-o.net/pair/$tok/#frag").second
        )
        assertEquals(
            "",
            FissalForgeApiClient.parsePairingInput("redfurforge://pair?token=$tok&baseUrl=http%3A%2F%2Fevil.example.com").second
        )
        assertEquals(
            "https://127.0.0.1:8092",
            FissalForgeApiClient.parsePairingInput("redfurforge://pair?token=$tok&baseUrl=https%3A%2F%2F127.0.0.1%3A8092").first
        )
    }

    @Test
    fun projectDetailDtoParsesThreadsAndCoercesNullDefaults() {
        val coerceJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        val raw = """
            {
              "ok": true,
              "project": {"id": "p1", "name": "Test", "entity_count": 2, "shot_count": 1},
              "entities": [],
              "shots": [],
              "threads": [{"id": "t1", "project_id": "p1", "title": "Main", "messages": [{"id": "m1", "role": "assistant", "content": "Hi"}]}]
            }
        """.trimIndent()
        val detail = coerceJson.decodeFromString<ForgeProjectDetailDto>(raw)
        assertTrue(detail.ok)
        assertEquals(1, detail.threads.size)
        assertEquals("t1", detail.threads[0].id)
        assertEquals(1, detail.threads[0].messages.size)
    }

    @Test
    fun derivePairPortalUrlAndHtmlEscapeDefendAgainstSpoofing() {
        assertEquals("https://ech-o.net/pair?app=redfur-forge", derivePairPortalUrlForHost("https://forge.ech-o.net"))
        assertEquals("https://evil-ech-o.net.attacker.com/pair?app=redfur-forge", derivePairPortalUrlForHost("https://evil-ech-o.net.attacker.com"))
        assertEquals("&lt;script&gt;&quot;&#39;&amp;", htmlEscapeAttr("<script>\"'&"))
    }
}
