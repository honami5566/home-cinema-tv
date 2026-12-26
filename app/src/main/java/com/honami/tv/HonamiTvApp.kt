package com.honami.tv

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.honami.tv.data.local.AppDatabase
import com.honami.tv.data.remote.HttpClientFactory
import com.honami.tv.data.remote.SourceFetcher
import com.honami.tv.data.repository.MediaRepository
import com.honami.tv.server.LanCompanionServer
import okhttp3.OkHttpClient

class HonamiTvApp : Application(), ImageLoaderFactory {

    lateinit var apiClient: OkHttpClient
        private set
    lateinit var playbackClient: OkHttpClient
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var repository: MediaRepository
        private set
    lateinit var lanServer: LanCompanionServer
        private set

    override fun onCreate() {
        super.onCreate()
        apiClient = HttpClientFactory.createApiClient()
        playbackClient = HttpClientFactory.createPlaybackClient()
        database = AppDatabase.getInstance(this)
        val fetcher = SourceFetcher(apiClient)
        repository = MediaRepository(database.honamiDao(), fetcher)
        lanServer = createLanServer()
    }

    private fun createLanServer(): LanCompanionServer {
        for (port in LanCompanionServer.DEFAULT_PORT..(LanCompanionServer.DEFAULT_PORT + 5)) {
            val server = LanCompanionServer(this, repository, port)
            if (server.startSafely()) {
                return server
            }
        }
        return LanCompanionServer(this, repository, 0).also { it.startSafely() }
    }

    /**
     * Tuned for Android 9.0 low-RAM TV boxes (1.5GB-2GB RAM):
     * - Caps memory cache at 15% of app heap
     * - Enables RGB_565 to cut poster memory usage in half
     * - Uses an 80MB disk cache for instant poster rendering
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(apiClient)
            .allowRgb565(true)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("poster_cache"))
                    .maxSizeBytes(80L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }
}
