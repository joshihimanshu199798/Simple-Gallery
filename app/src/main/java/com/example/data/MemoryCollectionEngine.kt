package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MemoryCollectionKind(val label: String) {
    ON_THIS_DAY("On This Day"),
    THIS_WEEK("This Week"),
    MONTHLY("Monthly Memories"),
    YEARLY("Yearly Recap"),
    RECENT("Recently Captured"),
    TRAVEL("Travel Memories"),
    FAVORITES("Favorite Highlights")
}

data class MemoryCollection(
    val id: String,
    val kind: MemoryCollectionKind,
    val title: String,
    val subtitle: String,
    val photos: List<PhotoEntity>,
    val coverPhotoPath: String
)

/**
 * Computes auto-curated memory collections strictly from real photo timestamps and metadata.
 * Never fabricates dates, locations, or people.
 */
object MemoryCollectionEngine {

    fun buildCollections(
        photos: List<PhotoEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<MemoryCollection> {
        if (photos.isEmpty()) return emptyList()

        val sorted = photos.sortedByDescending { it.dateTaken }
        val nonScreenshots = sorted.filterNot { it.isScreenshot() }
        val source = if (nonScreenshots.isNotEmpty()) nonScreenshots else sorted

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val currentYear = nowCal.get(Calendar.YEAR)
        val currentMonth = nowCal.get(Calendar.MONTH)
        val currentDayOfMonth = nowCal.get(Calendar.DAY_OF_MONTH)

        val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.US)
        val collections = mutableListOf<MemoryCollection>()

        // 1. On This Day (same month/day from previous years)
        val onThisDayPhotos = source.filter { photo ->
            val cal = Calendar.getInstance().apply { timeInMillis = photo.dateTaken }
            cal.get(Calendar.MONTH) == currentMonth &&
                cal.get(Calendar.DAY_OF_MONTH) == currentDayOfMonth &&
                cal.get(Calendar.YEAR) < currentYear
        }
        if (onThisDayPhotos.isNotEmpty()) {
            val yearsAgo = onThisDayPhotos
                .map {
                    val cal = Calendar.getInstance().apply { timeInMillis = it.dateTaken }
                    currentYear - cal.get(Calendar.YEAR)
                }
                .distinct()
                .sorted()
            val sub = if (yearsAgo.size == 1) {
                "${yearsAgo.first()} year${if (yearsAgo.first() > 1) "s" else ""} ago • ${onThisDayPhotos.size} items"
            } else {
                "Across ${yearsAgo.size} past years • ${onThisDayPhotos.size} items"
            }
            collections.add(
                MemoryCollection(
                    id = "on_this_day",
                    kind = MemoryCollectionKind.ON_THIS_DAY,
                    title = "On This Day",
                    subtitle = sub,
                    photos = onThisDayPhotos,
                    coverPhotoPath = onThisDayPhotos.first().filePath
                )
            )
        }

        // 2. This Week (last 7 days)
        val sevenDaysAgo = nowMs - 7L * 86_400_000L
        val thisWeekPhotos = source.filter { it.dateTaken in sevenDaysAgo..nowMs }
        if (thisWeekPhotos.isNotEmpty()) {
            collections.add(
                MemoryCollection(
                    id = "this_week",
                    kind = MemoryCollectionKind.THIS_WEEK,
                    title = "This Week",
                    subtitle = "${thisWeekPhotos.size} captured in the past 7 days",
                    photos = thisWeekPhotos,
                    coverPhotoPath = thisWeekPhotos.first().filePath
                )
            )
        }

        // 3. Favorite Highlights
        val favPhotos = sorted.filter { it.isFavorite }
        if (favPhotos.isNotEmpty()) {
            collections.add(
                MemoryCollection(
                    id = "favorites_highlights",
                    kind = MemoryCollectionKind.FAVORITES,
                    title = "Favorite Highlights",
                    subtitle = "${favPhotos.size} starred moment${if (favPhotos.size == 1) "" else "s"}",
                    photos = favPhotos,
                    coverPhotoPath = favPhotos.first().filePath
                )
            )
        }

        // 4. Travel Memories (real album/tag/location signals only)
        val travelPhotos = source.filter { photo ->
            photo.albumName.contains("Travel", ignoreCase = true) ||
                photo.albumName.contains("Trip", ignoreCase = true) ||
                photo.albumName.contains("Vacation", ignoreCase = true) ||
                photo.tagList.any {
                    it.equals("Travel", ignoreCase = true) ||
                        it.equals("Trip", ignoreCase = true) ||
                        it.equals("Vacation", ignoreCase = true) ||
                        it.equals("Coastal", ignoreCase = true)
                }
        }
        if (travelPhotos.size >= 2) {
            collections.add(
                MemoryCollection(
                    id = "travel_memories",
                    kind = MemoryCollectionKind.TRAVEL,
                    title = "Travel Memories",
                    subtitle = "${travelPhotos.size} journey photo${if (travelPhotos.size == 1) "" else "s"}",
                    photos = travelPhotos,
                    coverPhotoPath = travelPhotos.first().filePath
                )
            )
        }

        // 5. Recently Captured (latest 18 items)
        val recentPhotos = source.take(18)
        if (recentPhotos.size >= 2) {
            collections.add(
                MemoryCollection(
                    id = "recently_captured",
                    kind = MemoryCollectionKind.RECENT,
                    title = "Recently Captured",
                    subtitle = "Latest ${recentPhotos.size} moments in your library",
                    photos = recentPhotos,
                    coverPhotoPath = recentPhotos.first().filePath
                )
            )
        }

        // 6. Monthly Memories (up to 6 most recent months with at least 2 items)
        val byMonth = source.groupBy { photo ->
            val cal = Calendar.getInstance().apply { timeInMillis = photo.dateTaken }
            cal.get(Calendar.YEAR) * 100 + cal.get(Calendar.MONTH)
        }
        byMonth.entries
            .sortedByDescending { it.key }
            .filter { it.value.size >= 2 }
            .take(6)
            .forEach { (monthKey, monthPhotos) ->
                val label = monthYearFormat.format(Date(monthPhotos.first().dateTaken))
                collections.add(
                    MemoryCollection(
                        id = "month_$monthKey",
                        kind = MemoryCollectionKind.MONTHLY,
                        title = label,
                        subtitle = "${monthPhotos.size} memories",
                        photos = monthPhotos,
                        coverPhotoPath = monthPhotos.first().filePath
                    )
                )
            }

        // 7. Yearly Recap (years with at least 3 items)
        val byYear = source.groupBy { photo ->
            Calendar.getInstance().apply { timeInMillis = photo.dateTaken }.get(Calendar.YEAR)
        }
        byYear.entries
            .sortedByDescending { it.key }
            .filter { it.value.size >= 3 }
            .take(4)
            .forEach { (year, yearPhotos) ->
                collections.add(
                    MemoryCollection(
                        id = "year_$year",
                        kind = MemoryCollectionKind.YEARLY,
                        title = "$year Recap",
                        subtitle = "${yearPhotos.size} moments preserved",
                        photos = yearPhotos,
                        coverPhotoPath = yearPhotos.first().filePath
                    )
                )
            }

        return collections
    }
}
