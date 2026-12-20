package com.xichen.yoru.player

import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.util.HdrKind
import com.xichen.yoru.util.HdrRules
import com.xichen.yoru.util.HdrState
import com.xichen.yoru.util.MediaTypes
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import com.xichen.yoru.data.HdrMetaCache
import com.xichen.yoru.data.Sources
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.player.MiniBounds
import com.xichen.yoru.ui.player.MiniWindowMath
import com.xichen.yoru.Yoru
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 播放器所有权上提后的唯一播放控制中枢（docs/03 §3.1、docs/05 §2）。
 *
 * 全局唯一 ExoPlayer 挂在这里，PlayerScreen / FeedScreen 只借用它渲染 Chrome，
 * 不再各自 create/release。媒体接管、进度落盘、退后台暂停、SMB 预取取消
 * 全部收口在本类，页面 DisposableEffect 里不得再出现 release/cancel。
 */

enum class PlayMode { HIDDEN, FULLSCREEN, MINI }

/** 小窗矩形，归一化坐标：x/y 相对视口左上，widthFraction 相对视口宽。 */
data class MiniRect(val x: Float, val y: Float, val widthFraction: Float) {
    companion object {
        /** 默认停在右上、顶栏以下：0.12 大致等于状态栏 + 48dp 顶栏在常见手机上的高度占比。 */
        val Default = MiniRect(0.56f, 0.12f, MiniWindowMath.DEFAULT_WIDTH_FRACTION)
    }
}

/** 画面缩放/平移快照：页面手势层写，VideoOverlayHost 读。 */
data class VideoTransform(val scale: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f)

