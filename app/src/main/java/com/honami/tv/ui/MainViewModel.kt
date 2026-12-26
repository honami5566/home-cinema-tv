package com.honami.tv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.honami.tv.data.local.SubscriptionEntity
import com.honami.tv.data.local.VideoSourceEntity
import com.honami.tv.data.local.WatchHistoryEntity
import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.model.MediaDetail
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.SourceType
import com.honami.tv.data.repository.MediaRepository
import com.honami.tv.server.CompanionCommand
import com.honami.tv.server.LanCompanionServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TvTab(val label: String) {
    HOME("首页"),
    UPDATES("最新更新"),
    DRAMA("电视剧"),
    MOVIE("电影"),
    VARIETY("综艺"),
    SEARCH("搜索"),
    SETTINGS("配源与设置")
}

data class PlaybackSession(
    val detail: MediaDetail,
    val lineIndex: Int,
    val episodeIndex: Int,
    val isExtraList: Boolean = false,
    val startPositionMs: Long = 0L,
    val skipIntroSec: Int = 0
)

data class MainUiState(
    val selectedTab: TvTab = TvTab.HOME,
    val isLoadingHome: Boolean = false,
    val latestUpdates: List<MediaItem> = emptyList(),
    val hotDramas: List<MediaItem> = emptyList(),
    val hotMovies: List<MediaItem> = emptyList(),
    val hotVariety: List<MediaItem> = emptyList(),
    val updatesCategoryFilter: MediaCategory = MediaCategory.ALL,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<MediaItem> = emptyList(),
    val activeDetail: MediaDetail? = null,
    val isLoadingDetail: Boolean = false,
    val activeDetailSubscribed: Boolean = false,
    val activeDetailHistory: WatchHistoryEntity? = null,
    val activePlayback: PlaybackSession? = null,
    val lanUrl: String = "",
    val toastMessage: String? = null
)

