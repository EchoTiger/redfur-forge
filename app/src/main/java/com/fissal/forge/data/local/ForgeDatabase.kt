package com.fissal.forge.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ForgeJobEntity::class,
        FormatPresetEntity::class,
        CachedProjectEntity::class,
        CachedEntityEntity::class,
        CachedShotEntity::class,
        RemoteForgeJobEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ForgeDatabase : RoomDatabase() {
    abstract fun jobDao(): ForgeJobDao
    abstract fun presetDao(): FormatPresetDao
    abstract fun universeDao(): UniverseDao

    companion object {
        @Volatile
        private var INSTANCE: ForgeDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE forge_jobs ADD COLUMN groupId TEXT")
                db.execSQL("ALTER TABLE forge_jobs ADD COLUMN groupTitle TEXT")
                db.execSQL("ALTER TABLE forge_jobs ADD COLUMN playlistIndex INTEGER")
                db.execSQL("ALTER TABLE forge_jobs ADD COLUMN playlistTotal INTEGER")
                db.execSQL("ALTER TABLE forge_jobs ADD COLUMN thumbnailUrl TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS format_presets (" +
                        "id TEXT NOT NULL, " +
                        "emoji TEXT NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "mediaKind TEXT NOT NULL, " +
                        "specJson TEXT NOT NULL, " +
                        "isDefaultForKind INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_format_presets_mediaKind " +
                        "ON format_presets (mediaKind)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cached_projects (" +
                        "id TEXT NOT NULL, ownerUserId TEXT NOT NULL, visibility TEXT NOT NULL, " +
                        "name TEXT NOT NULL, description TEXT NOT NULL, worldBibleJson TEXT NOT NULL, " +
                        "coverAssetId TEXT, entityCount INTEGER NOT NULL, shotCount INTEGER NOT NULL, " +
                        "canEdit INTEGER NOT NULL, updatedAt INTEGER NOT NULL, syncState TEXT NOT NULL, " +
                        "PRIMARY KEY(id))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cached_entities (" +
                        "id TEXT NOT NULL, projectId TEXT NOT NULL, entityType TEXT NOT NULL, " +
                        "handle TEXT NOT NULL, name TEXT NOT NULL, summary TEXT NOT NULL, " +
                        "visualBibleJson TEXT NOT NULL, voiceProfileJson TEXT NOT NULL, " +
                        "primaryImageAssetId TEXT, refSheetAssetId TEXT, mesh3dAssetId TEXT, " +
                        "updatedAt INTEGER NOT NULL, syncState TEXT NOT NULL, PRIMARY KEY(id))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_entities_projectId ON cached_entities (projectId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cached_shots (" +
                        "id TEXT NOT NULL, projectId TEXT NOT NULL, title TEXT NOT NULL, " +
                        "prompt TEXT NOT NULL, groundedEntityIdsJson TEXT NOT NULL, " +
                        "assetId TEXT, videoAssetId TEXT, audioAssetId TEXT, " +
                        "sortOrder INTEGER NOT NULL, updatedAt INTEGER NOT NULL, syncState TEXT NOT NULL, " +
                        "PRIMARY KEY(id))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_shots_projectId ON cached_shots (projectId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS remote_forge_jobs (" +
                        "id TEXT NOT NULL, projectId TEXT, entityId TEXT, shotId TEXT, " +
                        "modality TEXT NOT NULL, backend TEXT NOT NULL, status TEXT NOT NULL, " +
                        "progress INTEGER NOT NULL, stageMessage TEXT NOT NULL, resultAssetId TEXT, " +
                        "error TEXT, createdAt INTEGER NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        fun getInstance(context: Context): ForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgeDatabase::class.java,
                    "redfur_forge.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
