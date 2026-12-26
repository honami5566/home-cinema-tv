package com.honami.tv.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.honami.tv.BuildConfig
import com.honami.tv.data.local.VideoSourceEntity
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.SourceType
import com.honami.tv.ui.MainUiState
import com.honami.tv.ui.components.EmptyStateHint
import com.honami.tv.ui.components.MediaPosterGrid
import com.honami.tv.ui.components.QrCodeCard
import com.honami.tv.ui.components.TvActionButton
import com.honami.tv.ui.theme.CinemaColors

private val QuickKeysRow1 = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I")
private val QuickKeysRow2 = listOf("J", "K", "L", "M", "N", "O", "P", "Q", "R")
private val QuickKeysRow3 = listOf("S", "T", "U", "V", "W", "X", "Y", "Z", "0")

@Composable
fun SearchScreen(
    uiState: MainUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onItemClick: (MediaItem) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Left: On-TV input + phone QR push card (scrollable for 960x540dp TV safety)
        Column(
            modifier = Modifier
                .width(310.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "全库搜片", style = MaterialTheme.typography.headlineMedium)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CinemaColors.Surface)
                    .border(1.5.dp, CinemaColors.Accent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (uiState.searchQuery.isEmpty()) {
                    Text(
                        text = "扫码用手机打字，或点下方字母",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                BasicTextField(
                    value = uiState.searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = CinemaColors.TextPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(CinemaColors.Accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvActionButton(
                    text = "搜索",
                    icon = Icons.Default.Search,
                    primary = true,
                    horizontalPadding = 12.dp,
                    verticalPadding = 8.dp,
                    modifier = Modifier.weight(1f),
                    onClick = onSearch
                )
                TvActionButton(
                    text = "退格",
                    icon = Icons.AutoMirrored.Filled.Backspace,
                    horizontalPadding = 10.dp,
                    verticalPadding = 8.dp,
                    onClick = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            onQueryChange(uiState.searchQuery.dropLast(1))
                        }
                    }
                )
                TvActionButton(
                    text = "清空",
                    horizontalPadding = 10.dp,
                    verticalPadding = 8.dp,
                    onClick = { onQueryChange("") }
                )
            }

            // Compact TV remote quick-key pad sized cleanly for 310dp width
            listOf(QuickKeysRow1, QuickKeysRow2, QuickKeysRow3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row.forEach { ch ->
                        TvActionButton(
                            text = ch,
                            horizontalPadding = 4.dp,
                            verticalPadding = 6.dp,
                            modifier = Modifier.weight(1f),
                            onClick = { onQueryChange(uiState.searchQuery + ch) }
                        )
                    }
                }
            }

            QrCodeCard(
                url = uiState.lanUrl,
                title = "手机扫码搜片（更轻松）",
                hint = "微信/浏览器扫码，在手机打字搜片并推送到电视",
                qrSize = 128.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Right: Search results grid
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Text(
                text = if (uiState.searchQuery.isBlank()) {
                    "搜索结果"
                } else {
                    "「${uiState.searchQuery}」的跨源搜索结果（${uiState.searchResults.size} 条）"
                },
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(14.dp))

            when {
                uiState.isSearching -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinemaColors.Accent)
                    }
                }
                uiState.searchResults.isEmpty() -> {
                    EmptyStateHint(
                        title = if (uiState.searchQuery.isBlank()) "还没有输入搜索词" else "未找到相关影视",
                        description = "直接用手机扫描左侧二维码，可以在手机上用拼音/语音搜索并一键推送播放。"
                    )
                }
                else -> {
                    MediaPosterGrid(
                        items = uiState.searchResults,
                        onItemClick = onItemClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    lanUrl: String,
    sources: List<VideoSourceEntity>,
    onToggleSource: (VideoSourceEntity) -> Unit,
    onDeleteSource: (VideoSourceEntity) -> Unit,
    onRestoreDemo: () -> Unit,
    onClearHistory: () -> Unit,
    onRefreshFeeds: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // Left: QR companion card + device diagnostics (scrollable for 960x540dp TV safety)
        Column(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(text = "配源与设置", style = MaterialTheme.typography.headlineMedium)

            QrCodeCard(
                url = lanUrl,
                title = "手机扫码管理数据源",
                hint = "手机和电视连同一个 Wi-Fi，扫码即可添加/测试外部源、批量导入或备份追更记录。",
                qrSize = 156.dp,
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CinemaColors.Surface)
                    .border(1.dp, CinemaColors.Divider, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("设备与运行信息", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "应用版本：家庭影院 v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "电视系统：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "运行模式：纯本机单 APK（零服务器依赖）",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Right: Configured sources list + maintenance actions
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已配置的外部数据源（${sources.size} 个）",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        text = "刷新片库",
                        icon = Icons.Default.Refresh,
                        onClick = onRefreshFeeds
                    )
                    TvActionButton(
                        text = "恢复测试源",
                        onClick = onRestoreDemo
                    )
                    TvActionButton(
                        text = "清空历史",
                        icon = Icons.Default.Delete,
                        onClick = onClearHistory
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (sources.isEmpty()) {
                EmptyStateHint(
                    title = "当前还没有数据源",
                    description = "请使用手机扫描左侧二维码，添加标准 VOD JSON 或 M3U 数据源。"
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(sources, key = { it.id }) { src ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CinemaColors.Surface)
                                .border(1.dp, CinemaColors.Divider, RoundedCornerShape(12.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = src.name + if (src.enabled) "" else "（已停用）",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (src.enabled) CinemaColors.TextPrimary else CinemaColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${SourceType.fromCode(src.type).label}  ·  ${src.url}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TvActionButton(
                                text = if (src.enabled) "停用" else "启用",
                                selected = src.enabled,
                                onClick = { onToggleSource(src) }
                            )
                            TvActionButton(
                                text = "删除",
                                onClick = { onDeleteSource(src) }
                            )
                        }
                    }
                }
            }
        }
    }
}
