package com.honami.tv.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_sources")
data class VideoSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val type: String, // vod_json | m3u | demo
    val enabled: Boolean = true,
    val priority: Int = 100,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val mediaKey: String,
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
    val skipIntroSec: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val mediaKey: String,
    val sourceId: String,
    val sourceName: String,
    val vodId: String,
    val title: String,
    val posterUrl: String,
    val category: String,
    val lastSeenEpisodeCount: Int = 0,
    val latestEpisodeCount: Int = 0,
    val latestRemarks: String = "",
    val hasNewUpdate: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_feeds")
data class CachedFeedEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val cachedAt: Long
)
