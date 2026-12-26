package com.honami.tv.data.parser

import com.honami.tv.data.model.EpisodeItem
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.MediaDetail
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.PlayLine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tolerant parsers for external VOD JSON APIs, M3U/M3U8 playlists, and Douban discovery feeds.
 * Built on org.json to survive messy/inconsistent field types across third-party sources.
 */
object VodSourceParser {

    private val htmlTagRegex = Regex("<[^>]*>")
    private val attrLogoRegex = Regex("""tvg-logo="([^"]*)"""")
    private val attrGroupRegex = Regex("""group-title="([^"]*)"""")

    fun cleanHtml(raw: String): String {
        return raw.replace(htmlTagRegex, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parseVodJsonList(
        rawJson: String,
        sourceId: String,
        sourceName: String
    ): List<MediaItem> {
        val listArray = extractListArray(rawJson) ?: return emptyList()
        val result = mutableListOf<MediaItem>()

        for (i in 0 until listArray.length()) {
            val obj = listArray.optJSONObject(i) ?: continue
            val vodId = obj.optStringCompat("vod_id", "id")
            val title = obj.optStringCompat("vod_name", "name", "title").trim()
            if (vodId.isBlank() || title.isBlank()) continue

            val typeName = obj.optStringCompat("type_name", "vod_class", "category")
            val category = VarietyEpisodeParser.inferCategory(typeName, title)
            val poster = obj.optStringCompat("vod_pic", "pic", "poster")
            val remarks = obj.optStringCompat("vod_remarks", "remarks", "note")
            val year = obj.optStringCompat("vod_year", "year")
            val area = obj.optStringCompat("vod_area", "area")
            val rating = obj.optStringCompat("vod_douban_score", "vod_score", "score")
                .takeIf { it != "0" && it != "0.0" }.orEmpty()
            val actor = obj.optStringCompat("vod_actor", "actor")
            val director = obj.optStringCompat("vod_director", "director")
            val content = cleanHtml(obj.optStringCompat("vod_content", "vod_blurb", "overview"))
            val updatedTime = obj.optStringCompat("vod_time", "updated_at")

            result += MediaItem(
                key = MediaItem.makeKey(sourceId, vodId),
                sourceId = sourceId,
                sourceName = sourceName,
                vodId = vodId,
                title = title,
                posterUrl = poster,
                remarks = remarks,
                year = year,
                area = area,
                typeName = typeName,
                category = category,
                rating = rating,
                actor = actor,
                director = director,
                overview = content,
                updatedTime = updatedTime
            )
        }
        return result
    }

    fun parseVodJsonDetail(
        rawJson: String,
        sourceId: String,
        sourceName: String
    ): MediaDetail? {
        val listArray = extractListArray(rawJson) ?: return null
        val obj = listArray.optJSONObject(0) ?: return null
        val vodId = obj.optStringCompat("vod_id", "id")
        val title = obj.optStringCompat("vod_name", "name", "title").trim()
        if (vodId.isBlank() || title.isBlank()) return null

        val typeName = obj.optStringCompat("type_name", "vod_class", "category")
        val category = VarietyEpisodeParser.inferCategory(typeName, title)
        val remarks = obj.optStringCompat("vod_remarks", "remarks", "note")

        val playFrom = obj.optStringCompat("vod_play_from")
        val playUrl = obj.optStringCompat("vod_play_url")
        val lines = VarietyEpisodeParser.parsePlayLines(
            playFromRaw = playFrom,
            playUrlRaw = playUrl,
            sourceId = sourceId,
            sourceName = sourceName,
            category = category
        )
        val (count, latestLabel) = VarietyEpisodeParser.summarizeLatest(lines, remarks, category)

        val item = MediaItem(
            key = MediaItem.makeKey(sourceId, vodId),
            sourceId = sourceId,
            sourceName = sourceName,
            vodId = vodId,
            title = title,
            posterUrl = obj.optStringCompat("vod_pic", "pic", "poster"),
            remarks = remarks.ifBlank { latestLabel },
            year = obj.optStringCompat("vod_year", "year"),
            area = obj.optStringCompat("vod_area", "area"),
            typeName = typeName,
            category = category,
            rating = obj.optStringCompat("vod_douban_score", "vod_score", "score")
                .takeIf { it != "0" && it != "0.0" }.orEmpty(),
            actor = obj.optStringCompat("vod_actor", "actor"),
            director = obj.optStringCompat("vod_director", "director"),
            overview = cleanHtml(obj.optStringCompat("vod_content", "vod_blurb", "overview")),
            updatedTime = obj.optStringCompat("vod_time", "updated_at")
        )

        return MediaDetail(
            item = item,
            lines = lines,
            totalEpisodeCount = count,
            latestEpisodeLabel = latestLabel
        )
    }

    fun parseM3uPlaylist(
        rawText: String,
        sourceId: String,
        sourceName: String
    ): List<MediaItem> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<MediaItem>()
        var pendingTitle = ""
        var pendingLogo = ""
        var pendingGroup = ""
        var counter = 0

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingLogo = attrLogoRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                pendingGroup = attrGroupRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                val commaIdx = line.lastIndexOf(',')
                pendingTitle = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    "频道 ${counter + 1}"
                }
            } else if (!line.startsWith("#") &&
                (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true))
            ) {
                counter++
                val title = pendingTitle.ifBlank { "视频流 $counter" }
                val category = VarietyEpisodeParser.inferCategory(
                    typeName = pendingGroup,
                    title = title,
                    fallback = MediaCategory.MOVIE
                )
                val vodId = "m3u_$counter"
                result += MediaItem(
                    key = MediaItem.makeKey(sourceId, vodId),
                    sourceId = sourceId,
                    sourceName = sourceName,
                    vodId = vodId,
                    title = title,
                    posterUrl = pendingLogo,
                    remarks = pendingGroup.ifBlank { "直连流" },
                    typeName = pendingGroup.ifBlank { "M3U" },
                    category = category,
                    directPlayUrl = line
                )
                pendingTitle = ""
                pendingLogo = ""
                pendingGroup = ""
            }
        }
        return result
    }

    fun parseDoubanHotJson(rawJson: String, category: MediaCategory): List<MediaItem> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("subjects") ?: return emptyList()
        val items = mutableListOf<MediaItem>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optStringCompat("id")
            val title = obj.optStringCompat("title").trim()
            if (id.isBlank() || title.isBlank()) continue

            val cover = obj.optStringCompat("cover")
            val rate = obj.optStringCompat("rate")
            val epInfo = obj.optStringCompat("episodes_info")
            val isNew = obj.optBoolean("is_new", false)
            val remarks = when {
                epInfo.isNotBlank() -> epInfo
                isNew -> "新上线"
                else -> "近期热门"
            }

            items += MediaItem(
                key = MediaItem.makeKey(MediaItem.DISCOVERY_DOUBAN_SOURCE_ID, id),
                sourceId = MediaItem.DISCOVERY_DOUBAN_SOURCE_ID,
                sourceName = "豆瓣热门发现",
                vodId = id,
                title = title,
                posterUrl = cover,
                remarks = remarks,
                typeName = category.label,
                category = category,
                rating = rate
            )
        }
        return items
    }

    fun createSingleStreamDetail(item: MediaItem): MediaDetail {
        val ep = EpisodeItem(name = "立即播放", url = item.directPlayUrl, isExtra = false, sortKey = 1L)
        val line = PlayLine(
            lineName = item.sourceName,
            sourceId = item.sourceId,
            sourceName = item.sourceName,
            mainEpisodes = listOf(ep)
        )
        return MediaDetail(
            item = item,
            lines = listOf(line),
            totalEpisodeCount = 1,
            latestEpisodeLabel = item.remarks.ifBlank { "直连流" }
        )
    }

    private fun extractListArray(rawJson: String): JSONArray? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("list")
                    ?: root.optJSONObject("data")?.optJSONArray("list")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("data")
            }
        }.getOrNull()
    }

    private fun JSONObject.optStringCompat(vararg keys: String): String {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val value = opt(key) ?: continue
            val str = value.toString().trim()
            if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) {
                return str
            }
        }
        return ""
    }
}
