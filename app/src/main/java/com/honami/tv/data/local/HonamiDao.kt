package com.honami.tv.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HonamiDao {

    // --- Video Sources ---
    @Query("SELECT * FROM video_sources ORDER BY priority ASC, createdAt ASC")
    fun observeSources(): Flow<List<VideoSourceEntity>>

    @Query("SELECT * FROM video_sources ORDER BY priority ASC, createdAt ASC")
    suspend fun getAllSources(): List<VideoSourceEntity>

    @Query("SELECT * FROM video_sources WHERE enabled = 1 ORDER BY priority ASC, createdAt ASC")
    suspend fun getEnabledSources(): List<VideoSourceEntity>

    @Query("SELECT * FROM video_sources WHERE id = :id LIMIT 1")
    suspend fun getSourceById(id: String): VideoSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: VideoSourceEntity)

    @Query("DELETE FROM video_sources WHERE id = :id")
    suspend fun deleteSource(id: String)

    @Query("UPDATE video_sources SET enabled = :enabled WHERE id = :id")
    suspend fun setSourceEnabled(id: String, enabled: Boolean)

    // --- Watch History ---
    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC LIMIT 50")
    fun observeHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC")
    suspend fun getAllHistory(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getHistory(mediaKey: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE mediaKey = :mediaKey")
    suspend fun deleteHistory(mediaKey: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearHistory()

    // --- Subscriptions (追更) ---
    @Query("SELECT * FROM subscriptions ORDER BY hasNewUpdate DESC, updatedAt DESC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY hasNewUpdate DESC, updatedAt DESC")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE mediaKey = :mediaKey LIMIT 1")
    suspend fun getSubscription(mediaKey: String): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(entity: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE mediaKey = :mediaKey")
    suspend fun deleteSubscription(mediaKey: String)

    // --- Local Feed Cache ---
    @Query("SELECT * FROM cached_feeds WHERE cacheKey = :key LIMIT 1")
    suspend fun getCachedFeed(key: String): CachedFeedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedFeed(entity: CachedFeedEntity)

    @Query("DELETE FROM cached_feeds")
    suspend fun clearFeedCache()
}
