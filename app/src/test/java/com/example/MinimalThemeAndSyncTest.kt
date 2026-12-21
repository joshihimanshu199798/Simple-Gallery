package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.GalleryDatabase
import com.example.data.GalleryRepository
import com.example.data.PhotoImageProcessor
import com.example.ui.GalleryTab
import com.example.ui.theme.MinimalTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MinimalThemeAndSyncTest {

    @Test
    fun themeModeHasOnlyThreeMinimalAppearanceModes() {
        assertEquals(
            listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM),
            ThemeMode.entries
        )
    }

    @Test
    fun minimalThemeResolvesLightDarkAndSystemDistinctly() {
        val light = MinimalTheme.resolve(ThemeMode.LIGHT, systemInDarkTheme = true)
        val dark = MinimalTheme.resolve(ThemeMode.DARK, systemInDarkTheme = false)
        val systemDark = MinimalTheme.resolve(ThemeMode.SYSTEM, systemInDarkTheme = true)
        val systemLight = MinimalTheme.resolve(ThemeMode.SYSTEM, systemInDarkTheme = false)

        assertTrue(light.isLight)
        assertFalse(dark.isLight)
        assertEquals(dark.background, systemDark.background)
        assertEquals(light.background, systemLight.background)
        assertNotEquals(light.background, dark.background)
        assertNotEquals(light.textPrimary, dark.textPrimary)
    }

    @Test
    fun navigationTabsContainExactlyPhotosAlbumsMemories() {
        assertEquals(
            listOf(GalleryTab.PICS, GalleryTab.ALBUMS, GalleryTab.MEMORIES),
            GalleryTab.entries
        )
        assertEquals(
            listOf("Photos", "Albums", "Memories"),
            GalleryTab.entries.map { it.label }
        )
    }

    @Test
    fun thumbnailCacheKeyChangesWhenCacheVersionChanges() {
        val path = "content://media/external/images/media/42"
        val baseKey = PhotoImageProcessor.thumbnailMemoryCacheKey(path, sizePx = 220)
        val v1Key = PhotoImageProcessor.thumbnailMemoryCacheKey(path, sizePx = 220, cacheVersion = "1024_170000")
        val v2Key = PhotoImageProcessor.thumbnailMemoryCacheKey(path, sizePx = 220, cacheVersion = "2048_170005")

        assertNotEquals(v1Key, v2Key)
        assertNotEquals(baseKey, v1Key)
        assertEquals(
            v1Key,
            PhotoImageProcessor.thumbnailMemoryCacheKey(path, sizePx = 220, cacheVersion = "1024_170000")
        )
    }

    @Test
    fun syncDoesNotAdvanceTimestampWhenMediaPermissionIsDenied() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("simple_gallery_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("last_mediastore_sync_sec").commit()

        val db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = GalleryRepository(context, db.photoDao())
            val added = repo.syncDeviceMediaStorePhotos(forceRescan = false)
            assertEquals(0, added)
            assertEquals(0L, prefs.getLong("last_mediastore_sync_sec", 0L))
        } finally {
            db.close()
        }
    }
}
