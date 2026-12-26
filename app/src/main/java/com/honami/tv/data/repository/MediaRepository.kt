package com.honami.tv.data.repository

import com.honami.tv.data.local.CachedFeedEntity
import com.honami.tv.data.local.HonamiDao
import com.honami.tv.data.local.SubscriptionEntity
import com.honami.tv.data.local.VideoSourceEntity
import com.honami.tv.data.local.WatchHistoryEntity
import com.honami.tv.data.model.BackupPayload
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.MediaDetail
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.PlayLine
import com.honami.tv.data.model.SourceType
import com.honami.tv.data.model.SubscriptionBackup
import com.honami.tv.data.model.VideoSourceBackup
import com.honami.tv.data.model.WatchHistoryBackup
import com.honami.tv.data.remote.SourceFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class MediaRepository(
    private val dao: HonamiDao,
    private val fetcher: SourceFetcher
) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    companion object {
        private const val FEED_CACHE_TTL_MS = 3 * 60 * 60 * 1000L // 3 hours local cache
    }

    fun observeSources(): Flow<List<VideoSourceEntity>> = dao.observeSources()
    fun observeHistory(): Flow<List<WatchHistoryEntity>> = dao.observeHistory()
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = dao.observeSubscriptions()

    suspend fun ensureDefaultDemoSource() {
        val existing = dao.getAllSources()
        if (existing.isEmpty()) {
            dao.upsertSource(
                VideoSourceEntity(
                    id = MediaItem.DEMO_SOURCE_ID,
                    name = "公开测试演示源 (内置)",
                    url = "builtin://demo",
                    type = SourceType.DEMO.code,
                    enabled = true,
                    priority = 999
                )
            )
        }
    }

    suspend fun addOrUpdateSource(
        name: String,
        url: String,
        type: SourceType,
        id: String? = null
    ): VideoSourceEntity {
        val cleanName = name.trim().ifBlank { "外部数据源" }
        val cleanUrl = url.trim()
        val entity = VideoSourceEntity(
            id = id ?: "src_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            url = cleanUrl,
            type = type.code,
            enabled = true,
            priority = if (type == SourceType.DEMO) 999 else 10
        )
        dao.upsertSource(entity)
        dao.clearFeedCache()
        return entity
    }

    suspend fun deleteSource(id: String) {
        dao.deleteSource(id)
        dao.clearFeedCache()
    }

    suspend fun toggleSource(id: String, enabled: Boolean) {
        dao.setSourceEnabled(id, enabled)
        dao.clearFeedCache()
    }

    suspend fun testSource(url: String, type: SourceType): Pair<Boolean, String> =
        fetcher.testSourceConnectivity(url, type)

    suspend fun getAllSources(): List<VideoSourceEntity> = dao.getAllSources()

    /**
     * Loads latest updates aggregated across all enabled sources (non-demo sources prioritized).
     */
    suspend fun loadLatestUpdates(forceRefresh: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        val cacheKey = "latest_updates_all"
        if (!forceRefresh) {
            readCachedMediaList(cacheKey)?.let { return@withContext it }
        }

        val sources = dao.getEnabledSources()
        val activeSources = sources.filter { it.type != SourceType.DEMO.code }.ifEmpty { sources }

        val merged = coroutineScope {
            activeSources.take(5).map { src ->
                async { runCatching { fetcher.fetchLatestFromSource(src, page = 1) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }

        val deduped = merged
            .distinctBy { "${it.sourceId}::${it.vodId}" }
            .sortedByDescending { it.updatedTime }

        if (deduped.isNotEmpty()) {
            writeCachedMediaList(cacheKey, deduped)
        }
        deduped
    }

    /**
     * Loads Douban hot discovery for a specific category (Movie / Drama / Variety / Anime),
     * backed by 3-hour local Room cache so opening TV screens is instantaneous.
     */
    suspend fun loadDiscoveryFeed(category: MediaCategory, forceRefresh: Boolean = false): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val cacheKey = "discovery_${category.id}"
            if (!forceRefresh) {
                readCachedMediaList(cacheKey)?.let { return@withContext it }
            }
            val list = runCatching { fetcher.fetchDoubanDiscovery(category) }.getOrDefault(emptyList())
            if (list.isNotEmpty()) {
                writeCachedMediaList(cacheKey, list)
            }
            list
        }

    /**
     * Searches across all enabled external sources concurrently.
     */
    suspend fun searchAllSources(keyword: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val sources = dao.getEnabledSources()
        val targetSources = sources.filter { it.type != SourceType.DEMO.code }.ifEmpty { sources }

        coroutineScope {
            targetSources.map { src ->
                async { runCatching { fetcher.searchInSource(src, clean) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }.distinctBy { it.key }
    }

    /**
     * Resolves full media detail & aggregates play lines across enabled sources.
     * If the clicked item is a Douban discovery card, automatically searches user's external sources by title!
     */
    suspend fun loadMediaDetail(item: MediaItem): MediaDetail = withContext(Dispatchers.IO) {
        val sources = dao.getEnabledSources()
        val allLines = mutableListOf<PlayLine>()
        var resolvedItem = item

        if (!item.isDiscoveryOnly) {
            val primarySource = sources.firstOrNull { it.id == item.sourceId }
            if (primarySource != null) {
                val primaryDetail = runCatching { fetcher.fetchDetailFromSource(primarySource, item.vodId) }.getOrNull()
                if (primaryDetail != null) {
                    resolvedItem = primaryDetail.item
                    allLines += primaryDetail.lines
                }
            }
        }

        // Cross-source aggregation: find matching lines from other enabled external sources by title
        val otherSources = sources.filter {
            it.id != item.sourceId && (it.type != SourceType.DEMO.code || allLines.isEmpty())
        }.take(4)

        val extraDetails = coroutineScope {
            otherSources.map { src ->
                async {
                    runCatching {
                        val matches = fetcher.searchInSource(src, resolvedItem.title)
                        val exact = matches.firstOrNull { normalizeTitle(it.title) == normalizeTitle(resolvedItem.title) }
                            ?: matches.firstOrNull { it.title.contains(resolvedItem.title, ignoreCase = true) }
                            ?: return@runCatching null
                        fetcher.fetchDetailFromSource(src, exact.vodId)
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        extraDetails.forEach { detail ->
            allLines += detail.lines
            if (resolvedItem.overview.isBlank() && detail.item.overview.isNotBlank()) {
                resolvedItem = resolvedItem.copy(
                    overview = detail.item.overview,
                    actor = resolvedItem.actor.ifBlank { detail.item.actor },
                    director = resolvedItem.director.ifBlank { detail.item.director },
                    year = resolvedItem.year.ifBlank { detail.item.year },
                    area = resolvedItem.area.ifBlank { detail.item.area }
                )
            }
        }

        val maxCount = allLines.maxOfOrNull { it.mainEpisodes.size } ?: 0
        val latestLabel = allLines.firstOrNull()?.let { line ->
            val ep = if (resolvedItem.category == MediaCategory.VARIETY) {
                line.mainEpisodes.firstOrNull()?.name
            } else {
                line.mainEpisodes.lastOrNull()?.name
            }
            ep ?: resolvedItem.remarks
        } ?: resolvedItem.remarks

        // Clear "new update" badge once user opens the detail page
        dao.getSubscription(item.key)?.let { sub ->
            if (sub.hasNewUpdate || maxCount > sub.lastSeenEpisodeCount) {
                dao.upsertSubscription(
                    sub.copy(
                        lastSeenEpisodeCount = maxOf(sub.lastSeenEpisodeCount, maxCount),
                        latestEpisodeCount = maxOf(sub.latestEpisodeCount, maxCount),
                        latestRemarks = latestLabel.ifBlank { sub.latestRemarks },
                        hasNewUpdate = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        MediaDetail(
            item = resolvedItem,
            lines = allLines,
            totalEpisodeCount = maxCount,
            latestEpisodeLabel = latestLabel
        )
    }

    /**
     * Silently checks subscribed TV shows & variety shows for new episodes on app launch.
     */
    suspend fun checkSubscriptionUpdates(): Int = withContext(Dispatchers.IO) {
        val subs = dao.getAllSubscriptions()
        if (subs.isEmpty()) return@withContext 0
        val sourceMap = dao.getEnabledSources().associateBy { it.id }
        val updatedCount = AtomicInteger(0)

        coroutineScope {
            subs.take(15).map { sub ->
                async {
                    val src = sourceMap[sub.sourceId] ?: return@async
                    val detail = runCatching { fetcher.fetchDetailFromSource(src, sub.vodId) }.getOrNull()
                        ?: return@async
                    val newestCount = detail.totalEpisodeCount
                    val newestRemarks = detail.latestEpisodeLabel.ifBlank { detail.item.remarks }
                    val hasNew = (newestCount > sub.lastSeenEpisodeCount && newestCount > 0) ||
                        (newestRemarks.isNotBlank() && sub.latestRemarks.isNotBlank() && newestRemarks != sub.latestRemarks)

                    if (hasNew) {
                        updatedCount.incrementAndGet()
                        dao.upsertSubscription(
                            sub.copy(
                                latestEpisodeCount = maxOf(newestCount, sub.latestEpisodeCount),
                                latestRemarks = newestRemarks,
                                hasNewUpdate = true,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }.awaitAll()
        }
        updatedCount.get()
    }

    suspend fun toggleSubscription(detail: MediaDetail): Boolean {
        val existing = dao.getSubscription(detail.item.key)
        return if (existing != null) {
            dao.deleteSubscription(detail.item.key)
            false
        } else {
            dao.upsertSubscription(
                SubscriptionEntity(
                    mediaKey = detail.item.key,
                    sourceId = detail.item.sourceId,
                    sourceName = detail.item.sourceName,
                    vodId = detail.item.vodId,
                    title = detail.item.title,
                    posterUrl = detail.item.posterUrl,
                    category = detail.item.category.id,
                    lastSeenEpisodeCount = detail.totalEpisodeCount,
                    latestEpisodeCount = detail.totalEpisodeCount,
                    latestRemarks = detail.latestEpisodeLabel.ifBlank { detail.item.remarks },
                    hasNewUpdate = false
                )
            )
            true
        }
    }

    suspend fun isSubscribed(mediaKey: String): Boolean = dao.getSubscription(mediaKey) != null

    suspend fun saveWatchProgress(
        item: MediaItem,
        episodeName: String,
        episodeIndex: Int,
        lineName: String,
        positionMs: Long,
        durationMs: Long,
        skipIntroSec: Int
    ) {
        dao.upsertHistory(
            WatchHistoryEntity(
                mediaKey = item.key,
                sourceId = item.sourceId,
                sourceName = item.sourceName,
                vodId = item.vodId,
                title = item.title,
                posterUrl = item.posterUrl,
                category = item.category.id,
                episodeName = episodeName,
                episodeIndex = episodeIndex,
                lineName = lineName,
                positionMs = positionMs,
                durationMs = durationMs,
                skipIntroSec = skipIntroSec,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getWatchProgress(mediaKey: String): WatchHistoryEntity? = dao.getHistory(mediaKey)

    suspend fun clearAllHistory() = dao.clearHistory()

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val payload = BackupPayload(
            exportedAt = System.currentTimeMillis(),
            sources = dao.getAllSources().map {
                VideoSourceBackup(it.id, it.name, it.url, it.type, it.enabled, it.priority)
            },
            subscriptions = dao.getAllSubscriptions().map {
                SubscriptionBackup(
                    it.mediaKey, it.sourceId, it.sourceName, it.vodId, it.title, it.posterUrl,
                    it.category, it.lastSeenEpisodeCount, it.latestEpisodeCount,
                    it.latestRemarks, it.hasNewUpdate, it.updatedAt
                )
            },
            history = dao.getAllHistory().map {
                WatchHistoryBackup(
                    it.mediaKey, it.sourceId, it.sourceName, it.vodId, it.title, it.posterUrl,
                    it.category, it.episodeName, it.episodeIndex, it.lineName,
                    it.positionMs, it.durationMs, it.skipIntroSec, it.updatedAt
                )
            }
        )
        json.encodeToString(payload)
    }

    suspend fun importBackupJson(rawJson: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.decodeFromString<BackupPayload>(rawJson)
            payload.sources.forEach {
                dao.upsertSource(
                    VideoSourceEntity(it.id, it.name, it.url, it.type, it.enabled, it.priority)
                )
            }
            payload.subscriptions.forEach {
                dao.upsertSubscription(
                    SubscriptionEntity(
                        it.mediaKey, it.sourceId, it.sourceName, it.vodId, it.title, it.posterUrl,
                        it.category, it.lastSeenEpisodeCount, it.latestEpisodeCount,
                        it.latestRemarks, it.hasNewUpdate, it.updatedAt
                    )
                )
            }
            payload.history.forEach {
                dao.upsertHistory(
                    WatchHistoryEntity(
                        it.mediaKey, it.sourceId, it.sourceName, it.vodId, it.title, it.posterUrl,
                        it.category, it.episodeName, it.episodeIndex, it.lineName,
                        it.positionMs, it.durationMs, it.skipIntroSec, it.updatedAt
                    )
                )
            }
            dao.clearFeedCache()
            "已恢复 ${payload.sources.size} 个数据源、${payload.subscriptions.size} 条追更、${payload.history.size} 条历史记录"
        }
    }

    private suspend fun readCachedMediaList(cacheKey: String): List<MediaItem>? {
        val cached = dao.getCachedFeed(cacheKey) ?: return null
        if (System.currentTimeMillis() - cached.cachedAt > FEED_CACHE_TTL_MS) return null
        return runCatching { json.decodeFromString<List<MediaItem>>(cached.payloadJson) }.getOrNull()
    }

    private suspend fun writeCachedMediaList(cacheKey: String, items: List<MediaItem>) {
        val raw = runCatching { json.encodeToString(items) }.getOrNull() ?: return
        dao.upsertCachedFeed(CachedFeedEntity(cacheKey, raw, System.currentTimeMillis()))
    }

    private fun normalizeTitle(title: String): String {
        return title.lowercase()
            .replace(Regex("[\\s·・:：\\-—《》「」()（）]"), "")
            .trim()
    }
}
