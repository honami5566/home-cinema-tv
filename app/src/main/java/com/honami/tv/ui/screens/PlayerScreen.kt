package com.honami.tv.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.ui.PlaybackSession
import com.honami.tv.ui.components.TvActionButton
import com.honami.tv.ui.theme.CinemaColors
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    session: PlaybackSession,
    playbackClient: OkHttpClient,
    onSaveProgress: (
        lineName: String,
        episodeName: String,
        episodeIndex: Int,
        positionMs: Long,
        durationMs: Long,
        skipIntroSec: Int
    ) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var currentLineIndex by remember(session) { mutableIntStateOf(session.lineIndex) }
    var currentEpIndex by remember(session) { mutableIntStateOf(session.episodeIndex) }
    var skipIntroSec by remember(session) { mutableIntStateOf(session.skipIntroSec) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var currentResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(session.startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showOsd by remember { mutableStateOf(true) }
    var showEpisodeBar by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var osdNonce by remember { mutableIntStateOf(0) }

    val failedLinesForEpisode = remember(currentEpIndex) { mutableSetOf<Int>() }
    var appliedInitialSeek by remember(currentLineIndex, currentEpIndex) { mutableStateOf(false) }

    val playerSurfaceFocus = remember { FocusRequester() }
    val playPauseBtnFocus = remember { FocusRequester() }

    val currentLine = session.detail.lines.getOrNull(currentLineIndex) ?: session.detail.lines.first()
    val episodeList = if (session.isExtraList && currentLine.extraEpisodes.isNotEmpty()) {
        currentLine.extraEpisodes
    } else {
        currentLine.mainEpisodes
    }
    val currentEpisode = episodeList.getOrNull(currentEpIndex) ?: episodeList.first()

    // Create Media3 ExoPlayer with tuned buffer limits for Android 9.0 low-RAM TV boxes
    val exoPlayer = remember {
        val dataSourceFactory = OkHttpDataSource.Factory(playbackClient)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 35_000, 1_500, 3_000)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
    }

    fun persistProgress() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        if (dur > 0 || pos > 3_000L) {
            onSaveProgress(
                currentLine.lineName,
                currentEpisode.name,
                currentEpIndex,
                pos,
                dur,
                skipIntroSec
            )
        }
    }

    fun switchToNextEpisode(): Boolean {
        val nextIdx = if (session.detail.item.category == MediaCategory.VARIETY) {
            currentEpIndex - 1
        } else {
            currentEpIndex + 1
        }
        return if (nextIdx in episodeList.indices) {
            persistProgress()
            currentEpIndex = nextIdx
            statusBanner = "即将播放：${episodeList[nextIdx].name}"
            true
        } else {
            false
        }
    }

    // Load media whenever line or episode changes
    LaunchedEffect(currentLineIndex, currentEpIndex) {
        isBuffering = true
        appliedInitialSeek = false
        val targetPos = if (currentEpIndex == session.episodeIndex && currentLineIndex == session.lineIndex) {
            session.startPositionMs
        } else {
            0L
        }
        exoPlayer.setMediaItem(Media3Item.fromUri(currentEpisode.url))
        exoPlayer.prepare()
        if (targetPos > 3_000L) {
            exoPlayer.seekTo(targetPos)
            appliedInitialSeek = true
            statusBanner = "已自动续播至 ${formatTime(targetPos)}"
        }
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    // Player event listener with automatic line failover & intro skip
    DisposableEffect(exoPlayer, currentLineIndex, currentEpIndex, skipIntroSec) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    if (!appliedInitialSeek && skipIntroSec > 0 && exoPlayer.currentPosition < skipIntroSec * 1000L) {
                        exoPlayer.seekTo(skipIntroSec * 1000L)
                        appliedInitialSeek = true
                        statusBanner = "已自动跳过片头 ${skipIntroSec} 秒"
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    if (!switchToNextEpisode()) {
                        statusBanner = "已播放至最后一集"
                        showOsd = true
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                failedLinesForEpisode.add(currentLineIndex)
                val fallbackIdx = session.detail.lines.indices.firstOrNull { idx ->
                    idx !in failedLinesForEpisode && session.detail.lines[idx].mainEpisodes.isNotEmpty()
                }
                if (fallbackIdx != null) {
                    val nextLine = session.detail.lines[fallbackIdx]
                    statusBanner = "线路异常，已自动切换至「${nextLine.lineName}」"
                    currentLineIndex = fallbackIdx
                    currentEpIndex = currentEpIndex.coerceIn(0, nextLine.mainEpisodes.lastIndex)
                } else {
                    isBuffering = false
                    showOsd = true
                    statusBanner = "播放失败：${error.errorCodeName}（可尝试切换其他线路）"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Always release MediaCodec decoders cleanly when leaving PlayerScreen (critical on Android 9.0)
    DisposableEffect(Unit) {
        onDispose {
            persistProgress()
            exoPlayer.release()
        }
    }

    // Poll progress & auto-save every 10 seconds
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            delay(1_000L)
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            tick++
            if (tick % 10 == 0 && exoPlayer.isPlaying) {
                persistProgress()
            }
        }
    }

    // Auto-hide OSD after 6 seconds of inactivity while playing
    LaunchedEffect(showOsd, showEpisodeBar, osdNonce, isPlaying) {
        if (showOsd && !showEpisodeBar && isPlaying) {
            delay(6_000L)
            showOsd = false
        }
    }

    // Auto-clear transient status banner
    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(3_500L)
            statusBanner = null
        }
    }

    // Manage focus cleanly between hidden D-pad surface and OSD buttons
    LaunchedEffect(showOsd) {
        delay(80L)
        if (showOsd) {
            runCatching { playPauseBtnFocus.requestFocus() }
        } else {
            runCatching { playerSurfaceFocus.requestFocus() }
        }
    }

    BackHandler {
        when {
            showEpisodeBar -> showEpisodeBar = false
            showOsd -> showOsd = false
            else -> {
                persistProgress()
                onExit()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerSurfaceFocus)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                osdNonce++
                when (keyEvent.key) {
                    Key.MediaPlayPause -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        showOsd = true
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!showOsd) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            showOsd = true
                            true
                        } else {
                            false // Let focused OSD button receive OK press
                        }
                    }
                    Key.DirectionLeft -> {
                        if (!showOsd) {
                            val target = (exoPlayer.currentPosition - 15_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            currentPositionMs = target
                            statusBanner = "快退 15 秒 (${formatTime(target)})"
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (!showOsd) {
                            val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                            val target = (exoPlayer.currentPosition + 15_000L).let {
                                if (maxDur > 0) it.coerceAtMost(maxDur) else it
                            }
                            exoPlayer.seekTo(target)
                            currentPositionMs = target
                            statusBanner = "快进 15 秒 (${formatTime(target)})"
                            true
                        } else false
                    }
                    Key.DirectionUp, Key.DirectionDown, Key.Menu -> {
                        if (!showOsd) {
                            showOsd = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    resizeMode = currentResizeMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.resizeMode = currentResizeMode
            }
        )

        if (isBuffering) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = CinemaColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "正在缓冲 ${currentEpisode.name}...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (statusBanner != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xD9111827))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(text = statusBanner.orEmpty(), color = CinemaColors.Accent, style = MaterialTheme.typography.labelLarge)
            }
        }

        if (showOsd) {
            // Top title bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xDD000000), Color.Transparent))
                    )
                    .padding(horizontal = 32.dp, vertical = 22.dp)
            ) {
                Column {
                    Text(
                        text = "${session.detail.item.title} · ${currentEpisode.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "当前线路：${currentLine.sourceName} - ${currentLine.lineName}  |  按返回键隐藏控制栏",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }

            // Bottom OSD panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xE8000000)))
                    )
                    .padding(horizontal = 32.dp, vertical = 24.dp)
            ) {
                val progress = if (durationMs > 0) {
                    (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = formatTime(currentPositionMs), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = CinemaColors.Accent,
                        trackColor = Color(0x55FFFFFF)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = formatTime(durationMs), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item(key = "ctrl_play") {
                        TvActionButton(
                            text = if (isPlaying) "暂停" else "播放",
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            primary = true,
                            modifier = Modifier.focusRequester(playPauseBtnFocus),
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                osdNonce++
                            }
                        )
                    }
                    item(key = "ctrl_rew") {
                        TvActionButton(
                            text = "-30s",
                            icon = Icons.Default.FastRewind,
                            onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 30_000L).coerceAtLeast(0L))
                                osdNonce++
                            }
                        )
                    }
                    item(key = "ctrl_fwd") {
                        TvActionButton(
                            text = "+30s",
                            icon = Icons.Default.FastForward,
                            onClick = {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 30_000L)
                                osdNonce++
                            }
                        )
                    }
                    if (episodeList.size > 1) {
                        item(key = "ctrl_next") {
                            TvActionButton(
                                text = "下一集",
                                icon = Icons.Default.SkipNext,
                                onClick = {
                                    if (!switchToNextEpisode()) {
                                        statusBanner = "已经是最后一集了"
                                    }
                                    osdNonce++
                                }
                            )
                        }
                        item(key = "ctrl_eps") {
                            TvActionButton(
                                text = "选集 (${episodeList.size})",
                                icon = Icons.AutoMirrored.Filled.List,
                                selected = showEpisodeBar,
                                onClick = {
                                    showEpisodeBar = !showEpisodeBar
                                    osdNonce++
                                }
                            )
                        }
                    }
                    if (session.detail.lines.size > 1) {
                        item(key = "ctrl_line") {
                            TvActionButton(
                                text = "换线路",
                                icon = Icons.Default.SwapHoriz,
                                onClick = {
                                    val nextLine = (currentLineIndex + 1) % session.detail.lines.size
                                    currentLineIndex = nextLine
                                    currentEpIndex = currentEpIndex.coerceIn(
                                        0,
                                        session.detail.lines[nextLine].mainEpisodes.lastIndex.coerceAtLeast(0)
                                    )
                                    statusBanner = "切换至：${session.detail.lines[nextLine].lineName}"
                                    osdNonce++
                                }
                            )
                        }
                    }
                    item(key = "ctrl_speed") {
                        TvActionButton(
                            text = "${playbackSpeed}x",
                            icon = Icons.Default.Speed,
                            onClick = {
                                playbackSpeed = when (playbackSpeed) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    2.0f -> 0.75f
                                    else -> 1.0f
                                }
                                statusBanner = "播放速度：${playbackSpeed}x"
                                osdNonce++
                            }
                        )
                    }
                    item(key = "ctrl_aspect") {
                        TvActionButton(
                            text = when (currentResizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "铺满"
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "裁剪"
                                else -> "原比例"
                            },
                            icon = Icons.Default.AspectRatio,
                            onClick = {
                                currentResizeMode = when (currentResizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                osdNonce++
                            }
                        )
                    }
                    item(key = "ctrl_skip") {
                        TvActionButton(
                            text = if (skipIntroSec > 0) "跳片头 ${skipIntroSec}s" else "跳片头:关",
                            selected = skipIntroSec > 0,
                            onClick = {
                                skipIntroSec = when (skipIntroSec) {
                                    0 -> 60
                                    60 -> 90
                                    90 -> 120
                                    else -> 0
                                }
                                statusBanner = if (skipIntroSec > 0) "本剧将自动跳过前 ${skipIntroSec} 秒片头" else "已关闭自动跳片头"
                                osdNonce++
                            }
                        )
                    }
                }

                if (showEpisodeBar) {
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        itemsIndexed(episodeList) { idx, ep ->
                            TvActionButton(
                                text = ep.name,
                                selected = idx == currentEpIndex,
                                onClick = {
                                    persistProgress()
                                    currentEpIndex = idx
                                    showEpisodeBar = false
                                    osdNonce++
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        "%02d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}
