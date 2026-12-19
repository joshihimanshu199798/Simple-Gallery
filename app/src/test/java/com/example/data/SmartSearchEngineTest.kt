package com.example.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SmartSearchEngineTest {

    private fun photo(
        id: Long,
        title: String,
        album: String = "Camera Roll",
        dateMs: Long,
        sizeBytes: Long = 1_500_000L,
        isFavorite: Boolean = false,
        isVideo: Boolean = false,
        mimeType: String = if (isVideo) "video/mp4" else "image/jpeg",
        appliedFilter: String = "Original",
        tags: String = ""
    ) = PhotoEntity(
        id = id,
        title = title,
        filePath = "/storage/$title",
        albumName = album,
        dateTaken = dateMs,
        width = 1920,
        height = 1080,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        isFavorite = isFavorite,
        isVideo = isVideo,
        appliedFilter = appliedFilter,
        tags = tags
    )

    private fun dateOf(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun parsesAndMatchesMonthAndYearQuery() {
        val dec2025 = photo(1, "Winter Cabin", dateMs = dateOf(2025, Calendar.DECEMBER, 15))
        val jun2025 = photo(2, "Summer Beach", dateMs = dateOf(2025, Calendar.JUNE, 20))
        val dec2024 = photo(3, "Snowy Trail", dateMs = dateOf(2024, Calendar.DECEMBER, 10))

        val parsed = SmartSearchEngine.parse("photos from december 2025")
        assertTrue(SmartSearchEngine.matches(dec2025, parsed))
        assertFalse(SmartSearchEngine.matches(jun2025, parsed))
        assertFalse(SmartSearchEngine.matches(dec2024, parsed))
    }

    @Test
    fun matchesSemanticCategories() {
        val now = dateOf(2026, Calendar.MAY, 10)
        val shot = photo(1, "Screenshot_2026", album = "Screenshots", dateMs = now)
        val clip = photo(2, "Concert_Clip", album = "Movies", dateMs = now, isVideo = true, sizeBytes = 12_000_000L)
        val fav = photo(3, "Sunset", dateMs = now, isFavorite = true, appliedFilter = "Golden Hour")
        val receipt = photo(4, "Cafe_Receipt", album = "Documents", dateMs = now, tags = "Receipt,Scan")

        assertTrue(SmartSearchEngine.matches(shot, SmartSearchEngine.parse("screenshots"), now))
        assertFalse(SmartSearchEngine.matches(fav, SmartSearchEngine.parse("screenshots"), now))

        assertTrue(SmartSearchEngine.matches(clip, SmartSearchEngine.parse("large videos"), now))
        assertFalse(SmartSearchEngine.matches(shot, SmartSearchEngine.parse("large videos"), now))

        assertTrue(SmartSearchEngine.matches(fav, SmartSearchEngine.parse("favorite edited"), now))
        assertTrue(SmartSearchEngine.matches(receipt, SmartSearchEngine.parse("receipts"), now))
    }

    @Test
    fun matchesRecentWeekAndLastMonthWindows() {
        val now = dateOf(2026, Calendar.MAY, 10)
        val twoDaysAgo = now - 2L * 86_400_000L
        val lastMonth = dateOf(2026, Calendar.APRIL, 12)

        val recent = photo(1, "Coffee", dateMs = twoDaysAgo)
        val older = photo(2, "Roadtrip", dateMs = lastMonth)

        assertTrue(SmartSearchEngine.matches(recent, SmartSearchEngine.parse("last week"), now))
        assertFalse(SmartSearchEngine.matches(older, SmartSearchEngine.parse("last week"), now))

        assertTrue(SmartSearchEngine.matches(older, SmartSearchEngine.parse("last month"), now))
        assertFalse(SmartSearchEngine.matches(recent, SmartSearchEngine.parse("last month"), now))
    }
}
