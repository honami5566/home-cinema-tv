package com.honami.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.honami.tv.data.local.SubscriptionEntity
import com.honami.tv.data.local.WatchHistoryEntity
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.MediaItem
import com.honami.tv.ui.MainUiState
import com.honami.tv.ui.components.EmptyStateHint
import com.honami.tv.ui.components.MediaHorizontalRow
import com.honami.tv.ui.components.MediaPosterGrid
import com.honami.tv.ui.components.TvActionButton
import com.honami.tv.ui.components.TvPosterCard
import com.honami.tv.ui.theme.CinemaColors

@Composable
fun HomeScreen(
    uiState: MainUiState,
    subscriptions: List<SubscriptionEntity>,
    history: List<WatchHistoryEntity>,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onSubscriptionClick: (SubscriptionEntity) -> Unit,
    onHistoryClick: (WatchHistoryEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        item(key = "home_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "家庭影院", style = MaterialTheme.typography.headlineMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "电视剧 · 电影 · 综艺 · 最新更新一站追看",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvActionButton(
                        text = "刷新更新",
                        icon = Icons.Default.Refresh,
                        onClick = onRefresh
                    )
                    TvActionButton(
                        text = "手机扫码配源",
                        primary = true,
                        onClick = onOpenSettings
                    )
                }
            }
        }

        if (uiState.isLoadingHome && uiState.latestUpdates.isEmpty() && uiState.hotDramas.isEmpty()) {
            item(key = "home_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = CinemaColors.Accent)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("正在同步最新影视与更新列表...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Row 1: Subscribed shows with new-update highlights pinned first
        if (subscriptions.isNotEmpty()) {
            item(key = "row_subscriptions") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(bottom = 12.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(text = "我的追更", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.width(12.dp))
                        val newCount = subscriptions.count { it.hasNewUpdate }
                        Text(
                            text = if (newCount > 0) "有 $newCount 部更新了新集" else "共追更 ${subscriptions.size} 部",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (newCount > 0) CinemaColors.NewGreen else CinemaColors.TextSecondary
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        items(subscriptions, key = { it.mediaKey }) { sub ->
                            TvPosterCard(
                                title = sub.title,
                                posterUrl = sub.posterUrl,
                                badgeText = if (sub.hasNewUpdate) "有新集" else sub.latestRemarks.ifBlank { "追更中" },
                                badgeColor = if (sub.hasNewUpdate) CinemaColors.NewGreen else CinemaColors.Accent,
                                subtitle = sub.latestRemarks.ifBlank { sub.sourceName },
                                onClick = { onSubscriptionClick(sub) }
                            )
                        }
                    }
                }
            }
        }

        // Row 2: Continue watching history
        if (history.isNotEmpty()) {
            item(key = "row_history") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "继续观看",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        items(history.take(12), key = { it.mediaKey }) { item ->
                            val percent = if (item.durationMs > 0) {
                                ((item.positionMs * 100) / item.durationMs).coerceIn(0, 100)
                            } else 0L
                            TvPosterCard(
                                title = item.title,
                                posterUrl = item.posterUrl,
                                badgeText = "${item.episodeName} · $percent%",
                                badgeColor = CinemaColors.Accent,
                                subtitle = item.lineName,
                                onClick = { onHistoryClick(item) }
                            )
                        }
                    }
                }
            }
        }

        // Row 3: Latest updates from user's configured sources
        if (uiState.latestUpdates.isNotEmpty()) {
            item(key = "row_latest") {
                MediaHorizontalRow(
                    title = "最新更新",
                    subtitle = "来自已启用数据源的最新片源",
                    items = uiState.latestUpdates.take(20),
                    onItemClick = onItemClick
                )
            }
        }

        // Row 4: Hot Dramas (Douban Discovery -> auto-matches external sources on click)
        if (uiState.hotDramas.isNotEmpty()) {
            item(key = "row_hot_drama") {
                MediaHorizontalRow(
                    title = "近期热播剧集",
                    subtitle = "点击自动跨源搜索播放线路",
                    items = uiState.hotDramas,
                    onItemClick = onItemClick
                )
            }
        }

        // Row 5: Hot Variety Shows
        if (uiState.hotVariety.isNotEmpty()) {
            item(key = "row_hot_variety") {
                MediaHorizontalRow(
                    title = "热门综艺更新",
                    subtitle = "支持按期数/日期倒序与花絮分离",
                    items = uiState.hotVariety,
                    onItemClick = onItemClick
                )
            }
        }

        // Row 6: Hot Movies
        if (uiState.hotMovies.isNotEmpty()) {
            item(key = "row_hot_movies") {
                MediaHorizontalRow(
                    title = "最新热门电影",
                    subtitle = "院线及近期高分新片",
                    items = uiState.hotMovies,
                    onItemClick = onItemClick
                )
            }
        }
    }
}

