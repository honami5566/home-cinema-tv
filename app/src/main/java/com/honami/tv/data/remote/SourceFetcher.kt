package com.honami.tv.data.remote

import com.honami.tv.data.local.VideoSourceEntity
import com.honami.tv.data.model.EpisodeItem
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.MediaDetail
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.PlayLine
import com.honami.tv.data.model.SourceType
import com.honami.tv.data.parser.VodSourceParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class SourceFetcher(private val client: OkHttpClient) {

    /**
     * Built-in 100% open-licensed public demo catalog so users can verify TV playback
     * immediately after installing the APK, even before scanning to add external sources.
     */
    fun getBuiltInDemoItems(): List<MediaItem> {
        return listOf(
            MediaItem(
                key = MediaItem.makeKey(MediaItem.DEMO_SOURCE_ID, "demo_bbb"),
                sourceId = MediaItem.DEMO_SOURCE_ID,
                sourceName = "公开测试演示源",
                vodId = "demo_bbb",
                title = "Big Buck Bunny (1080P HLS 演示)",
                posterUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
                remarks = "HLS 高清测试流",
                year = "2008",
                area = "开源演示",
                typeName = "电影",
                category = MediaCategory.MOVIE,
                rating = "8.8",
                overview = "Blender 基金会开源动画短片，用于测试 Android 9.0 电视盒子的 HLS 流畅解码、遥控器快进与全屏缩放。",
                updatedTime = "内置演示",
                directPlayUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
            ),
            MediaItem(
                key = MediaItem.makeKey(MediaItem.DEMO_SOURCE_ID, "demo_sintel"),
                sourceId = MediaItem.DEMO_SOURCE_ID,
                sourceName = "公开测试演示源",
                vodId = "demo_sintel",
                title = "Sintel 寻龙少女 (多集演示)",
                posterUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
                remarks = "共2集 测试",
                year = "2010",
                area = "开源演示",
                typeName = "电视剧",
                category = MediaCategory.DRAMA,
                rating = "9.0",
                overview = "用于测试剧集选集、记忆断点续播、加入追更以及双线路切换功能。",
                updatedTime = "内置演示"
            ),
            MediaItem(
                key = MediaItem.makeKey(MediaItem.DEMO_SOURCE_ID, "demo_variety"),
                sourceId = MediaItem.DEMO_SOURCE_ID,
                sourceName = "公开测试演示源",
                vodId = "demo_variety",
                title = "开源影院综艺测试档 (期数/花絮分组演示)",
                posterUrl = "https://mango.blender.org/wp-content/uploads/2012/05/01_thom_celia_bridge.jpg",
                remarks = "更新至 2026-12-26期",
                year = "2026",
                area = "开源演示",
                typeName = "综艺",
                category = MediaCategory.VARIETY,
                rating = "8.5",
                overview = "演示 Honami TV 针对综艺节目的日期倒序排列、以及「加更/花絮」与「正片」自动分离功能。",
                updatedTime = "2026-12-26"
            )
        )
    }

    fun getBuiltInDemoDetail(vodId: String): MediaDetail? {
        val item = getBuiltInDemoItems().firstOrNull { it.vodId == vodId } ?: return null
        return when (vodId) {
            "demo_sintel" -> {
                val eps = listOf(
                    EpisodeItem("第1集 主线篇", "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8", false, 1L),
                    EpisodeItem("第2集 高清流", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", false, 2L)
                )
                MediaDetail(
                    item = item,
                    lines = listOf(
                        PlayLine("演示高清线路1", item.sourceId, item.sourceName, eps),
                        PlayLine("演示备用线路2", item.sourceId, item.sourceName, eps.reversed())
                    ),
                    totalEpisodeCount = 2,
                    latestEpisodeLabel = "更新至 第2集"
                )
            }
            "demo_variety" -> {
                val mainEps = listOf(
                    EpisodeItem("2026-12-26 第3期 年终特辑", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", false, 20261226L),
                    EpisodeItem("2026-12-19 第2期 幕后故事", "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8", false, 20261219L),
                    EpisodeItem("2026-12-12 第1期 先行首播", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", false, 20261212L)
                )
                val extraEps = listOf(
                    EpisodeItem("2026-12-26 第3期 加更版", "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8", true, 20261226L),
                    EpisodeItem("幕后花絮 彩蛋合集", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", true, 20261220L)
                )
                MediaDetail(
                    item = item,
                    lines = listOf(PlayLine("公开演示线路", item.sourceId, item.sourceName, mainEps, extraEps)),
                    totalEpisodeCount = 3,
                    latestEpisodeLabel = "更新至 2026-12-26 第3期"
                )
            }
            else -> VodSourceParser.createSingleStreamDetail(item)
        }
    }

    suspend fun fetchLatestFromSource(source: VideoSourceEntity, page: Int = 1): List<MediaItem> {
        return when (SourceType.fromCode(source.type)) {
            SourceType.DEMO -> getBuiltInDemoItems()
            SourceType.M3U -> {
                val raw = httpGet(source.url) ?: return emptyList()
                VodSourceParser.parseM3uPlaylist(raw, source.id, source.name)
            }
            SourceType.VOD_JSON -> {
                val reqUrl = buildVodUrl(source.url, mapOf("ac" to "detail", "pg" to page.toString()))
                val raw = httpGet(reqUrl) ?: return emptyList()
                VodSourceParser.parseVodJsonList(raw, source.id, source.name)
            }
        }
    }

    suspend fun searchInSource(source: VideoSourceEntity, keyword: String): List<MediaItem> {
        val clean = keyword.trim()
        if (clean.isEmpty()) return emptyList()

        return when (SourceType.fromCode(source.type)) {
            SourceType.DEMO -> getBuiltInDemoItems().filter {
                it.title.contains(clean, ignoreCase = true) || it.typeName.contains(clean, ignoreCase = true)
            }
            SourceType.M3U -> {
                val raw = httpGet(source.url) ?: return emptyList()
                VodSourceParser.parseM3uPlaylist(raw, source.id, source.name)
                    .filter { it.title.contains(clean, ignoreCase = true) || it.typeName.contains(clean, ignoreCase = true) }
            }
            SourceType.VOD_JSON -> {
                val reqUrl = buildVodUrl(source.url, mapOf("ac" to "detail", "wd" to clean))
                val raw = httpGet(reqUrl) ?: return emptyList()
                VodSourceParser.parseVodJsonList(raw, source.id, source.name)
            }
        }
    }

    suspend fun fetchDetailFromSource(source: VideoSourceEntity, vodId: String): MediaDetail? {
        return when (SourceType.fromCode(source.type)) {
            SourceType.DEMO -> getBuiltInDemoDetail(vodId)
            SourceType.M3U -> {
                val raw = httpGet(source.url) ?: return null
                val item = VodSourceParser.parseM3uPlaylist(raw, source.id, source.name)
                    .firstOrNull { it.vodId == vodId } ?: return null
                VodSourceParser.createSingleStreamDetail(item)
            }
            SourceType.VOD_JSON -> {
                val reqUrl = buildVodUrl(source.url, mapOf("ac" to "detail", "ids" to vodId))
                val raw = httpGet(reqUrl) ?: return null
                VodSourceParser.parseVodJsonDetail(raw, source.id, source.name)
            }
        }
    }

    suspend fun testSourceConnectivity(url: String, type: SourceType): Pair<Boolean, String> {
        if (type == SourceType.DEMO) return true to "内置公开测试源正常"
        val start = System.currentTimeMillis()
        val testUrl = when (type) {
            SourceType.VOD_JSON -> buildVodUrl(url, mapOf("ac" to "list", "pg" to "1"))
            SourceType.M3U -> url
            SourceType.DEMO -> url
        }
        val body = httpGet(testUrl)
            ?: return false to "连接超时或无法访问，请检查地址是否正确"
        val elapsed = System.currentTimeMillis() - start

        return when (type) {
            SourceType.VOD_JSON -> {
                val items = VodSourceParser.parseVodJsonList(body, "test", "test")
                if (items.isNotEmpty()) {
                    true to "连接成功（${elapsed}ms，解析到 ${items.size} 条影视）"
                } else {
                    false to "返回内容非标准 VOD JSON 格式（耗时 ${elapsed}ms）"
                }
            }
            SourceType.M3U -> {
                val items = VodSourceParser.parseM3uPlaylist(body, "test", "test")
                if (items.isNotEmpty()) {
                    true to "连接成功（${elapsed}ms，解析到 ${items.size} 条播放流）"
                } else {
                    false to "未解析到有效 M3U/M3U8 播放地址"
                }
            }
            SourceType.DEMO -> true to "正常"
        }
    }

    /**
     * Fetches public Douban trending discovery lists using residential IP directly.
     * Gracefully returns empty list if rate-limited or offline.
     */
    suspend fun fetchDoubanDiscovery(category: MediaCategory): List<MediaItem> {
        val (type, tag) = when (category) {
            MediaCategory.MOVIE -> "movie" to "最新"
            MediaCategory.DRAMA -> "tv" to "热门"
            MediaCategory.VARIETY -> "tv" to "综艺"
            MediaCategory.ANIME -> "tv" to "日本动画"
            MediaCategory.ALL -> "tv" to "热门"
        }
        val encodedTag = withContext(Dispatchers.IO) { URLEncoder.encode(tag, "UTF-8") }
        val url = "https://movie.douban.com/j/search_subjects?type=$type&tag=$encodedTag&sort=time&page_limit=24&page_start=0"
        val body = httpGet(url, referer = "https://movie.douban.com/") ?: return emptyList()
        return VodSourceParser.parseDoubanHotJson(body, category)
    }

    private suspend fun httpGet(url: String, referer: String? = null): String? = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder().url(url).get()
            if (!referer.isNullOrBlank()) {
                builder.header("Referer", referer)
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun buildVodUrl(baseUrl: String, params: Map<String, String>): String {
        val parsed = baseUrl.trim().toHttpUrlOrNull() ?: return baseUrl
        val builder = parsed.newBuilder()
        params.forEach { (k, v) -> builder.setQueryParameter(k, v) }
        return builder.build().toString()
    }
}
