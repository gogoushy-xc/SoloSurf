package com.xichen.yoru

import android.app.Application
import android.content.Context
import com.xichen.yoru.data.BrowsePrefs
import com.xichen.yoru.data.ConnectionStore
import com.xichen.yoru.data.FavoriteStore
import com.xichen.yoru.data.HistoryStore
import com.xichen.yoru.data.IntroOutroStore
import com.xichen.yoru.data.MangaStore
import com.xichen.yoru.data.PlaybackMemoryStore
import com.xichen.yoru.data.SettingsStore
import com.xichen.yoru.data.ComicCache
import com.xichen.yoru.data.ImageCache
import com.xichen.yoru.player.PlaybackController
import com.xichen.yoru.player.SmbMediaCache

class YoruApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Yoru.init(this)
        Thread {
            runCatching {
                Thread.sleep(800)
                SmbMediaCache.warmUp()
            }
        }.apply { isDaemon = true }.start()
    }
}

object Yoru {
    private lateinit var appContext: Context

    val context: Context get() = appContext
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val browse: BrowsePrefs by lazy { BrowsePrefs(appContext) }
    val connections: ConnectionStore by lazy { ConnectionStore(appContext) }
    val history: HistoryStore by lazy { HistoryStore(appContext) }
    val favorites: FavoriteStore by lazy { FavoriteStore(appContext) }
    val manga: MangaStore by lazy { MangaStore(appContext) }
    val introOutro: IntroOutroStore by lazy { IntroOutroStore(appContext) }
    val playbackMemory: PlaybackMemoryStore by lazy { PlaybackMemoryStore(appContext) }
    val imageCache: ImageCache by lazy { ImageCache(appContext) }
    val comicCache: ComicCache by lazy { ComicCache(appContext.cacheDir) }
    /** 唯一播放实例的持有者；首次访问发生在主线程（Compose/VM），ExoPlayer 主线程约束成立。 */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    val playback: PlaybackController by lazy { PlaybackController(appContext) }

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