@Composable
fun UpdatesScreen(
    uiState: MainUiState,
    onSelectCategory: (MediaCategory) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onItemClick: (MediaItem) -> Unit
) {
    val allCombined = buildList {
        addAll(uiState.latestUpdates)
        when (uiState.updatesCategoryFilter) {
            MediaCategory.DRAMA -> addAll(uiState.hotDramas)
            MediaCategory.MOVIE -> addAll(uiState.hotMovies)
            MediaCategory.VARIETY -> addAll(uiState.hotVariety)
            MediaCategory.ALL -> {
                addAll(uiState.hotDramas.take(8))
                addAll(uiState.hotVariety.take(8))
                addAll(uiState.hotMovies.take(8))
            }
            MediaCategory.ANIME -> Unit
        }
    }.distinctBy { it.key }

    val filtered = if (uiState.updatesCategoryFilter == MediaCategory.ALL) {
        allCombined
    } else {
        allCombined.filter { it.category == uiState.updatesCategoryFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = "最新更新", style = MaterialTheme.typography.headlineMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "聚合已配片源最新入库与近期热播（共 ${filtered.size} 部）",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            TvActionButton(
                text = "立即刷新",
                icon = Icons.Default.Refresh,
                onClick = onRefresh
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                MediaCategory.ALL,
                MediaCategory.DRAMA,
                MediaCategory.VARIETY,
                MediaCategory.MOVIE,
                MediaCategory.ANIME
            ).forEach { cat ->
                TvActionButton(
                    text = cat.label,
                    selected = uiState.updatesCategoryFilter == cat,
                    onClick = { onSelectCategory(cat) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (filtered.isEmpty()) {
            EmptyStateHint(
                title = "当前分类暂无最新更新",
                description = "你可以用手机扫码添加外部标准 VOD 数据源，系统会自动拉取该分类的最新更新。",
                actionLabel = "前往扫码配源",
                onAction = onOpenSettings
            )
        } else {
            MediaPosterGrid(
                items = filtered,
                onItemClick = onItemClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun CategoryGridScreen(
    category: MediaCategory,
    latestFromSources: List<MediaItem>,
    discoveryItems: List<MediaItem>,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onItemClick: (MediaItem) -> Unit
) {
    val items = (latestFromSources.filter { it.category == category } + discoveryItems)
        .distinctBy { it.key }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = category.label, style = MaterialTheme.typography.headlineMedium)
                Spacer(modifier = Modifier.height(4.dp))
                val tip = if (category == MediaCategory.VARIETY) {
                    "已开启综艺模式：详情页自动将最新一期排在最前，并隔离加更与花絮"
                } else {
                    "包含已启用片源与热门发现（共 ${items.size} 部）"
                }
                Text(text = tip, style = MaterialTheme.typography.bodyMedium)
            }
            TvActionButton(
                text = "刷新片库",
                icon = Icons.Default.Refresh,
                onClick = onRefresh
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (items.isEmpty()) {
            EmptyStateHint(
                title = "暂无${category.label}内容",
                description = "用手机扫码进入「配源与设置」添加外部数据源后即可浏览完整海报墙。",
                actionLabel = "扫码添加数据源",
                onAction = onOpenSettings
            )
        } else {
            MediaPosterGrid(
                items = items,
                onItemClick = onItemClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
