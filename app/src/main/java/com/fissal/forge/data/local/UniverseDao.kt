package com.fissal.forge.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UniverseDao {
    @Query("SELECT * FROM cached_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<CachedProjectEntity>>

    @Query("SELECT * FROM cached_entities WHERE projectId = :projectId ORDER BY entityType ASC, updatedAt DESC")
    fun observeEntitiesForProject(projectId: String): Flow<List<CachedEntityEntity>>

    @Query("SELECT * FROM cached_shots WHERE projectId = :projectId ORDER BY sortOrder ASC, updatedAt DESC")
    fun observeShotsForProject(projectId: String): Flow<List<CachedShotEntity>>

    @Query("SELECT * FROM remote_forge_jobs ORDER BY createdAt DESC LIMIT 50")
    fun observeRemoteJobs(): Flow<List<RemoteForgeJobEntity>>

    @Query("SELECT * FROM cached_entities WHERE syncState = 'PENDING_PUSH'")
    suspend fun getPendingPushEntities(): List<CachedEntityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(items: List<CachedProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(item: CachedProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntities(items: List<CachedEntityEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntity(item: CachedEntityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShots(items: List<CachedShotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteJobs(items: List<RemoteForgeJobEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRemoteJob(item: RemoteForgeJobEntity)

    @Query("SELECT * FROM cached_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): CachedProjectEntity?

    @Query("DELETE FROM cached_projects WHERE id NOT IN (:ids)")
    suspend fun deleteProjectsNotIn(ids: List<String>)

    @Query("DELETE FROM cached_entities WHERE projectId = :projectId AND syncState != 'PENDING_PUSH' AND id NOT IN (:ids)")
    suspend fun deleteSyncedEntitiesNotIn(projectId: String, ids: List<String>)

    @Query("DELETE FROM cached_entities WHERE projectId = :projectId AND syncState != 'PENDING_PUSH'")
    suspend fun deleteAllSyncedEntitiesForProject(projectId: String)

    @Query("DELETE FROM cached_shots WHERE projectId = :projectId AND id NOT IN (:ids)")
    suspend fun deleteShotsNotIn(projectId: String, ids: List<String>)

    @Query("DELETE FROM cached_shots WHERE projectId = :projectId")
    suspend fun deleteAllShotsForProject(projectId: String)

    @Query("DELETE FROM cached_projects")
    suspend fun clearProjects()

    @Query("DELETE FROM cached_entities")
    suspend fun clearEntities()

    @Query("DELETE FROM cached_shots")
    suspend fun clearShots()

    @Query("DELETE FROM remote_forge_jobs")
    suspend fun clearRemoteJobs()
}
