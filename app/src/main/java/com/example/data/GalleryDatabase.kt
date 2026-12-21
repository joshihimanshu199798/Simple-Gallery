package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoEntity::class,
        CustomAlbumEntity::class,
        MemoryEntryEntity::class,
        MilestoneReminderEntity::class,
        PersonClusterEntity::class,
        PhotoFaceTagEntity::class,
        FaceEmbeddingEntity::class,
        FaceIndexStatusEntity::class,
        FaceExclusionEntity::class,
        CreativeProjectEntity::class,
        PhotoIntelligenceEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao

    companion object {
        @Volatile
        private var INSTANCE: GalleryDatabase? = null

        /**
         * Non-destructive migration adding performance indexes on the `photos` table
         * while preserving all existing user photos, albums, memories, and face clusters.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_isTrashed_isVaultLocked_dateTaken` ON `photos` (`isTrashed`, `isVaultLocked`, `dateTaken`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_albumName` ON `photos` (`albumName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_isFavorite` ON `photos` (`isFavorite`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_isVideo` ON `photos` (`isVideo`)"
                )
            }
        }

        /**
         * Non-destructive migration introducing Studio 2.0 Creative Lab project storage
         * (`creative_projects`) without touching any existing user records, Vault items, or Trash.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `creative_projects` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `sourcePhotoPath` TEXT NOT NULL,
                        `outputPhotoPath` TEXT NOT NULL,
                        `recipeJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `toolName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_creative_projects_updatedAt` ON `creative_projects` (`updatedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_creative_projects_type` ON `creative_projects` (`type`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_creative_projects_status` ON `creative_projects` (`status`)"
                )
            }
        }

        /**
         * Non-destructive migration adding persistent local face indexing tables
         * (`face_embeddings`, `face_index_status`, `face_exclusions`) while preserving
         * all existing user photos, albums, memories, and named people.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `face_embeddings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `photoId` INTEGER NOT NULL,
                        `personId` INTEGER,
                        `modelId` TEXT NOT NULL,
                        `embeddingBlob` BLOB NOT NULL,
                        `qualityScore` REAL NOT NULL,
                        `poseYaw` REAL NOT NULL,
                        `posePitch` REAL NOT NULL,
                        `leftFrac` REAL NOT NULL,
                        `topFrac` REAL NOT NULL,
                        `rightFrac` REAL NOT NULL,
                        `bottomFrac` REAL NOT NULL,
                        `isReference` INTEGER NOT NULL,
                        `isManualOverride` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_face_embeddings_photoId` ON `face_embeddings` (`photoId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_face_embeddings_personId` ON `face_embeddings` (`personId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_face_embeddings_modelId` ON `face_embeddings` (`modelId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `face_index_status` (
                        `photoId` INTEGER PRIMARY KEY NOT NULL,
                        `photoDateTaken` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `faceCount` INTEGER NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `indexedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `face_exclusions` (
                        `photoId` INTEGER NOT NULL,
                        `personId` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`photoId`, `personId`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Non-destructive migration adding persistent on-device visual intelligence metadata
         * (`photo_intelligence`) for quality scoring, perceptual duplicate grouping, compact
         * visual embeddings, and conservative scene/document search without modifying any
         * existing user photos, albums, memories, or people.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `photo_intelligence` (
                        `photoId` INTEGER PRIMARY KEY NOT NULL,
                        `dateTaken` INTEGER NOT NULL,
                        `dHash` INTEGER NOT NULL,
                        `visualEmbeddingBlob` BLOB NOT NULL,
                        `qualityScore` REAL NOT NULL,
                        `sharpness` REAL NOT NULL,
                        `exposureScore` REAL NOT NULL,
                        `noiseLevel` REAL NOT NULL,
                        `isBlurry` INTEGER NOT NULL,
                        `sceneLabels` TEXT NOT NULL,
                        `isScreenshotOrDoc` INTEGER NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `analyzedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_intelligence_dateTaken` ON `photo_intelligence` (`dateTaken`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_intelligence_dHash` ON `photo_intelligence` (`dHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_intelligence_isBlurry` ON `photo_intelligence` (`isBlurry`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_intelligence_qualityScore` ON `photo_intelligence` (`qualityScore`)")
            }
        }

        /**
         * Non-destructive migration indexing `photos.filePath` for O(log N) incremental
         * MediaStore delta lookups without scanning the entire photos table.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_filePath` ON `photos` (`filePath`)"
                )
            }
        }

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    "simple_gallery_local.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
