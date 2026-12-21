package com.fissal.forge.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object UniverseSyncState {
    const val SYNCED = "SYNCED"
    const val PENDING_PUSH = "PENDING_PUSH"
}

@Entity(tableName = "cached_projects")
data class CachedProjectEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val visibility: String,
    val name: String,
    val description: String,
    val worldBibleJson: String,
    val coverAssetId: String?,
    val entityCount: Int,
    val shotCount: Int,
    val canEdit: Boolean,
    val updatedAt: Long,
    val syncState: String = UniverseSyncState.SYNCED
)

@Entity(
    tableName = "cached_entities",
    indices = [Index("projectId")]
)
data class CachedEntityEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val entityType: String,
    val handle: String,
    val name: String,
    val summary: String,
    val visualBibleJson: String,
    val voiceProfileJson: String,
    val primaryImageAssetId: String?,
    val refSheetAssetId: String?,
    val mesh3dAssetId: String?,
    val updatedAt: Long,
    val syncState: String = UniverseSyncState.SYNCED
)

@Entity(
    tableName = "cached_shots",
    indices = [Index("projectId")]
)
data class CachedShotEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val prompt: String,
    val groundedEntityIdsJson: String,
    val assetId: String?,
    val videoAssetId: String?,
    val audioAssetId: String?,
    val sortOrder: Int,
    val updatedAt: Long,
    val syncState: String = UniverseSyncState.SYNCED
)

@Entity(tableName = "remote_forge_jobs")
data class RemoteForgeJobEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val entityId: String?,
    val shotId: String?,
    val modality: String,
    val backend: String,
    val status: String,
    val progress: Int,
    val stageMessage: String,
    val resultAssetId: String?,
    val error: String?,
    val createdAt: Long
) {
    val isActive: Boolean
        get() = status == "queued" || status == "running" || status == "queued_for_wake"
}
