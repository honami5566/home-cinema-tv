package com.honami.tv.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaCategory(val id: String, val label: String) {
    ALL("all", "全部"),
    DRAMA("drama", "电视剧"),
    MOVIE("movie", "电影"),
    VARIETY("variety", "综艺"),
    ANIME("anime", "动漫");

    companion object {
        fun fromId(id: String): MediaCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DRAMA
    }
}

@Serializable
enum class SourceType(val code: String, val label: String) {
    VOD_JSON("vod_json", "标准 VOD JSON 源"),
    M3U("m3u", "M3U / M3U8 列表源"),
    DEMO("demo", "内置公开测试源");

    companion object {
        fun fromCode(code: String): SourceType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: VOD_JSON
    }
}

@Serializable
data class MediaItem(
    val key: String,
    val sourceId: String,
    val sourceName: String,
    val vodId: String,
    val title: String,
    val posterUrl: String = "",
    val remarks: String = "",
    val year: String = "",
    val area: String = "",
    val typeName: String = "",
    val category: MediaCategory = MediaCategory.DRAMA,
    val rating: String = "",
    val actor: String = "",
    val director: String = "",
    val overview: String = "",
    val updatedTime: String = "",
    val directPlayUrl: String = ""
) {
    val isDiscoveryOnly: Boolean
        get() = sourceId == DISCOVERY_DOUBAN_SOURCE_ID

    companion object {
        const val DISCOVERY_DOUBAN_SOURCE_ID = "discovery_douban"
        const val DEMO_SOURCE_ID = "builtin_demo"

        fun makeKey(sourceId: String, vodId: String): String = "$sourceId::$vodId"
    }
}

@Serializable
data class EpisodeItem(
    val name: String,
    val url: String,
    val isExtra: Boolean = false,
    val sortKey: Long = 0L
)

@Serializable
data class PlayLine(
    val lineName: String,
    val sourceId: String,
    val sourceName: String,
    val mainEpisodes: List<EpisodeItem>,
    val extraEpisodes: List<EpisodeItem> = emptyList()
)

data class MediaDetail(
    val item: MediaItem,
    val lines: List<PlayLine>,
    val totalEpisodeCount: Int,
    val latestEpisodeLabel: String
)

@Serializable
data class VideoSourceBackup(
    val id: String,
    val name: String,
    val url: String,
    val type: String,
    val enabled: Boolean,
    val priority: Int
)

@Serializable
data class SubscriptionBackup(
    val mediaKey: String,
    val sourceId: String,
    val sourceName: String,
    val vodId: String,
    val title: String,
    val posterUrl: String,
    val category: String,
    val lastSeenEpisodeCount: Int,
    val latestEpisodeCount: Int,
    val latestRemarks: String,
    val hasNewUpdate: Boolean,
    val updatedAt: Long
)

@Serializable
data class WatchHistoryBackup(
    val mediaKey: String,
    val sourceId: String,
    val sourceName: String,
    val vodId: String,
    val title: String,
    val posterUrl: String,
    val category: String,
    val episodeName: String,
    val episodeIndex: Int,
    val lineName: String,
    val positionMs: Long,
    val durationMs: Long,
    val skipIntroSec: Int,
    val updatedAt: Long
)

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long,
    val sources: List<VideoSourceBackup>,
    val subscriptions: List<SubscriptionBackup>,
    val history: List<WatchHistoryBackup>
)
