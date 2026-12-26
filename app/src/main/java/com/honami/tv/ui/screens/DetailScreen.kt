package com.honami.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.honami.tv.data.local.WatchHistoryEntity
import com.honami.tv.data.model.MediaDetail
import com.honami.tv.ui.components.EmptyStateHint
import com.honami.tv.ui.components.TvActionButton
import com.honami.tv.ui.theme.CinemaColors

@Composable
fun DetailScreen(
    detail: MediaDetail,
    isLoading: Boolean,
    isSubscribed: Boolean,
    history: WatchHistoryEntity?,
    onBack: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayEpisode: (lineIndex: Int, episodeIndex: Int, isExtra: Boolean, resume: Boolean) -> Unit
) {
    var selectedLineIdx by remember(detail.item.key, detail.lines.size) { mutableIntStateOf(0) }
    var showExtrasTab by remember(detail.item.key) { mutableStateOf(false) }
    var reverseOrder by remember(detail.item.key) { mutableStateOf(false) }
    val playBtnFocus = remember { FocusRequester() }

    LaunchedEffect(detail.item.key, isLoading) {
        if (!isLoading) {
            runCatching { playBtnFocus.requestFocus() }
        }
    }

    val safeLineIdx = selectedLineIdx.coerceIn(0, (detail.lines.size - 1).coerceAtLeast(0))
    val currentLine = detail.lines.getOrNull(safeLineIdx)
    val rawEpisodes = if (showExtrasTab) {
        currentLine?.extraEpisodes.orEmpty()
    } else {
        currentLine?.mainEpisodes.orEmpty()
    }
    val displayEpisodes = if (reverseOrder) rawEpisodes.reversed() else rawEpisodes

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // Left fixed Cinema metadata pane
        Column(
            modifier = Modifier
                .width(320.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
        ) {
            TvActionButton(
                text = "返回",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .aspectRatio(0.70f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CinemaColors.Surface)
                        .border(1.dp, CinemaColors.Divider, RoundedCornerShape(12.dp))
                ) {
                    if (detail.item.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(detail.item.posterUrl)
                                .size(320, 460)
                                .crossfade(true)
                                .build(),
                            contentDescription = detail.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.item.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val metaLine = listOf(
                        detail.item.year,
                        detail.item.area,
                        detail.item.typeName.ifBlank { detail.item.category.label }
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(text = metaLine, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (detail.item.rating.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "评分 ${detail.item.rating}",
                            color = CinemaColors.Gold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (detail.latestEpisodeLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = detail.latestEpisodeLabel,
                            color = CinemaColors.Accent,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val primaryPlayLabel = if (history != null) {
                "继续播放 (${history.episodeName})"
            } else {
                "立即播放"
            }

            TvActionButton(
                text = primaryPlayLabel,
                icon = Icons.Default.PlayArrow,
                primary = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(playBtnFocus),
                onClick = {
                    val resumeEp = history?.episodeIndex ?: 0
                    onPlayEpisode(safeLineIdx, resumeEp, false, history != null)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            TvActionButton(
                text = if (isSubscribed) "已在追更中（有新集提醒）" else "加入追更提醒",
                icon = if (isSubscribed) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                selected = isSubscribed,
                modifier = Modifier.fillMaxWidth(),
                onClick = onToggleSubscribe
            )

            if (detail.item.actor.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "主演：${detail.item.actor}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (detail.item.overview.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = detail.item.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 7,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right full-height Play Lines + Episode Selector pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(CinemaColors.Sidebar)
                .border(1.dp, CinemaColors.Divider, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = CinemaColors.Accent)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("正在跨源聚合播放线路与分集列表...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (detail.lines.isEmpty()) {
                EmptyStateHint(
                    title = "暂未找到可直接播放的线路",
                    description = "当前影片来自热门发现或暂无匹配源。请用手机扫码前往「配源与设置」添加外部数据源，系统会自动聚合可播线路。",
                    actionLabel = "前往手机扫码配源",
                    onAction = onOpenSettings
                )
            } else {
                // Play lines selector
                Text(
                    text = "播放线路（已自动聚合 ${detail.lines.size} 条，支持断流自动切换）",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(detail.lines) { idx, line ->
                        TvActionButton(
                            text = "${line.sourceName} · ${line.lineName}",
                            selected = idx == safeLineIdx,
                            onClick = {
                                selectedLineIdx = idx
                                showExtrasTab = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Main vs Extra (Variety bonus/clips separation) + Sort toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(
                            text = "正片 (${currentLine?.mainEpisodes?.size ?: 0})",
                            selected = !showExtrasTab,
                            onClick = { showExtrasTab = false }
                        )
                        val extraSize = currentLine?.extraEpisodes?.size ?: 0
                        if (extraSize > 0) {
                            TvActionButton(
                                text = "加更 / 花絮 ($extraSize)",
                                selected = showExtrasTab,
                                onClick = { showExtrasTab = true }
                            )
                        }
                    }

                    TvActionButton(
                        text = if (reverseOrder) "切换默认序" else "倒序看最新",
                        icon = Icons.Default.SwapVert,
                        onClick = { reverseOrder = !reverseOrder }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(displayEpisodes) { displayIdx, ep ->
                        val actualIdx = if (reverseOrder) {
                            (rawEpisodes.lastIndex - displayIdx).coerceAtLeast(0)
                        } else {
                            displayIdx
                        }
                        val isLastWatched = !showExtrasTab && history?.episodeIndex == actualIdx
                        TvActionButton(
                            text = if (isLastWatched) "▶ ${ep.name}" else ep.name,
                            selected = isLastWatched,
                            onClick = {
                                onPlayEpisode(safeLineIdx, actualIdx, showExtrasTab, isLastWatched)
                            }
                        )
                    }
                }
            }
        }
    }
}
