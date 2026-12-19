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
        PhotoFaceTagEntity::class
    ],
    version = 5,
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

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    "simple_gallery_local.db"
                )
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
