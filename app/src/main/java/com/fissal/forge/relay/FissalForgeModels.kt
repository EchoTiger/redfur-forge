package com.fissal.forge.relay

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class WorldBibleDto(
    val genre: String = "",
    val artStyle: String = "",
    val colorPalette: String = "",
    val lighting: String = "",
    val negativePrompt: String = "blurry, deformed, low quality, watermark",
    val defaultModel: String = "z_image_turbo",
    val defaultAspect: String = "16:9",
    val loreNotes: String = ""
)

@Serializable
data class VisualBibleDto(
    val traits: String = "",
    val wardrobe: String = "",
    val colors: String = "",
    val materials: String = "",
    val promptFragment: String = "",
    val negativeFragment: String = ""
)

@Serializable
data class VoiceProfileDto(
    val engine: String = "kokoro",
    val kokoroVoice: String = "am_puck",
    val refAudioAssetId: String? = null,
    val speed: Double = 1.0,
    val sampleAssetId: String? = null
)

@Serializable
data class ForgeProjectDto(
    val id: String,
    @SerialName("owner_user_id") val ownerUserId: String = "",
    val visibility: String = "private",
    val name: String = "",
    val slug: String = "",
    val description: String = "",
    @SerialName("world_bible") val worldBible: WorldBibleDto = WorldBibleDto(),
    @SerialName("cover_asset_id") val coverAssetId: String? = null,
    @SerialName("entity_count") val entityCount: Int = 0,
    @SerialName("shot_count") val shotCount: Int = 0,
    @SerialName("storage_bytes") val storageBytes: Long = 0L,
    @SerialName("can_edit") val canEdit: Boolean = true,
    @SerialName("updated_at") val updatedAt: Long = 0L
)

@Serializable
data class ForgeEntityDto(
    val id: String,
    @SerialName("project_id") val projectId: String,
    @SerialName("entity_type") val entityType: String = "character",
    val handle: String = "",
    val name: String = "",
    val summary: String = "",
    @SerialName("visual_bible") val visualBible: VisualBibleDto = VisualBibleDto(),
    @SerialName("voice_profile") val voiceProfile: VoiceProfileDto = VoiceProfileDto(),
    @SerialName("primary_image_asset_id") val primaryImageAssetId: String? = null,
    @SerialName("ref_sheet_asset_id") val refSheetAssetId: String? = null,
    @SerialName("mesh3d_asset_id") val mesh3dAssetId: String? = null,
    @SerialName("updated_at") val updatedAt: Long = 0L
)

@Serializable
data class ForgeShotDto(
    val id: String,
    @SerialName("project_id") val projectId: String,
    val title: String = "",
    val prompt: String = "",
    @SerialName("grounded_entity_ids") val groundedEntityIds: List<String> = emptyList(),
    @SerialName("asset_id") val assetId: String? = null,
    @SerialName("video_asset_id") val videoAssetId: String? = null,
    @SerialName("audio_asset_id") val audioAssetId: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("updated_at") val updatedAt: Long = 0L
)

@Serializable
data class ForgeRenderJobDto(
    val id: String,
    @SerialName("project_id") val projectId: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("shot_id") val shotId: String? = null,
    val modality: String = "image",
    val backend: String = "rtx_local",
    val status: String = "queued",
    val progress: Int = 0,
    @SerialName("stage_message") val stageMessage: String = "",
    @SerialName("result_asset_id") val resultAssetId: String? = null,
    val error: String? = null,
    @SerialName("created_at") val createdAt: Long = 0L
)

@Serializable
data class ForgeGpuTelemetryDto(
    val name: String = "RTX 5070 Ti",
    @SerialName("vram_free_mb") val vramFreeMb: Int = 0,
    @SerialName("vram_total_mb") val vramTotalMb: Int = 16303,
    @SerialName("temp_c") val tempC: Double = 0.0
)

@Serializable
data class ForgeRtxStatusDto(
    val online: Boolean = false,
    val gpu: ForgeGpuTelemetryDto? = null
)

@Serializable
data class ForgeUserDto(
    val userId: String = "",
    val displayName: String = "",
    val role: String = "family"
)

@Serializable
data class ForgeBootstrapDto(
    val ok: Boolean = false,
    val user: ForgeUserDto? = null,
    val rtx: ForgeRtxStatusDto? = null,
    val projects: List<ForgeProjectDto> = emptyList(),
    @SerialName("render_jobs") val renderJobs: List<ForgeRenderJobDto> = emptyList(),
    val error: String? = null
)

@Serializable
data class ForgeProjectDetailDto(
    val ok: Boolean = false,
    val project: ForgeProjectDto? = null,
    val entities: List<ForgeEntityDto> = emptyList(),
    val shots: List<ForgeShotDto> = emptyList(),
    @SerialName("render_jobs") val renderJobs: List<ForgeRenderJobDto> = emptyList(),
    val threads: List<CopilotThreadDto> = emptyList(),
    val error: String? = null
)

@Serializable
data class PolishPromptResponseDto(
    val ok: Boolean = false,
    val engine: String = "",
    val original: String = "",
    val polished: String = "",
    @SerialName("negative_polished") val negativePolished: String = "",
    @SerialName("changes_summary") val changesSummary: List<String> = emptyList(),
    val reasoning: String = "",
    val error: String? = null
)

@Serializable
data class CopilotPlanStepDto(
    val id: String = "",
    val action: String = "",
    val label: String = "",
    val status: String = "pending",
    val error: String? = null
)

@Serializable
data class CopilotPlanDto(
    val id: String = "",
    val title: String = "",
    val summary: String = "",
    val status: String = "pending",
    val steps: List<CopilotPlanStepDto> = emptyList()
)

@Serializable
data class CopilotMessageDto(
    val id: String = "",
    val role: String = "assistant",
    val content: String = "",
    val plan: CopilotPlanDto? = null,
    @SerialName("created_at") val createdAt: Long = 0L
)

@Serializable
data class CopilotThreadDto(
    val id: String = "",
    @SerialName("project_id") val projectId: String? = null,
    val title: String = "Fissal Director",
    val messages: List<CopilotMessageDto> = emptyList()
)

@Serializable
data class PairRedeemResponseDto(
    val ok: Boolean = false,
    val data: PairRedeemDataDto? = null,
    val error: JsonElement? = null
) {
    fun errorMessage(): String? {
        val el = error ?: return null
        return when (el) {
            is JsonPrimitive -> el.contentOrNull
            is JsonObject -> (el["message"] as? JsonPrimitive)?.contentOrNull
                ?: (el["error"] as? JsonPrimitive)?.contentOrNull
                ?: el.toString()
            else -> el.toString()
        }
    }
}

@Serializable
data class PairRedeemDataDto(
    val token: String = "",
    val forgeBaseUrl: String = RelayAuthVault.DEFAULT_FORGE_BASE_URL,
    val device: PairDeviceDto? = null,
    val user: ForgeUserDto? = null
)

@Serializable
data class PairDeviceDto(
    val id: String = "",
    val label: String = ""
)
