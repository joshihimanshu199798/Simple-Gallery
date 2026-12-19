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
        CreativeProjectEntity::class
    ],
    version = 6,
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

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    "simple_gallery_local.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
