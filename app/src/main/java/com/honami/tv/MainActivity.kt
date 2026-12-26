package com.honami.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.ui.MainViewModel
import com.honami.tv.ui.TvTab
import com.honami.tv.ui.components.TvNavItem
import com.honami.tv.ui.screens.CategoryGridScreen
import com.honami.tv.ui.screens.DetailScreen
import com.honami.tv.ui.screens.HomeScreen
import com.honami.tv.ui.screens.PlayerScreen
import com.honami.tv.ui.screens.SearchScreen
import com.honami.tv.ui.screens.SettingsScreen
import com.honami.tv.ui.screens.UpdatesScreen
import com.honami.tv.ui.theme.CinemaColors
import com.honami.tv.ui.theme.HomeCinemaTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as HonamiTvApp
        MainViewModel.Factory(app.repository, app.lanServer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as HonamiTvApp

        setContent {
            HomeCinemaTheme {
                val uiState by viewModel.uiState.collectAsState()
                val sources by viewModel.sources.collectAsState()
                val history by viewModel.history.collectAsState()
                val subscriptions by viewModel.subscriptions.collectAsState()

                // Keep screen awake during video playback (prevents Android 9.0 screensaver)
                LaunchedEffect(uiState.activePlayback) {
                    if (uiState.activePlayback != null) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                // Auto-dismiss transient toast banner
                LaunchedEffect(uiState.toastMessage) {
                    if (uiState.toastMessage != null) {
                        delay(3_200L)
                        viewModel.consumeToast()
                    }
                }

                var lastBackPressMs by remember { mutableLongStateOf(0L) }

                // Top-level Back navigation when not inside PlayerScreen
                BackHandler(enabled = uiState.activePlayback == null) {
                    when {
                        uiState.activeDetail != null -> viewModel.closeDetail()
                        uiState.selectedTab != TvTab.HOME -> viewModel.selectTab(TvTab.HOME)
                        else -> {
                            val now = System.currentTimeMillis()
                            if (now - lastBackPressMs < 2_000L) {
                                finish()
                            } else {
                                lastBackPressMs = now
                                viewModel.showToast("再按一次返回键退出家庭影院")
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CinemaColors.Background)
                ) {
                    when {
                        uiState.activePlayback != null -> {
                            val session = uiState.activePlayback!!
                            PlayerScreen(
                                session = session,
                                playbackClient = app.playbackClient,
                                onSaveProgress = { lineName, epName, epIdx, pos, dur, skipIntro ->
                                    viewModel.savePlaybackProgress(
                                        detail = session.detail,
                                        lineName = lineName,
                                        episodeName = epName,
                                        episodeIndex = epIdx,
                                        positionMs = pos,
                                        durationMs = dur,
                                        skipIntroSec = skipIntro
                                    )
                                },
                                onExit = { viewModel.closePlayback() }
                            )
                        }

                        uiState.activeDetail != null -> {
                            DetailScreen(
                                detail = uiState.activeDetail!!,
                                isLoading = uiState.isLoadingDetail,
                                isSubscribed = uiState.activeDetailSubscribed,
                                history = uiState.activeDetailHistory,
                                onBack = { viewModel.closeDetail() },
                                onToggleSubscribe = { viewModel.toggleCurrentSubscription() },
                                onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                onPlayEpisode = { lineIdx, epIdx, isExtra, resume ->
                                    viewModel.startPlayback(
                                        detail = uiState.activeDetail!!,
                                        lineIndex = lineIdx,
                                        episodeIndex = epIdx,
                                        isExtraList = isExtra,
                                        resumeFromHistory = resume
                                    )
                                }
                            )
                        }

                        else -> {
                            MainTvShell(
                                selectedTab = uiState.selectedTab,
                                newUpdateBadgeCount = subscriptions.count { it.hasNewUpdate },
                                onSelectTab = { viewModel.selectTab(it) }
                            ) {
                                when (uiState.selectedTab) {
                                    TvTab.HOME -> HomeScreen(
                                        uiState = uiState,
                                        subscriptions = subscriptions,
                                        history = history,
                                        onRefresh = { viewModel.refreshFeeds(force = true) },
                                        onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                        onItemClick = { viewModel.openMediaDetail(it) },
                                        onSubscriptionClick = { viewModel.openFromSubscription(it) },
                                        onHistoryClick = { viewModel.openFromHistory(it) }
                                    )

                                    TvTab.UPDATES -> UpdatesScreen(
                                        uiState = uiState,
                                        onSelectCategory = { viewModel.setUpdatesCategoryFilter(it) },
                                        onRefresh = { viewModel.refreshFeeds(force = true) },
                                        onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                        onItemClick = { viewModel.openMediaDetail(it) }
                                    )

                                    TvTab.DRAMA -> CategoryGridScreen(
                                        category = MediaCategory.DRAMA,
                                        latestFromSources = uiState.latestUpdates,
                                        discoveryItems = uiState.hotDramas,
                                        onRefresh = { viewModel.refreshFeeds(force = true) },
                                        onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                        onItemClick = { viewModel.openMediaDetail(it) }
                                    )

                                    TvTab.MOVIE -> CategoryGridScreen(
                                        category = MediaCategory.MOVIE,
                                        latestFromSources = uiState.latestUpdates,
                                        discoveryItems = uiState.hotMovies,
                                        onRefresh = { viewModel.refreshFeeds(force = true) },
                                        onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                        onItemClick = { viewModel.openMediaDetail(it) }
                                    )

                                    TvTab.VARIETY -> CategoryGridScreen(
                                        category = MediaCategory.VARIETY,
                                        latestFromSources = uiState.latestUpdates,
                                        discoveryItems = uiState.hotVariety,
                                        onRefresh = { viewModel.refreshFeeds(force = true) },
                                        onOpenSettings = { viewModel.selectTab(TvTab.SETTINGS) },
                                        onItemClick = { viewModel.openMediaDetail(it) }
                                    )

                                    TvTab.SEARCH -> SearchScreen(
                                        uiState = uiState,
                                        onQueryChange = { viewModel.updateSearchQuery(it) },
                                        onSearch = { viewModel.performSearch() },
                                        onItemClick = { viewModel.openMediaDetail(it) }
                                    )

                                    TvTab.SETTINGS -> SettingsScreen(
                                        lanUrl = uiState.lanUrl,
                                        sources = sources,
                                        onToggleSource = { viewModel.toggleSourceEnabled(it) },
                                        onDeleteSource = { viewModel.deleteSource(it) },
                                        onRestoreDemo = { viewModel.addDemoSourceIfMissing() },
                                        onClearHistory = { viewModel.clearHistory() },
                                        onRefreshFeeds = { viewModel.refreshFeeds(force = true) }
                                    )
                                }
                            }
                        }
                    }

                    // Global non-blocking TV toast banner
                    uiState.toastMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 28.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xEB151E2E))
                                .border(1.5.dp, CinemaColors.Accent, RoundedCornerShape(999.dp))
                                .padding(horizontal = 24.dp, vertical = 11.dp)
                        ) {
                            Text(text = msg, color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTvShell(
    selectedTab: TvTab,
    newUpdateBadgeCount: Int,
    onSelectTab: (TvTab) -> Unit,
    content: @Composable () -> Unit
) {
    val homeNavFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { homeNavFocus.requestFocus() }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Left persistent TV navigation rail with safe overscan padding
        Column(
            modifier = Modifier
                .width(214.dp)
                .fillMaxHeight()
                .background(CinemaColors.Sidebar)
                .padding(horizontal = 16.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "家庭影院",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CinemaColors.Accent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            TvNavItem(
                label = TvTab.HOME.label,
                icon = Icons.Default.Home,
                selected = selectedTab == TvTab.HOME,
                badgeCount = newUpdateBadgeCount,
                modifier = Modifier.focusRequester(homeNavFocus),
                onClick = { onSelectTab(TvTab.HOME) }
            )
            TvNavItem(
                label = TvTab.UPDATES.label,
                icon = Icons.Default.NewReleases,
                selected = selectedTab == TvTab.UPDATES,
                onClick = { onSelectTab(TvTab.UPDATES) }
            )
            TvNavItem(
                label = TvTab.DRAMA.label,
                icon = Icons.Default.LiveTv,
                selected = selectedTab == TvTab.DRAMA,
                onClick = { onSelectTab(TvTab.DRAMA) }
            )
            TvNavItem(
                label = TvTab.MOVIE.label,
                icon = Icons.Default.Movie,
                selected = selectedTab == TvTab.MOVIE,
                onClick = { onSelectTab(TvTab.MOVIE) }
            )
            TvNavItem(
                label = TvTab.VARIETY.label,
                icon = Icons.Default.TheaterComedy,
                selected = selectedTab == TvTab.VARIETY,
                onClick = { onSelectTab(TvTab.VARIETY) }
            )
            TvNavItem(
                label = TvTab.SEARCH.label,
                icon = Icons.Default.Search,
                selected = selectedTab == TvTab.SEARCH,
                onClick = { onSelectTab(TvTab.SEARCH) }
            )

            Spacer(modifier = Modifier.weight(1f))

            TvNavItem(
                label = TvTab.SETTINGS.label,
                icon = Icons.Default.Settings,
                selected = selectedTab == TvTab.SETTINGS,
                onClick = { onSelectTab(TvTab.SETTINGS) }
            )
        }

        // Right main content canvas with overscan safe margins
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 28.dp, vertical = 24.dp)
        ) {
            content()
        }
    }
}