/** 全屏播放器占位矩形（像素，相对 Compose 根布局）。 */
data class StageRect(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * 一次播放会话的归属信息。[owner] 是页面实例令牌：
 * 导航退场时只有当前会话归属的页面才有权停播，
 * 避免 AnimatedContent 转场期间新旧页面互相误杀。
 */
data class PlaybackSession(
    val entry: MediaEntry,
    val source: SourceRef,
    val owner: Any,
    val title: String = entry.name
)

/** 播放模式状态机的纯迁移层（docs/03 §3.3），JVM 可测。 */
enum class PlayTransition { PLAY, ENTER_MINI, RESTORE, CLOSE, TAKEOVER }

object PlaybackModes {
    fun next(mode: PlayMode, transition: PlayTransition): PlayMode = when (transition) {
        PlayTransition.PLAY -> PlayMode.FULLSCREEN
        PlayTransition.ENTER_MINI -> if (mode == PlayMode.FULLSCREEN) PlayMode.MINI else mode
        PlayTransition.RESTORE -> if (mode == PlayMode.MINI) PlayMode.FULLSCREEN else mode
        PlayTransition.CLOSE -> if (mode == PlayMode.MINI) PlayMode.HIDDEN else mode
        // 另一视频接管：旧小窗先存进度关闭，新视频进全屏态。
        PlayTransition.TAKEOVER -> PlayMode.FULLSCREEN
    }
}

/** 默认小窗位置要避开的顶栏高度（首页/资料库/浏览器的顶栏都是 48dp）。 */
private const val HEADER_DP = 48f

/** 沉浸式下安全区为 0 时，按 24dp 状态栏兜底，避免默认位贴到屏幕顶端。 */
private const val STATUS_FALLBACK_DP = 24f

/** 顶栏之下再留一点余量，让小窗上边缘不贴着顶栏发丝线。 */
private const val TOP_SLACK_DP = 24f

/** 小窗坐标的存储版本：2 起默认位在顶栏以下，旧坐标升级时丢弃一次。 */
private const val RECT_SCHEMA = 2

@UnstableApi
class PlaybackController(private val appContext: Context) {

    private val hdrPolicy = HdrRuntimePolicy()

    /** 全局唯一实例；进程生命周期持有，媒体释放走 [stopPlayback]/[closeMini]。 */
    val player: ExoPlayer = PlayerEngine.create(appContext, hdrPolicy)

    private val prefs = appContext.getSharedPreferences("yoru_mini_window", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(PlayMode.HIDDEN)
    val mode: StateFlow<PlayMode> = _mode

    private val _miniRect = MutableStateFlow(loadSavedRect() ?: MiniRect.Default)
    val miniRect: StateFlow<MiniRect> = _miniRect

    /** true = 用户没拖过，位置仍是默认位；安全区/视口变化时跟着重算。 */
    private var miniRectIsDefault = !prefsContainsRect()

    private val _session = MutableStateFlow<PlaybackSession?>(null)
    val session: StateFlow<PlaybackSession?> = _session
    val currentUri: String? get() = _session.value?.entry?.uri

    private val _videoAspect = MutableStateFlow(16f / 9f)
    val videoAspect: StateFlow<Float> = _videoAspect

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _hasTextTracks = MutableStateFlow(false)
    private val _hdr = MutableStateFlow(HdrKind.NONE)
    val hdr: StateFlow<HdrKind> = _hdr

    /** 真实呈现状态：文件是 HDR 不等于屏幕/解码器/元数据都能出 HDR。 */
    private val _hdrState = MutableStateFlow(HdrState.PENDING)
    val hdrState: StateFlow<HdrState> = _hdrState

    /**
     * 是否该把画面切到 SurfaceView。
     * 只看「片源是 HDR + 屏幕支持 + 解码器支持」，不看动态元数据：
     * HDR10+ / 杜比视界即使元数据没解析，基础 HDR 层仍值得用完整表面输出。
     */
    private val _preferSurfaceView = MutableStateFlow(false)
    val preferSurfaceView: StateFlow<Boolean> = _preferSurfaceView

    private val _hdrColorMode = MutableStateFlow(HdrColorMode.AUTO)
    val hdrColorMode: StateFlow<HdrColorMode> = _hdrColorMode

    /** 仅全屏 / Feed 激活 SurfaceView 真 HDR 通道时才点亮窗口级 COLOR_MODE_HDR。 */
    private val _hdrWindowActive = MutableStateFlow(false)
    val hdrWindowActive: StateFlow<Boolean> = _hdrWindowActive

    @Volatile private var currentVideoFormat: androidx.media3.common.Format? = null

    /** 屏幕能力进程内不变，只查一次。 */
    private val screenHdr: Boolean by lazy { HdrOutput.screenSupportsHdr(appContext) }
    private val screenDv: Boolean by lazy { HdrOutput.screenSupportsDolbyVision(appContext) }

    val hasTextTracks: StateFlow<Boolean> = _hasTextTracks

    private val _resizeMode = MutableStateFlow(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    val resizeMode: StateFlow<Int> = _resizeMode

    private val _transform = MutableStateFlow(VideoTransform())
    val transform: StateFlow<VideoTransform> = _transform

    /** 小窗内局部放大/平移（双击放大、放大后拖动平移），独立于全屏 transform。 */
    private val _miniTransform = MutableStateFlow(VideoTransform())
    val miniTransform: StateFlow<VideoTransform> = _miniTransform

    /** 进入小窗时快照的来源播放列表，供小窗「上一个/下一个」复用视频流能力。 */
    private var miniPlaylist: List<MediaEntry> = emptyList()
    private var miniIndex: Int = 0
    @Volatile private var miniSubtitlesByBase: Map<String, List<MediaEntry>> = emptyMap()
    private val miniOwner = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val miniHasPlaylist: Boolean get() = miniPlaylist.size > 1

    private val _stageRect = MutableStateFlow<StageRect?>(null)
    val stageRect: StateFlow<StageRect?> = _stageRect

    private val _feedOffset = MutableStateFlow(0f)
    val feedOffset: StateFlow<Float> = _feedOffset

    // 视口与系统栏安全区（像素）。由 VideoOverlayHost 上报，小窗数学换算成归一化。
    private var viewportWidth = 0f
    private var viewportHeight = 0f
    private var density = 1f
    private var safeTopPx = 0f
    private var safeBottomPx = 0f

    private var pausedByBackground = false
    private var audioRetriedUri: String? = null

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = onForeground()
        override fun onStop(owner: LifecycleOwner) = onBackground()
    }

    private val internalListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
        }

        override fun onPlaybackStateChanged(state: Int) {
            _buffering.value = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
            if (state == Player.STATE_ENDED && _mode.value == PlayMode.MINI &&
                player.repeatMode == Player.REPEAT_MODE_OFF
            ) {
                if (miniPlaylist.size > 1) {
                    miniStep(1)
                } else {
                    player.pause()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _error.value = null
            _hasTextTracks.value = false
            currentVideoFormat = null
            hdrPolicy.resetRuntime()
            _hdr.value = HdrKind.NONE
            _hdrState.value = HdrState.PENDING
            _preferSurfaceView.value = false
            _hdrWindowActive.value = false
            audioRetriedUri = null
        }

        override fun onTracksChanged(tracks: Tracks) {
            _hasTextTracks.value = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
            val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            val selectedFormats = videoGroups.flatMap { g ->
                (0 until g.length).filter { g.isTrackSelected(it) }.map { g.getTrackFormat(it) }
            }
            val candidates = selectedFormats.ifEmpty {
                videoGroups.flatMap { g -> (0 until g.length).map { g.getTrackFormat(it) } }
            }
            currentVideoFormat = candidates.firstOrNull { HdrOutput.classifyFormat(it).isHdr }
                ?: candidates.firstOrNull()
            recomputeHdrState()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            // 用未拉伸的像素宽高比；变形视频的最终显示由 PlayerView 内部处理，
            // 这里的比例只服务于小窗定尺寸与全屏占位，width/height 已足够。
            val ratio = videoSize.width.toFloat() / videoSize.height
            _videoAspect.value = if (ratio > 0f) ratio else 16f / 9f
        }

        override fun onPlayerError(e: PlaybackException) {
            val uri = currentUri.orEmpty()
            if (isDecoderFailure(e) && audioRetriedUri != uri) {
                audioRetriedUri = uri
                YoruMessenger.show("这台设备不支持这条音轨，已静音继续播放")
                retryWithoutAudio(player)
            } else {
                _error.value = describePlaybackError(e, _session.value?.title.orEmpty())
            }
        }
    }

    init {
        hdrPolicy.screenSupportsHdr = screenHdr
        hdrPolicy.screenSupportsDv = screenDv
        hdrPolicy.onRuntimeUpdated = { recomputeHdrState() }
        player.addListener(internalListener)
        // App 级观察者与进程同寿命，无需注销；页面级监听都在各自 onDispose 移除。
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
    }

    private fun recomputeHdrState() {
        val format = currentVideoFormat
        val mode = _hdrColorMode.value
        if (format == null) {
            _hdr.value = HdrKind.NONE
            _hdrState.value = HdrState.PENDING
            _preferSurfaceView.value = false
            _hdrWindowActive.value = false
            return
        }
        val rawKind = HdrOutput.classifyFormat(format)
        _session.value?.entry?.let { currentEntry ->
            HdrMetaCache.recordPlayback(currentEntry.uri, currentEntry.sizeBytes, rawKind)
        }
        val effectiveBeforeProbe = HdrOutput.buildEffectiveColorInfo(
            rawKind = rawKind,
            rawColorInfo = format.colorInfo,
            mode = mode,
            dvFallbackToHevc = rawKind == HdrKind.DOLBY_VISION &&
                (mode == HdrColorMode.FORCE_HDR10 || !screenDv)
        )
        val probe = HdrOutput.probeDecoderCapability(
            context = appContext,
            format = format,
            rawKind = rawKind,
            effectiveColorInfo = effectiveBeforeProbe,
            mode = mode,
            screenSupportsDv = screenDv
        )
        val dvFallback = hdrPolicy.dvFallbackToHevc || probe.dvFallbackToHevc
        val metadataComplete = HdrOutput.metadataComplete(rawKind, format.colorInfo)
        val metadataPatched = hdrPolicy.metadataPatched ||
            HdrOutput.needsMetadataPatch(rawKind, format.colorInfo, mode)
        val toneMapped = hdrPolicy.hardwareToneMapped ||
            (HdrOutput.supportsHardwareSdrToneMapping() &&
                (mode == HdrColorMode.TONE_MAP_SDR || !screenHdr))
        val res = HdrRules.resolvePlaybackState(
            rawKind = rawKind,
            mode = mode,
            metadataComplete = metadataComplete,
            metadataPatched = metadataPatched,
            screenSupportsHdr = screenHdr,
            decoderSupportsHdr = probe.supported,
            dvFallbackToHevc = dvFallback,
            toneMappedToSdr = toneMapped
        )
        _hdr.value = res.effectiveKind
        _hdrState.value = res.state
        _preferSurfaceView.value = res.preferSurfaceView
        _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && res.preferSurfaceView)
    }

    /** 打开新视频前预设 HDR 色彩模式，不触发多余重载。 */
    fun prepareHdrMode(mode: HdrColorMode) {
        _hdrColorMode.value = mode
        hdrPolicy.colorMode = mode
        hdrPolicy.resetRuntime()
    }

    /** 播放中切换 HDR 色彩模式；默认保进度快速重载以重新配置解码器色彩输出。 */
    fun setHdrColorMode(mode: HdrColorMode, reload: Boolean = true) {
        _hdrColorMode.value = mode
        hdrPolicy.colorMode = mode
        hdrPolicy.resetRuntime()
        val item = player.currentMediaItem
        if (reload && item != null) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = player.playWhenReady
            player.stop()
            player.setMediaItem(item, pos)
            player.prepare()
            player.playWhenReady = wasPlaying
        }
        recomputeHdrState()
    }

    /* ------------------------------ 播放入口 ------------------------------ */

    /**
     * 进入完整播放器。同 uri 且小窗存活时直接恢复、不新建媒体（docs/05 §2.2）；
     * 异 uri 先存旧进度再接管。返回 true 表示复用了既有媒体。
     */
    fun openFullscreen(
        session: PlaybackSession,
        item: MediaItem,
        resumeMs: Long,
        forceReload: Boolean = false
    ): Boolean {
        hdrPolicy.requestSdrToneMapForMini = false
        val sameUri = currentUri == session.entry.uri && _mode.value != PlayMode.HIDDEN
        if (sameUri && !forceReload) {
            if (_mode.value == PlayMode.MINI) {
                _mode.value = PlaybackModes.next(_mode.value, PlayTransition.RESTORE)
            }
            // 会话归属移交给当前页面（Feed→播放器 / 小窗恢复）。
            _session.value = session
            player.repeatMode = Player.REPEAT_MODE_OFF
            if (resumeMs > 0L) player.seekTo(resumeMs)
            player.play()
            _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && _preferSurfaceView.value)
            return true
        }
        takeover(session, item, resumeMs)
        player.repeatMode = Player.REPEAT_MODE_OFF
        _mode.value = PlaybackModes.next(_mode.value, PlayTransition.PLAY)
        _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && _preferSurfaceView.value)
        return false
    }

    /**
     * Feed 翻页/进页：存旧位置 → setMediaItem → seekTo。
     * 滑到小窗正在播的同一条时把小窗收编进 Feed，不重载媒体。
     */
    fun playFeedItem(session: PlaybackSession, item: MediaItem, resumeMs: Long) {
        hdrPolicy.requestSdrToneMapForMini = false
        player.repeatMode = Player.REPEAT_MODE_ONE
        if (currentUri == session.entry.uri && _mode.value != PlayMode.HIDDEN) {
            _session.value = session
            if (_mode.value == PlayMode.MINI) {
                _mode.value = PlaybackModes.next(_mode.value, PlayTransition.RESTORE)
            }
            player.play()
            _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && _preferSurfaceView.value)
            return
        }
        takeover(session, item, resumeMs)
        _mode.value = PlaybackModes.next(_mode.value, PlayTransition.TAKEOVER)
        _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && _preferSurfaceView.value)
    }

    private fun takeover(session: PlaybackSession, item: MediaItem, resumeMs: Long) {
        saveProgress()
        // 旧媒体的预取立即作废；新媒体自己按需 request。小窗存活时页面不再调 cancel，
        // 只有这里（真正换台/停播）才取消，不会误伤在播的小窗。
        SmbMediaCache.cancel()
        audioRetriedUri = null
        restoreAudioTrack(player)
        _session.value = session
        _error.value = null
        _buffering.value = true
        _videoAspect.value = 16f / 9f
        _transform.value = VideoTransform()
        player.volume = 1f
        player.setSeekParameters(
            if (session.source.type == SourceType.SMB) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT
        )
        player.setMediaItem(item)
        player.prepare()
        if (resumeMs > 0L) player.seekTo(resumeMs)
        player.play()
    }

    /* ------------------------------ 小窗生命周期 ------------------------------ */

    /** FULLSCREEN→MINI：播放不中断，音轨/字幕/倍速随实例原样保留。 */
    fun enterMini() {
        if (_mode.value != PlayMode.FULLSCREEN) return
        if (!Yoru.settings.current.miniWindowMemory || !prefs.contains("rect_x")) {
            _miniRect.value = defaultRect()
        } else {
            _miniRect.value = clampToViewport(_miniRect.value)
        }
        _transform.value = VideoTransform()
        _miniTransform.value = VideoTransform()
        player.repeatMode = Player.REPEAT_MODE_OFF
        _mode.value = PlaybackModes.next(_mode.value, PlayTransition.ENTER_MINI)
        _hdrWindowActive.value = false
        if (!prefs.getBoolean("hint_shown", false)) {
            prefs.edit().putBoolean("hint_shown", true).apply()
            YoruMessenger.show("视频已转入小窗继续播放")
        }
    }

    /** MINI→FULLSCREEN：媒体不新建，导航回栈由 YoruViewModel.restoreMini 负责。 */
    fun restoreFullscreen() {
        if (_mode.value != PlayMode.MINI) return
        hdrPolicy.requestSdrToneMapForMini = false
        _mode.value = PlaybackModes.next(_mode.value, PlayTransition.RESTORE)
        _hdrWindowActive.value = (_mode.value == PlayMode.FULLSCREEN && _preferSurfaceView.value)
    }

    /** 关闭小窗：存进度 → 释放媒体 → HIDDEN。不弹确认、不发提示。 */
    fun closeMini() {
        if (_mode.value != PlayMode.MINI) return
        stopInternal()
        _mode.value = PlayMode.HIDDEN
    }

    /**
     * 页面退场停播（返回键退出播放器/Feed）。只允许会话归属页面调用，
     * 且小窗态不停——enterMini 后的页面退场正是靠这条保活。
     */
    fun stopPlayback(owner: Any) {
        if (_mode.value == PlayMode.MINI) return
        val current = _session.value ?: return
        if (current.owner !== owner) return
        stopInternal()
        _mode.value = PlayMode.HIDDEN
    }

    private fun stopInternal() {
        saveProgress()
        audioRetriedUri = null
        restoreAudioTrack(player)
        player.stop()
        player.clearMediaItems()
        SmbMediaCache.cancel()
        _session.value = null
        _isPlaying.value = false
        _buffering.value = false
        _error.value = null
        _hasTextTracks.value = false
        _transform.value = VideoTransform()
        currentVideoFormat = null
        hdrPolicy.resetRuntime()
        hdrPolicy.requestSdrToneMapForMini = false
        _hdr.value = HdrKind.NONE
        _hdrState.value = HdrState.PENDING
        _preferSurfaceView.value = false
        _hdrWindowActive.value = false
    }

    fun toggleMiniPause() {
        if (_mode.value != PlayMode.MINI) return
        if (player.isPlaying) {
            player.pause()
        } else {
            val dur = player.duration
            if (dur > 0L && player.currentPosition >= dur - 500L) player.seekTo(0)
            player.play()
        }
    }

    /**
     * 耳机/蓝牙键。
     *
     * 三个入口分开：PLAY 只负责播、PAUSE 只负责停、PLAY_PAUSE 才是切换。
     * 如果全部按"切换"处理，播完后按暂停键会变成从头重播。
     * 没有在播的会话时不消费按键，交还系统去控制别的播放器。
     */
    fun hasActiveSession(): Boolean = _mode.value != PlayMode.HIDDEN && _session.value != null

    fun togglePlayPause(): Boolean {
        if (!hasActiveSession()) return false
        if (player.isPlaying) {
            player.pause()
        } else {
            val dur = player.duration
            if (dur > 0L && player.currentPosition >= dur - 500L) player.seekTo(0)
            player.play()
        }
        return true
    }

    fun pausePlayback(): Boolean {
        if (_mode.value == PlayMode.HIDDEN || _session.value == null) return false
        player.pause()
        return true
    }

    fun resumePlayback(): Boolean {
        if (_mode.value == PlayMode.HIDDEN || _session.value == null) return false
        val dur = player.duration
        if (dur > 0L && player.currentPosition >= dur - 500L) player.seekTo(0)
        player.play()
        return true
    }

    fun retryPlayback() {
        _error.value = null
        player.prepare()
        player.play()
    }

    /* ------------------------- 小窗增强：列表 / 局部放大 ------------------------- */

    /** 进入小窗时由导航层带上来源播放列表与下标快照。 */
    fun setMiniPlaylist(list: List<MediaEntry>, index: Int) {
        miniPlaylist = list
        miniIndex = if (list.isEmpty()) 0 else index.coerceIn(0, list.lastIndex)
        miniSubtitlesByBase = emptyMap()
        ioScope.launch { refreshMiniSubtitles() }
    }

    private suspend fun refreshMiniSubtitles() {
        if (!Yoru.settings.current.autoSubtitle) {
            miniSubtitlesByBase = emptyMap()
            return
        }
        val source = _session.value?.source ?: return
        val entry = miniPlaylist.getOrNull(miniIndex) ?: return
        val dir = Sources.parentOf(source, entry.path)
        miniSubtitlesByBase = runCatching {
            Sources.forRef(source).list(dir, includeSubtitles = true)
                .filter { it.kind == MediaKind.SUBTITLE }
                .groupBy { MediaTypes.baseName(it.name).lowercase() }
        }.getOrDefault(emptyMap())
    }

    /** 小窗当前列表下标，恢复全屏时用来对齐到来源页。 */
    fun miniPlaylistIndex(): Int = miniIndex

    fun updateMiniTransform(scale: Float, offsetX: Float, offsetY: Float) {
        _miniTransform.value = VideoTransform(scale, offsetX, offsetY)
    }

    fun resetMiniTransform() {
        _miniTransform.value = VideoTransform()
    }

    private var miniStepSeq = 0L

    /** 小窗「上一个/下一个」：复用接管逻辑换台但保持 MINI 态，不新建播放器。 */
    fun miniStep(delta: Int) {
        val list = miniPlaylist
        if (list.size < 2) return
        val next = (miniIndex + delta + list.size) % list.size
        if (next == miniIndex) return
        val entry = list[next]
        val seq = ++miniStepSeq
        ioScope.launch {
            if (Yoru.settings.current.autoSubtitle && miniSubtitlesByBase.isEmpty()) {
                refreshMiniSubtitles()
            }
            withContext(Dispatchers.Main.immediate) {
                if (_mode.value != PlayMode.MINI) return@withContext
                if (miniStepSeq != seq) return@withContext
                val source = _session.value?.source ?: return@withContext
                miniIndex = next
                val resume = Yoru.history.resumeFor(entry.uri)?.takeIf { it.isResumable }?.positionMs ?: 0L
                val savedMode = if (Yoru.settings.current.rememberPlayback) {
                    Yoru.playbackMemory.forUri(entry.uri)?.hdrModeName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { runCatching { HdrColorMode.valueOf(it) }.getOrNull() }
                } else null
                prepareHdrMode(savedMode ?: Yoru.settings.current.defaultHdrMode)
                hdrPolicy.requestSdrToneMapForMini = true
                takeover(
                    PlaybackSession(entry, source, miniOwner),
                    MediaItems.build(entry, MediaItems.subtitlesFor(entry, miniSubtitlesByBase)),
                    resume
                )
                resetMiniTransform()
            }
        }
    }

    /* ------------------------------ 小窗几何 ------------------------------ */

    /** 拖动/拉伸/旋转移植后写入；[persist] 为 false 时跟手不写盘，松手再落盘。 */
    fun updateMiniRect(rect: MiniRect, persist: Boolean = true) {
        val clamped = clampToViewport(rect)
        _miniRect.value = clamped
        if (persist) miniRectIsDefault = false
        if (persist && Yoru.settings.current.miniWindowMemory) {
            prefs.edit()
                .putFloat("rect_x", clamped.x)
                .putFloat("rect_y", clamped.y)
                .putFloat("rect_w", clamped.widthFraction)
                .apply()
        }
    }

    /** VideoOverlayHost 上报视口与安全区；旋转时按归一化坐标移植小窗位置。 */
    fun setViewport(widthPx: Float, heightPx: Float, densityDp: Float, safeTop: Float, safeBottom: Float) {
        if (widthPx <= 0f || heightPx <= 0f) return
        val oldAspect = if (viewportHeight > 0f) viewportWidth / viewportHeight else 0f
        val changed = widthPx != viewportWidth || heightPx != viewportHeight
        val safeChanged = safeTop != safeTopPx || safeBottom != safeBottomPx
        viewportWidth = widthPx
        viewportHeight = heightPx
        density = densityDp.coerceAtLeast(0.1f)
        safeTopPx = safeTop
        safeBottomPx = safeBottom
        if (!changed) {
            if (safeChanged && miniRectIsDefault && _mode.value != PlayMode.HIDDEN) {
                _miniRect.value = defaultRect()
            } else {
                _miniRect.value = clampToViewport(_miniRect.value)
            }
            return
        }
        val newAspect = widthPx / heightPx
        val migrated = if (oldAspect > 0f && oldAspect != newAspect) {
            MiniWindowMath.migrateRect(
                _miniRect.value, bounds(), _videoAspect.value, oldAspect, newAspect
            )
        } else {
            _miniRect.value
        }
        _miniRect.value = clampToViewport(migrated)
        // 默认位从沉浸式播放器算出来时不带状态栏高度，页面恢复系统栏后要按新安全区重算。
        if (miniRectIsDefault && _mode.value != PlayMode.HIDDEN) {
            _miniRect.value = defaultRect()
        }
    }

    private fun bounds(): MiniBounds = MiniBounds(
        width = viewportWidth.takeIf { it > 0f } ?: 1080f,
        height = viewportHeight.takeIf { it > 0f } ?: 1920f,
        minY = if (viewportHeight > 0f) (safeTopPx / viewportHeight).coerceIn(0f, 1f) else 0f,
        maxY = if (viewportHeight > 0f) (1f - safeBottomPx / viewportHeight).coerceIn(0f, 1f) else 1f
    )

    /** 下限只保证关闭按钮还能点到；上限是窗口仍能完整落在可用区内，不再卡 70%。 */
    private fun minW(): Float = if (viewportWidth > 0f) 64f * density / viewportWidth else 0.15f
    private fun maxW(): Float {
        val b = bounds()
        val availableH = (b.maxY - b.minY).coerceAtLeast(0f)
        val fullWidthHeight = MiniWindowMath.heightFraction(1f, b.aspect, _videoAspect.value)
        if (fullWidthHeight <= 0f) return 1f
        return minOf(1f, availableH / fullWidthHeight)
    }
    private fun marginX(): Float = if (viewportWidth > 0f) 12f * density / viewportWidth else 0.03f
    private fun marginY(): Float = if (viewportHeight > 0f) 12f * density / viewportHeight else 0.02f

    /** 距左/右缘 48dp 内吸附到 12dp（归一化阈值）。 */
    fun snapMiniRect(rect: MiniRect): MiniRect {
        val threshold = if (viewportWidth > 0f) 48f * density / viewportWidth else 0.12f
        return MiniWindowMath.snapEdge(rect, bounds(), threshold, marginX())
    }

    fun clampMiniRect(rect: MiniRect): MiniRect = clampToViewport(rect)

    fun resizeMiniRect(
        rect: MiniRect,
        corner: com.xichen.yoru.ui.player.MiniCorner,
        dx: Float,
        dy: Float
    ): MiniRect = MiniWindowMath.resizeFromCorner(
        rect, corner, dx, dy, _videoAspect.value, bounds(), minW(), maxW()
    )

    private fun clampToViewport(rect: MiniRect): MiniRect =
        MiniWindowMath.clampRect(rect, bounds(), minW(), maxW(), _videoAspect.value)

    private fun defaultRect(): MiniRect =
        MiniWindowMath.defaultRect(
            bounds(), _videoAspect.value, marginX(), marginY() + headerOffset()
        )

    /**
     * 顶栏占位：默认位要落在「状态栏 + 48dp 顶栏」以下，否则小窗会盖住顶部的首页/资料库分段。
     * 沉浸式播放时安全区上报为 0，此时先按 24dp 状态栏兜底；等页面恢复系统栏后
     * [setViewport] 会带着真实安全区把默认位再算一遍。
     */
    private fun headerOffset(): Float {
        if (viewportHeight <= 0f) return 0.10f
        // bounds().minY 已经包含 safeTopPx/viewportHeight，这里只在沉浸式上报 0 时补状态栏兜底，避免重复累加。
        val fallbackStatus = if (safeTopPx > 0f) 0f else STATUS_FALLBACK_DP * density
        return (fallbackStatus + (HEADER_DP + TOP_SLACK_DP) * density) / viewportHeight
    }

    /**
     * 读取上次的小窗位置。
     *
     * v2 起默认位改到顶栏以下。旧坐标是按老默认位算的（会压住顶部 tab），
     * 升级时清一次坐标让它重新走默认位，之后用户的拖动照旧记住。
     */
    private fun prefsContainsRect(): Boolean = prefs.contains("rect_x")

    private fun loadSavedRect(): MiniRect? {
        if (prefs.getInt("rect_schema", 1) < RECT_SCHEMA) {
            prefs.edit()
                .remove("rect_x").remove("rect_y").remove("rect_w")
                .putInt("rect_schema", RECT_SCHEMA)
                .apply()
            return null
        }
        if (!prefs.contains("rect_x")) return null
        return MiniRect(
            prefs.getFloat("rect_x", MiniRect.Default.x),
            prefs.getFloat("rect_y", MiniRect.Default.y),
            prefs.getFloat("rect_w", MiniRect.Default.widthFraction)
        )
    }

    /* ------------------------------ 几何/画面上报 ------------------------------ */

    fun reportStageRect(rect: StageRect?) {
        _stageRect.value = rect
    }

    fun updateFeedOffset(fraction: Float) {
        _feedOffset.value = fraction
    }

    fun updateTransform(scale: Float, offsetX: Float, offsetY: Float) {
        _transform.value = VideoTransform(scale, offsetX, offsetY)
    }

    fun resetTransform() {
        _transform.value = VideoTransform()
    }

    fun setResizeMode(mode: Int) {
        _resizeMode.value = mode
    }

    /* ------------------------------ 进度与前后台 ------------------------------ */

    /** 进度落盘唯一出口：换台、关窗、退后台、页面周期记账都走这里。 */
    fun saveProgress() {
        val current = _session.value ?: return
        val dur = player.duration
        val pos = player.currentPosition
        if (dur <= 0L || pos <= 0L) return
        val e = current.entry
        Yoru.history.upsert(
            ResumeRecord(
                mediaUri = e.uri,
                fileName = e.name,
                positionMs = pos,
                durationMs = dur,
                sourceType = current.source.type,
                connectionId = current.source.connectionId,
                shareName = current.source.shareName,
                path = e.path,
                timestamp = System.currentTimeMillis(),
                mediaType = "video"
            )
        )
    }

    /** 退后台暂停（含缓冲中 playWhenReady 态，避免缓冲完后在后台自动出声）。 */
    fun onBackground() {
        val active = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        pausedByBackground = active
        if (active) player.pause()
        saveProgress()
    }

    /** 回前台仅当小窗态且先前在播时恢复（docs/05 §2.2）。 */
    fun onForeground() {
        val resume = pausedByBackground
        pausedByBackground = false
        if (resume && _mode.value == PlayMode.MINI) player.play()
    }
}