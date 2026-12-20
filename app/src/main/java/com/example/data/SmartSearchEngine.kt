package com.example.data

import java.util.Calendar
import java.util.Locale

/**
 * Local-first natural-language query parser for instant gallery search.
 * Runs entirely on-device without uploading photos or query history.
 */
object SmartSearchEngine {

    private val MONTH_MAP = mapOf(
        "january" to Calendar.JANUARY, "jan" to Calendar.JANUARY,
        "february" to Calendar.FEBRUARY, "feb" to Calendar.FEBRUARY,
        "march" to Calendar.MARCH, "mar" to Calendar.MARCH,
        "april" to Calendar.APRIL, "apr" to Calendar.APRIL,
        "may" to Calendar.MAY,
        "june" to Calendar.JUNE, "jun" to Calendar.JUNE,
        "july" to Calendar.JULY, "jul" to Calendar.JULY,
        "august" to Calendar.AUGUST, "aug" to Calendar.AUGUST,
        "september" to Calendar.SEPTEMBER, "sep" to Calendar.SEPTEMBER, "sept" to Calendar.SEPTEMBER,
        "october" to Calendar.OCTOBER, "oct" to Calendar.OCTOBER,
        "november" to Calendar.NOVEMBER, "nov" to Calendar.NOVEMBER,
        "december" to Calendar.DECEMBER, "dec" to Calendar.DECEMBER
    )

    private val STOP_WORDS = setOf(
        "show", "me", "find", "my", "the", "a", "an", "in", "from", "of",
        "on", "taken", "photos", "photo", "pictures", "picture", "pics", "images", "image", "all"
    )

    private const val LARGE_FILE_THRESHOLD_BYTES = 5L * 1024L * 1024L // 5 MB
    private const val LOW_RES_BLUR_HEURISTIC_PX = 480 * 480

    data class ParsedQuery(
        val rawQuery: String,
        val targetMonth: Int? = null,
        val targetYear: Int? = null,
        val wantsVideos: Boolean = false,
        val wantsScreenshots: Boolean = false,
        val wantsFavorites: Boolean = false,
        val wantsEdited: Boolean = false,
        val wantsLargeFiles: Boolean = false,
        val wantsRecentWeek: Boolean = false,
        val wantsToday: Boolean = false,
        val wantsYesterday: Boolean = false,
        val wantsThisMonth: Boolean = false,
        val wantsLastMonth: Boolean = false,
        val wantsDocuments: Boolean = false,
        val wantsSelfies: Boolean = false,
        val wantsLowResOrBlurry: Boolean = false,
        val keywords: List<String> = emptyList()
    )

    fun parse(rawQuery: String): ParsedQuery {
        val normalized = rawQuery.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return ParsedQuery(rawQuery = "")

        val wantsVideos = Regex("""\b(video|videos|clip|clips|movie|movies|reel|reels)\b""").containsMatchIn(normalized)
        val wantsScreenshots = Regex("""\b(screenshot|screenshots|screen\s?shot|screen\s?shots|capture|captures)\b""").containsMatchIn(normalized)
        val wantsFavorites = Regex("""\b(favorite|favorites|favourite|favourites|liked|starred|heart|hearts)\b""").containsMatchIn(normalized)
        val wantsEdited = Regex("""\b(edited|edit|edits|filtered|cropped|framed|watermarked|studio)\b""").containsMatchIn(normalized)
        val wantsLargeFiles = Regex("""\b(large|big|heavy|huge)\s*(file|files|photo|photos|video|videos|size)?\b""").containsMatchIn(normalized)
        val wantsRecentWeek = Regex("""\b(last\s+week|this\s+week|recent|recently|past\s+7\s+days)\b""").containsMatchIn(normalized)
        val wantsToday = Regex("""\btoday\b""").containsMatchIn(normalized)
        val wantsYesterday = Regex("""\byesterday\b""").containsMatchIn(normalized)
        val wantsThisMonth = Regex("""\bthis\s+month\b""").containsMatchIn(normalized)
        val wantsLastMonth = Regex("""\blast\s+month\b""").containsMatchIn(normalized)
        val wantsDocuments = Regex("""\b(receipt|receipts|document|documents|doc|docs|invoice|scan|scans|pdf|bill|bills)\b""").containsMatchIn(normalized)
        val wantsSelfies = Regex("""\b(selfie|selfies|portrait|portraits)\b""").containsMatchIn(normalized)
        val wantsLowResOrBlurry = Regex("""\b(blurry|blur|low\s?res|fuzzy|small)\b""").containsMatchIn(normalized)

        val tokens = normalized.split(Regex("""[\s,.;:!?/\\-]+""")).filter { it.isNotBlank() }
        var targetMonth: Int? = null
        var targetYear: Int? = null
        val consumedTokens = mutableSetOf<String>()

        for (token in tokens) {
            if (targetMonth == null && token in MONTH_MAP) {
                targetMonth = MONTH_MAP[token]
                consumedTokens.add(token)
            }
            val yearInt = token.toIntOrNull()
            if (targetYear == null && yearInt != null && yearInt in 1995..2035 && token.length == 4) {
                targetYear = yearInt
                consumedTokens.add(token)
            }
        }

        val semanticWords = setOf(
            "video", "videos", "clip", "clips", "movie", "movies", "reel", "reels",
            "screenshot", "screenshots", "capture", "captures",
            "favorite", "favorites", "favourite", "favourites", "liked", "starred", "heart", "hearts",
            "edited", "edit", "edits", "filtered", "cropped", "framed", "watermarked",
            "large", "big", "heavy", "huge", "file", "files", "size",
            "last", "this", "week", "month", "recent", "recently", "past", "days", "7",
            "today", "yesterday",
            "receipt", "receipts", "document", "documents", "doc", "docs", "invoice", "scan", "scans", "bill", "bills",
            "selfie", "selfies", "portrait", "portraits",
            "blurry", "blur", "low", "res", "lowres", "fuzzy", "small"
        )

        val hasAnyIntent = wantsVideos || wantsScreenshots || wantsFavorites || wantsEdited ||
            wantsLargeFiles || wantsRecentWeek || wantsToday || wantsYesterday ||
            wantsThisMonth || wantsLastMonth || wantsDocuments || wantsSelfies ||
            wantsLowResOrBlurry || targetMonth != null || targetYear != null

        val keywords = if (hasAnyIntent) {
            tokens.filter { token ->
                token !in STOP_WORDS && token !in consumedTokens && token !in semanticWords
            }
        } else {
            tokens.filter { it !in STOP_WORDS }.ifEmpty { listOf(normalized) }
        }

        return ParsedQuery(
            rawQuery = normalized,
            targetMonth = targetMonth,
            targetYear = targetYear,
            wantsVideos = wantsVideos,
            wantsScreenshots = wantsScreenshots,
            wantsFavorites = wantsFavorites,
            wantsEdited = wantsEdited,
            wantsLargeFiles = wantsLargeFiles,
            wantsRecentWeek = wantsRecentWeek,
            wantsToday = wantsToday,
            wantsYesterday = wantsYesterday,
            wantsThisMonth = wantsThisMonth,
            wantsLastMonth = wantsLastMonth,
            wantsDocuments = wantsDocuments,
            wantsSelfies = wantsSelfies,
            wantsLowResOrBlurry = wantsLowResOrBlurry,
            keywords = keywords
        )
    }

