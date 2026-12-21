package com.fissal.forge.relay

import com.fissal.forge.data.local.CachedEntityEntity
import com.fissal.forge.data.local.CachedProjectEntity
import com.fissal.forge.data.local.CachedShotEntity
import com.fissal.forge.data.local.RemoteForgeJobEntity
import com.fissal.forge.data.local.UniverseDao
import com.fissal.forge.data.local.UniverseSyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

data class RelayRuntimeStatus(
    val rtxOnline: Boolean = false,
    val gpuSummary: String = "Standby (Queue-for-Wake)",
    val isSyncing: Boolean = false,
    val lastSyncAtMs: Long = 0L,
    val pendingPushCount: Int = 0,
    val lastError: String? = null
)

/**
 * Offline-first repository syncing Room v4 Universe tables with the 24/7 Fissal Forge Control Plane.
 */
class UniverseSyncRepository(
    private val dao: UniverseDao,
    val authVault: RelayAuthVault,
    val api: FissalForgeApiClient
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val connectionFlow: StateFlow<RelayConnectionSummary?> = authVault.connectionFlow
    val projectsFlow: Flow<List<CachedProjectEntity>> = dao.observeProjects()
    val remoteJobsFlow: Flow<List<RemoteForgeJobEntity>> = dao.observeRemoteJobs()

    private val _runtimeStatus = MutableStateFlow(RelayRuntimeStatus())
    val runtimeStatus: StateFlow<RelayRuntimeStatus> = _runtimeStatus.asStateFlow()

    fun observeEntities(projectId: String): Flow<List<CachedEntityEntity>> =
        dao.observeEntitiesForProject(projectId)

    fun observeShots(projectId: String): Flow<List<CachedShotEntity>> =
        dao.observeShotsForProject(projectId)

    suspend fun clearCachedUniverseData() {
        dao.clearProjects()
        dao.clearEntities()
        dao.clearShots()
        dao.clearRemoteJobs()
        _runtimeStatus.value = RelayRuntimeStatus()
    }

    suspend fun syncBootstrap(probeRtx: Boolean = false): Result<Unit> {
        authVault.awaitReady()
        if (authVault.currentBearerToken().isNullOrBlank()) return Result.success(Unit)
        _runtimeStatus.value = _runtimeStatus.value.copy(isSyncing = true, lastError = null)
        return runCatching {
            flushPendingOfflineEdits()
            val boot = api.fetchBootstrap(probeRtx).getOrThrow()
            if (!boot.ok) error(boot.error ?: "Bootstrap failed")
            if (boot.projects.isEmpty()) {
                dao.clearProjects()
            } else {
                dao.upsertProjects(boot.projects.map { it.toCache() })
                dao.deleteProjectsNotIn(boot.projects.map { it.id })
            }
            dao.upsertRemoteJobs(boot.renderJobs.map { it.toCache() })
            val rtx = boot.rtx
            val gpuText = if (rtx?.online == true && rtx.gpu != null) {
                "${rtx.gpu.name} • ${(rtx.gpu.vramFreeMb / 1024.0).let { "%.1f".format(it) }} GB Free • ${rtx.gpu.tempC.toInt()}°C"
            } else {
                "RTX Standby (Queue-for-Wake Active)"
            }
            val pending = dao.getPendingPushEntities().size
            _runtimeStatus.value = RelayRuntimeStatus(
                rtxOnline = rtx?.online == true,
                gpuSummary = gpuText,
                isSyncing = false,
                lastSyncAtMs = System.currentTimeMillis(),
                pendingPushCount = pending,
                lastError = null
            )
        }.onFailure { err ->
            val pending = runCatching { dao.getPendingPushEntities().size }.getOrDefault(0)
            _runtimeStatus.value = _runtimeStatus.value.copy(
                isSyncing = false,
                pendingPushCount = pending,
                lastError = err.message ?: "Offline — editing local cache"
            )
        }
    }

    suspend fun syncProjectDetail(projectId: String): Result<List<CopilotThreadDto>> {
        authVault.awaitReady()
        if (authVault.currentBearerToken().isNullOrBlank()) return Result.success(emptyList())
        return runCatching {
            flushPendingOfflineEdits()
            val detail = api.fetchProjectDetail(projectId).getOrThrow()
            detail.project?.let { p ->
                val existing = dao.getProjectById(p.id)
                val cached = p.toCache().let { c ->
                    c.copy(
                        entityCount = if (detail.entities.isNotEmpty() || c.entityCount == 0) detail.entities.size else (existing?.entityCount ?: c.entityCount),
                        shotCount = if (detail.shots.isNotEmpty() || c.shotCount == 0) detail.shots.size else (existing?.shotCount ?: c.shotCount)
                    )
                }
                dao.upsertProject(cached)
            }
            val pendingIds = dao.getPendingPushEntities().map { it.id }.toSet()
            val syncedEntities = detail.entities.filterNot { it.id in pendingIds }.map { it.toCache() }
            if (syncedEntities.isNotEmpty()) dao.upsertEntities(syncedEntities)
            val serverEntityIds = detail.entities.map { it.id }
            if (serverEntityIds.isEmpty()) dao.deleteAllSyncedEntitiesForProject(projectId)
            else dao.deleteSyncedEntitiesNotIn(projectId, serverEntityIds)

            if (detail.shots.isNotEmpty()) {
                dao.upsertShots(detail.shots.map { it.toCache() })
                dao.deleteShotsNotIn(projectId, detail.shots.map { it.id })
            } else {
                dao.deleteAllShotsForProject(projectId)
            }
            dao.upsertRemoteJobs(detail.renderJobs.map { it.toCache() })
            detail.threads
        }
    }

    suspend fun createProject(name: String, description: String, visibility: String, artStyle: String): Result<CachedProjectEntity> {
        return api.createProject(name, description, visibility, artStyle).map { dto ->
            val cached = dto.toCache()
            dao.upsertProject(cached)
            cached
        }
    }

    suspend fun createEntity(
        projectId: String,
        entityType: String,
        name: String,
        summary: String,
        traits: String
    ): Result<CachedEntityEntity> {
        return api.createEntity(projectId, entityType, name, summary, traits).map { dto ->
            val cached = dto.toCache()
            dao.upsertEntity(cached)
            cached
        }
    }

    /**
     * Offline-first Entity save: persists to Room immediately as PENDING_PUSH so planning
     * works on airplane mode, and pushes straight to Gateway when online.
     */
    suspend fun saveEntityOfflineFirst(
        entity: CachedEntityEntity,
        name: String,
        summary: String,
        visualBible: VisualBibleDto,
        voiceProfile: VoiceProfileDto
    ): Boolean {
        val updatedLocal = entity.copy(
            name = name.trim(),
            summary = summary.trim(),
            visualBibleJson = json.encodeToString(visualBible),
            voiceProfileJson = json.encodeToString(voiceProfile),
            updatedAt = System.currentTimeMillis(),
            syncState = UniverseSyncState.PENDING_PUSH
        )
        dao.upsertEntity(updatedLocal)

        val remote = api.updateEntity(entity.id, name, summary, visualBible, voiceProfile)
        return if (remote.isSuccess) {
            dao.upsertEntity(remote.getOrThrow().toCache())
            _runtimeStatus.value = _runtimeStatus.value.copy(pendingPushCount = dao.getPendingPushEntities().size)
            true
        } else {
            _runtimeStatus.value = _runtimeStatus.value.copy(pendingPushCount = dao.getPendingPushEntities().size)
            false
        }
    }

    suspend fun flushPendingOfflineEdits() {
        val pending = dao.getPendingPushEntities()
        for (item in pending) {
            val vb = runCatching { json.decodeFromString<VisualBibleDto>(item.visualBibleJson) }.getOrDefault(VisualBibleDto())
            val vp = runCatching { json.decodeFromString<VoiceProfileDto>(item.voiceProfileJson) }.getOrDefault(VoiceProfileDto())
            val res = api.updateEntity(item.id, item.name, item.summary, vb, vp)
            if (res.isSuccess) {
                dao.upsertEntity(res.getOrThrow().toCache())
            } else {
                val msg = res.exceptionOrNull()?.message.orEmpty()
                if (msg.contains("HTTP 403") || msg.contains("HTTP 404")) {
                    // Terminal server rejection — mark synced/clear retry loop & surface error
                    dao.upsertEntity(item.copy(syncState = UniverseSyncState.SYNCED))
                    _runtimeStatus.value = _runtimeStatus.value.copy(
                        lastError = "Offline edit for @${item.handle} discarded ($msg)"
                    )
                }
            }
        }
    }

    suspend fun submitEntityRender(
        projectId: String,
        entityId: String,
        modality: String,
        targetRole: String,
        prompt: String,
        sourceAssetId: String? = null,
        allowCloudFallback: Boolean = false,
        aspectRatio: String? = null
    ): Result<RemoteForgeJobEntity> {
        val payload = buildJsonObject {
            put("project_id", projectId)
            put("entity_id", entityId)
            put("modality", modality)
            put("target_role", targetRole)
            put("prompt", prompt)
            if (!sourceAssetId.isNullOrBlank()) put("source_asset_id", sourceAssetId)
            if (!aspectRatio.isNullOrBlank()) put("aspect_ratio", aspectRatio)
            if (modality == "image") put("force_txt2img", true)
            put("queue_for_wake", true)
            put("allow_cloud_fallback", allowCloudFallback)
        }
        return api.submitRender(payload).map { dto ->
            val cached = dto.toCache()
            dao.upsertRemoteJob(cached)
            cached
        }
    }

    suspend fun submitComposedShot(
        projectId: String,
        title: String,
        prompt: String,
        groundedEntityIds: List<String>,
        aspectRatio: String,
        allowCloudFallback: Boolean
    ): Result<RemoteForgeJobEntity> {
        val shotRes = api.createShot(projectId, title, prompt, groundedEntityIds)
        if (shotRes.isFailure) return Result.failure(shotRes.exceptionOrNull()!!)
        val shot = shotRes.getOrThrow()
        dao.upsertShots(listOf(shot.toCache()))

        val payload = buildJsonObject {
            put("project_id", projectId)
            put("shot_id", shot.id)
            put("modality", if (groundedEntityIds.isNotEmpty()) "compose" else "image")
            put("prompt", prompt.trim())
            put("grounded_entity_ids", buildJsonArray { groundedEntityIds.forEach { add(JsonPrimitive(it)) } })
            put("aspect_ratio", aspectRatio)
            put("queue_for_wake", true)
            put("allow_cloud_fallback", allowCloudFallback)
        }
        return api.submitRender(payload).map { dto ->
            val cached = dto.toCache()
            dao.upsertRemoteJob(cached)
            cached
        }
    }

    suspend fun renderExistingShot(
        projectId: String,
        shotId: String,
        prompt: String,
        groundedEntityIds: List<String>,
        aspectRatio: String,
        allowCloudFallback: Boolean
    ): Result<RemoteForgeJobEntity> {
        val payload = buildJsonObject {
            put("project_id", projectId)
            put("shot_id", shotId)
            put("modality", if (groundedEntityIds.isNotEmpty()) "compose" else "image")
            put("prompt", prompt.trim())
            put("grounded_entity_ids", buildJsonArray { groundedEntityIds.forEach { add(JsonPrimitive(it)) } })
            put("aspect_ratio", aspectRatio)
            put("queue_for_wake", true)
            put("allow_cloud_fallback", allowCloudFallback)
        }
        return api.submitRender(payload).map { dto ->
            val cached = dto.toCache()
            dao.upsertRemoteJob(cached)
            cached
        }
    }

    suspend fun sendLocalFileToProject(
        localFile: File,
        projectId: String?,
        entityId: String?,
        bindAs: String?
    ): Result<String> {
        return api.uploadLocalFileToProject(localFile, projectId, entityId, bindAs).onSuccess {
            if (!projectId.isNullOrBlank()) {
                runCatching { syncProjectDetail(projectId) }
            }
        }
    }

    suspend fun disconnectAndClearCache() {
        authVault.disconnectAndWipe()
        dao.clearProjects()
        dao.clearEntities()
        dao.clearShots()
        dao.clearRemoteJobs()
        _runtimeStatus.value = RelayRuntimeStatus()
    }

    private fun ForgeProjectDto.toCache() = CachedProjectEntity(
        id = id,
        ownerUserId = ownerUserId,
        visibility = visibility,
        name = name,
        description = description,
        worldBibleJson = json.encodeToString(worldBible),
        coverAssetId = coverAssetId,
        entityCount = entityCount,
        shotCount = shotCount,
        canEdit = canEdit,
        updatedAt = updatedAt,
        syncState = UniverseSyncState.SYNCED
    )

    private fun ForgeEntityDto.toCache() = CachedEntityEntity(
        id = id,
        projectId = projectId,
        entityType = entityType,
        handle = handle,
        name = name,
        summary = summary,
        visualBibleJson = json.encodeToString(visualBible),
        voiceProfileJson = json.encodeToString(voiceProfile),
        primaryImageAssetId = primaryImageAssetId,
        refSheetAssetId = refSheetAssetId,
        mesh3dAssetId = mesh3dAssetId,
        updatedAt = updatedAt,
        syncState = UniverseSyncState.SYNCED
    )

    private fun ForgeShotDto.toCache() = CachedShotEntity(
        id = id,
        projectId = projectId,
        title = title,
        prompt = prompt,
        groundedEntityIdsJson = json.encodeToString(groundedEntityIds),
        assetId = assetId,
        videoAssetId = videoAssetId,
        audioAssetId = audioAssetId,
        sortOrder = sortOrder,
        updatedAt = updatedAt,
        syncState = UniverseSyncState.SYNCED
    )

    private fun ForgeRenderJobDto.toCache() = RemoteForgeJobEntity(
        id = id,
        projectId = projectId,
        entityId = entityId,
        shotId = shotId,
        modality = modality,
        backend = backend,
        status = status,
        progress = progress,
        stageMessage = stageMessage,
        resultAssetId = resultAssetId,
        error = error,
        createdAt = createdAt
    )
}
