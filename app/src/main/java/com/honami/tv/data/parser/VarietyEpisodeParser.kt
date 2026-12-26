package com.honami.tv.data.parser

import com.honami.tv.data.model.EpisodeItem
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.PlayLine

/**
 * Specialized parser for Chinese/Korean/Japanese TV dramas & variety shows.
 * - Separates bonus clips (加更/纯享/花絮/先导/彩蛋/预告) from main episodes.
 * - Extracts YYYYMMDD dates or episode numbers for smart sorting (newest-first for variety shows).
 */
object VarietyEpisodeParser {

    private val varietyKeywords = listOf(
        "综艺", "真人秀", "脱口秀", "访谈", "晚会", "盛典", "选秀",
        "音乐", "相声", "小品", "喜剧", "港台综艺", "大陆综艺", "日韩综艺", "欧美综艺"
    )

    private val animeKeywords = listOf(
        "动漫", "动画", "番剧", "国漫", "日漫", "欧美动漫", "少儿", "里番", "剧场版动画"
    )

    private val movieKeywords = listOf(
        "电影", "动作片", "喜剧片", "爱情片", "科幻片", "恐怖片",
        "剧情片", "战争片", "纪录片", "犯罪片", "悬疑片", "惊悚片", "动画片"
    )

    private val extraRegex = Regex(
        "(加更|纯享|花絮|先导|彩蛋|预告|特辑|幕后|番外|未播|抢先|超前企划|衍生|看点|cut|clip|preview|teaser|making)",
        RegexOption.IGNORE_CASE
    )

    private val date8Regex = Regex("(20\\d{2})[-./年]?([01]\\d)[-./月]?([0-3]\\d)")
    private val seasonEpisodeRegex = Regex("S(\\d{1,2})E(\\d{1,4})", RegexOption.IGNORE_CASE)
    private val chineseEpisodeRegex = Regex("第\\s*(\\d{1,4})\\s*[集期话話]")
    private val plainNumberRegex = Regex("(?:EP|E|#)?(\\d{1,4})", RegexOption.IGNORE_CASE)

    fun inferCategory(typeName: String, title: String = "", fallback: MediaCategory = MediaCategory.DRAMA): MediaCategory {
        val combined = "$typeName $title"
        return when {
            varietyKeywords.any { combined.contains(it, ignoreCase = true) } -> MediaCategory.VARIETY
            animeKeywords.any { combined.contains(it, ignoreCase = true) } -> MediaCategory.ANIME
            movieKeywords.any { combined.contains(it, ignoreCase = true) } -> MediaCategory.MOVIE
            typeName.contains("剧") -> MediaCategory.DRAMA
            else -> fallback
        }
    }

    fun isExtraClip(episodeName: String): Boolean = extraRegex.containsMatchIn(episodeName)

    fun extractSortKey(episodeName: String, fallbackIndex: Int): Long {
        date8Regex.find(episodeName)?.let { match ->
            val y = match.groupValues[1].toLongOrNull() ?: 0L
            val m = match.groupValues[2].toLongOrNull() ?: 0L
            val d = match.groupValues[3].toLongOrNull() ?: 0L
            if (m in 1..12 && d in 1..31) {
                return y * 10000L + m * 100L + d
            }
        }
        seasonEpisodeRegex.find(episodeName)?.let { match ->
            val s = match.groupValues[1].toLongOrNull() ?: 0L
            val e = match.groupValues[2].toLongOrNull() ?: 0L
            return s * 10000L + e
        }
        chineseEpisodeRegex.find(episodeName)?.let { match ->
            match.groupValues[1].toLongOrNull()?.let { return it }
        }
        plainNumberRegex.find(episodeName)?.let { match ->
            match.groupValues[1].toLongOrNull()?.let { return it }
        }
        return fallbackIndex.toLong()
    }

    /**
     * Parses standard VOD `vod_play_from` and `vod_play_url` strings into structured PlayLines.
     * Example:
     *   playFrom = "线路1$$$线路2"
     *   playUrl  = "第1集$https://a.m3u8#第2集$https://b.m3u8$$$第1集$https://c.m3u8"
     */
    fun parsePlayLines(
        playFromRaw: String,
        playUrlRaw: String,
        sourceId: String,
        sourceName: String,
        category: MediaCategory
    ): List<PlayLine> {
        if (playUrlRaw.isBlank()) return emptyList()

        val lineNames = playFromRaw
            .split("$$$")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val lineBlocks = playUrlRaw.split("$$$")
        val lines = mutableListOf<PlayLine>()

        lineBlocks.forEachIndexed { lineIdx, block ->
            val rawEpisodes = block.split("#")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val parsed = rawEpisodes.mapIndexedNotNull { epIdx, entry ->
                val parts = entry.split("$", limit = 2)
                val (epName, epUrl) = if (parts.size == 2) {
                    parts[0].trim().ifEmpty { "第${epIdx + 1}集" } to parts[1].trim()
                } else {
                    "正片" to parts[0].trim()
                }
                if (epUrl.startsWith("http://", ignoreCase = true) ||
                    epUrl.startsWith("https://", ignoreCase = true)
                ) {
                    EpisodeItem(
                        name = epName,
                        url = epUrl,
                        isExtra = isExtraClip(epName),
                        sortKey = extractSortKey(epName, epIdx + 1)
                    )
                } else {
                    null
                }
            }

            if (parsed.isNotEmpty()) {
                val mainRaw = parsed.filterNot { it.isExtra }.ifEmpty { parsed }
                val extraRaw = if (mainRaw.size == parsed.size) emptyList() else parsed.filter { it.isExtra }

                // For variety shows, display newest episode first so users immediately see latest airings
                val mainOrdered = if (category == MediaCategory.VARIETY && mainRaw.size > 1) {
                    val hasRealDatesOrNumbers = mainRaw.any { it.sortKey >= 20000101L }
                    if (hasRealDatesOrNumbers) {
                        mainRaw.sortedByDescending { it.sortKey }
                    } else {
                        mainRaw.reversed()
                    }
                } else {
                    mainRaw
                }

                val name = lineNames.getOrNull(lineIdx)?.ifBlank { null } ?: "播放线路 ${lineIdx + 1}"
                lines += PlayLine(
                    lineName = name,
                    sourceId = sourceId,
                    sourceName = sourceName,
                    mainEpisodes = mainOrdered,
                    extraEpisodes = extraRaw
                )
            }
        }

        // Prioritize direct HLS (.m3u8) and MP4 lines first for fastest Android 9.0 Media3 playback
        return lines.sortedByDescending { line ->
            val firstUrl = line.mainEpisodes.firstOrNull()?.url?.lowercase().orEmpty()
            when {
                firstUrl.contains(".m3u8") -> 3
                firstUrl.contains(".mp4") || firstUrl.contains(".mkv") -> 2
                line.lineName.contains("m3u8", ignoreCase = true) -> 2
                else -> 1
            }
        }
    }

    fun summarizeLatest(lines: List<PlayLine>, fallbackRemarks: String, category: MediaCategory): Pair<Int, String> {
        val primary = lines.maxByOrNull { it.mainEpisodes.size } ?: return 0 to fallbackRemarks
        val count = primary.mainEpisodes.size
        val latest = if (category == MediaCategory.VARIETY) {
            primary.mainEpisodes.firstOrNull()?.name
        } else {
            primary.mainEpisodes.lastOrNull()?.name
        }
        val label = when {
            !latest.isNullOrBlank() && count > 1 -> "更新至 $latest（共${count}期/集）"
            !latest.isNullOrBlank() -> latest
            else -> fallbackRemarks
        }
        return count to label
    }
}