    fun matches(
        photo: PhotoEntity,
        parsed: ParsedQuery,
        nowMs: Long = System.currentTimeMillis(),
        intelligence: PhotoIntelligenceEntity? = null
    ): Boolean {
        if (parsed.rawQuery.isEmpty()) return true

        val photoCal = Calendar.getInstance().apply { timeInMillis = photo.dateTaken }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }

        if (parsed.targetMonth != null && photoCal.get(Calendar.MONTH) != parsed.targetMonth) {
            return false
        }
        if (parsed.targetYear != null && photoCal.get(Calendar.YEAR) != parsed.targetYear) {
            return false
        }
        if (parsed.wantsVideos && !photo.matchesCategory("Videos")) return false
        if (parsed.wantsScreenshots && !photo.isScreenshot()) return false
        if (parsed.wantsFavorites && !photo.isFavorite) return false
        if (parsed.wantsEdited && !photo.matchesCategory("Edited")) return false
        if (parsed.wantsLargeFiles && photo.sizeBytes < LARGE_FILE_THRESHOLD_BYTES) return false
        if (parsed.wantsDocuments) {
            val docByIntelligence = intelligence?.isScreenshotOrDoc == true && !photo.isScreenshot()
            if (!photo.matchesCategory("Receipts") && !docByIntelligence) return false
        }
        if (parsed.wantsSelfies && !photo.matchesCategory("Selfies")) return false
        if (parsed.wantsLowResOrBlurry) {
            val isBlurryByVision = intelligence?.isBlurry == true
            val isLowRes = photo.width > 0 && photo.height > 0 &&
                (photo.width.toLong() * photo.height.toLong()) <= LOW_RES_BLUR_HEURISTIC_PX
            val taggedBlurry = photo.tags.contains("blur", ignoreCase = true) ||
                photo.notes.contains("blur", ignoreCase = true)
            if (!isBlurryByVision && !isLowRes && !taggedBlurry) return false
        }

        if (parsed.wantsToday) {
            val sameDay = photoCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
                photoCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
            if (!sameDay) return false
        }
        if (parsed.wantsYesterday) {
            val yesterday = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
            val matchesYesterday = photoCal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
                photoCal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
            if (!matchesYesterday) return false
        }
        if (parsed.wantsRecentWeek) {
            val sevenDaysAgo = nowMs - 7L * 86_400_000L
            if (photo.dateTaken < sevenDaysAgo) return false
        }
        if (parsed.wantsThisMonth) {
            val sameMonth = photoCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
                photoCal.get(Calendar.MONTH) == nowCal.get(Calendar.MONTH)
            if (!sameMonth) return false
        }
        if (parsed.wantsLastMonth) {
            val lastMonth = (nowCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val matchesLastMonth = photoCal.get(Calendar.YEAR) == lastMonth.get(Calendar.YEAR) &&
                photoCal.get(Calendar.MONTH) == lastMonth.get(Calendar.MONTH)
            if (!matchesLastMonth) return false
        }

        if (parsed.keywords.isEmpty()) return true

        val searchable = buildString {
            append(photo.title).append(' ')
            append(photo.fileName).append(' ')
            append(photo.dateHeader).append(' ')
            append(photo.shortDateText).append(' ')
            append(photo.isoDateText).append(' ')
            append(photo.fullTimestampText).append(' ')
            append(photo.relativeDateGroup(nowMs)).append(' ')
            append(photo.albumName).append(' ')
            append(photo.tags).append(' ')
            append(photo.locationTag).append(' ')
            append(photo.cameraModel).append(' ')
            append(photo.notes)
            if (intelligence != null && intelligence.sceneLabels.isNotBlank()) {
                append(' ').append(intelligence.sceneLabels.replace(',', ' '))
            }
        }.lowercase(Locale.US)

        return parsed.keywords.all { keyword -> searchable.contains(keyword) }
    }
}