class MainViewModel(
    private val repository: MediaRepository,
    private val lanServer: LanCompanionServer
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState(lanUrl = lanServer.serverUrl))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val sources: StateFlow<List<VideoSourceEntity>> = repository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<WatchHistoryEntity>> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = repository.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureDefaultDemoSource()
            refreshFeeds(force = false)
            // Silently check subscribed shows for new episodes on app launch
            val newUpdates = repository.checkSubscriptionUpdates()
            if (newUpdates > 0) {
                showToast("发现 $newUpdates 部追更剧集/综艺有新集更新！")
            }
        }

        // Listen for commands pushed from the phone LAN companion web UI
        viewModelScope.launch {
            lanServer.commands.collect { cmd ->
                when (cmd) {
                    is CompanionCommand.OpenMediaDetail -> {
                        showToast("收到手机推送：《${cmd.item.title}》")
                        openMediaDetail(cmd.item)
                    }
                    is CompanionCommand.SearchKeyword -> {
                        selectTab(TvTab.SEARCH)
                        performSearch(cmd.keyword)
                        showToast("收到手机搜索：「${cmd.keyword}」")
                    }
                    CompanionCommand.SourcesUpdated -> {
                        showToast("数据源已更新，正在刷新影视库...")
                        refreshFeeds(force = true)
                    }
                }
            }
        }
    }

    fun selectTab(tab: TvTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                activeDetail = null,
                lanUrl = lanServer.serverUrl
            )
        }
    }

    fun setUpdatesCategoryFilter(category: MediaCategory) {
        _uiState.update { it.copy(updatesCategoryFilter = category) }
    }

    fun refreshFeeds(force: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHome = true, lanUrl = lanServer.serverUrl) }
            val latest = repository.loadLatestUpdates(forceRefresh = force)
            val dramas = repository.loadDiscoveryFeed(MediaCategory.DRAMA, forceRefresh = force)
            val movies = repository.loadDiscoveryFeed(MediaCategory.MOVIE, forceRefresh = force)
            val variety = repository.loadDiscoveryFeed(MediaCategory.VARIETY, forceRefresh = force)
            _uiState.update {
                it.copy(
                    isLoadingHome = false,
                    latestUpdates = latest,
                    hotDramas = dramas,
                    hotMovies = movies,
                    hotVariety = variety
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun performSearch(query: String = _uiState.value.searchQuery) {
        val clean = query.trim()
        _uiState.update { it.copy(searchQuery = clean) }
        if (clean.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val results = repository.searchAllSources(clean)
            _uiState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }

    fun openMediaDetail(item: MediaItem) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingDetail = true,
                    activeDetail = MediaDetail(item, emptyList(), 0, item.remarks)
                )
            }
            val detail = repository.loadMediaDetail(item)
            val subscribed = repository.isSubscribed(detail.item.key)
            val savedHistory = repository.getWatchProgress(detail.item.key)
            _uiState.update {
                it.copy(
                    isLoadingDetail = false,
                    activeDetail = detail,
                    activeDetailSubscribed = subscribed,
                    activeDetailHistory = savedHistory
                )
            }
        }
    }

    fun openFromHistory(entry: WatchHistoryEntity) {
        openMediaDetail(
            MediaItem(
                key = entry.mediaKey,
                sourceId = entry.sourceId,
                sourceName = entry.sourceName,
                vodId = entry.vodId,
                title = entry.title,
                posterUrl = entry.posterUrl,
                remarks = "上次看到 ${entry.episodeName}",
                category = MediaCategory.fromId(entry.category)
            )
        )
    }

    fun openFromSubscription(entry: SubscriptionEntity) {
        openMediaDetail(
            MediaItem(
                key = entry.mediaKey,
                sourceId = entry.sourceId,
                sourceName = entry.sourceName,
                vodId = entry.vodId,
                title = entry.title,
                posterUrl = entry.posterUrl,
                remarks = entry.latestRemarks,
                category = MediaCategory.fromId(entry.category)
            )
        )
    }

    fun closeDetail() {
        _uiState.update { it.copy(activeDetail = null, isLoadingDetail = false) }
    }

    fun toggleCurrentSubscription() {
        val detail = _uiState.value.activeDetail ?: return
        viewModelScope.launch {
            val subscribed = repository.toggleSubscription(detail)
            _uiState.update { it.copy(activeDetailSubscribed = subscribed) }
            showToast(if (subscribed) "已加入追更，有新集时首页会自动提醒" else "已取消追更")
        }
    }

    fun startPlayback(
        detail: MediaDetail,
        lineIndex: Int,
        episodeIndex: Int,
        isExtraList: Boolean = false,
        resumeFromHistory: Boolean = false
    ) {
        if (detail.lines.isEmpty()) {
            showToast("暂无可用播放线路，请先通过手机扫码添加外部数据源")
            return
        }
        val safeLine = lineIndex.coerceIn(0, detail.lines.lastIndex)
        val line = detail.lines[safeLine]
        val list = if (isExtraList) line.extraEpisodes else line.mainEpisodes
        if (list.isEmpty()) {
            showToast("当前线路下暂无可播剧集")
            return
        }
        val safeEp = episodeIndex.coerceIn(0, list.lastIndex)
        val hist = _uiState.value.activeDetailHistory
        val startPos = if (resumeFromHistory && hist != null && hist.episodeIndex == safeEp && !isExtraList) {
            hist.positionMs
        } else {
            0L
        }
        val skipIntro = hist?.skipIntroSec ?: 0

        _uiState.update {
            it.copy(
                activePlayback = PlaybackSession(
                    detail = detail,
                    lineIndex = safeLine,
                    episodeIndex = safeEp,
                    isExtraList = isExtraList,
                    startPositionMs = startPos,
                    skipIntroSec = skipIntro
                )
            )
        }
    }

    fun savePlaybackProgress(
        detail: MediaDetail,
        lineName: String,
        episodeName: String,
        episodeIndex: Int,
        positionMs: Long,
        durationMs: Long,
        skipIntroSec: Int
    ) {
        viewModelScope.launch {
            repository.saveWatchProgress(
                item = detail.item,
                episodeName = episodeName,
                episodeIndex = episodeIndex,
                lineName = lineName,
                positionMs = positionMs,
                durationMs = durationMs,
                skipIntroSec = skipIntroSec
            )
        }
    }

    fun closePlayback() {
        val detailKey = _uiState.value.activeDetail?.item?.key
        _uiState.update { it.copy(activePlayback = null) }
        if (detailKey != null) {
            viewModelScope.launch {
                val updatedHistory = repository.getWatchProgress(detailKey)
                _uiState.update { it.copy(activeDetailHistory = updatedHistory) }
            }
        }
    }

    fun toggleSourceEnabled(source: VideoSourceEntity) {
        viewModelScope.launch {
            repository.toggleSource(source.id, !source.enabled)
            refreshFeeds(force = true)
        }
    }

    fun deleteSource(source: VideoSourceEntity) {
        viewModelScope.launch {
            repository.deleteSource(source.id)
            showToast("已删除数据源「${source.name}」")
            refreshFeeds(force = true)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
            showToast("已清空本机观看记录")
        }
    }

    fun addDemoSourceIfMissing() {
        viewModelScope.launch {
            repository.addOrUpdateSource(
                name = "公开测试演示源 (内置)",
                url = "builtin://demo",
                type = SourceType.DEMO,
                id = MediaItem.DEMO_SOURCE_ID
            )
            showToast("已恢复内置公开测试源")
            refreshFeeds(force = true)
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    class Factory(
        private val repository: MediaRepository,
        private val lanServer: LanCompanionServer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, lanServer) as T
        }
    }
}
