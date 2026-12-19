package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MemoryCollectionEngineTest {

    private fun dateOf(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun photo(
        id: Long,
        album: String = "Camera Roll",
        dateMs: Long,
        isFavorite: Boolean = false,
        tags: String = ""
    ) = PhotoEntity(
        id = id,
        title = "Photo $id",
        filePath = "/storage/photo_$id.jpg",
        albumName = album,
        dateTaken = dateMs,
        width = 1080,
        height = 1440,
        sizeBytes = 900_000L,
        isFavorite = isFavorite,
        tags = tags
    )

    @Test
    fun emptyLibraryProducesNoCollections() {
        val result = MemoryCollectionEngine.buildCollections(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun buildsRealTimestampCollectionsWithoutFabricatingData() {
        val now = dateOf(2026, Calendar.AUGUST, 15)
        val photos = listOf(
            photo(1, dateMs = dateOf(2026, Calendar.AUGUST, 14), isFavorite = true),
            photo(2, dateMs = dateOf(2026, Calendar.AUGUST, 13)),
            photo(3, album = "Travel", dateMs = dateOf(2026, Calendar.JULY, 5), tags = "Travel"),
            photo(4, album = "Travel", dateMs = dateOf(2026, Calendar.JULY, 6), tags = "Travel"),
            photo(5, dateMs = dateOf(2025, Calendar.AUGUST, 15)) // On This Day 1 year ago
        )

        val collections = MemoryCollectionEngine.buildCollections(photos, nowMs = now)
        val kinds = collections.map { it.kind }.toSet()

        assertTrue(MemoryCollectionKind.ON_THIS_DAY in kinds)
        assertTrue(MemoryCollectionKind.THIS_WEEK in kinds)
        assertTrue(MemoryCollectionKind.FAVORITES in kinds)
        assertTrue(MemoryCollectionKind.TRAVEL in kinds)
        assertTrue(MemoryCollectionKind.MONTHLY in kinds)
        assertTrue(MemoryCollectionKind.YEARLY in kinds)

        val onThisDay = collections.first { it.kind == MemoryCollectionKind.ON_THIS_DAY }
        assertEquals(1, onThisDay.photos.size)
        assertEquals(5L, onThisDay.photos.first().id)
    }
}
