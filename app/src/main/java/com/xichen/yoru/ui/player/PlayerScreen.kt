package com.xichen.yoru.ui.player

import androidx.compose.ui.text.font.FontFamily
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Format as MediaFormat
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.util.GestureArbiter
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.AspectMode
import com.xichen.yoru.data.CompletionAction
import com.xichen.yoru.data.IntroOutroMark
import com.xichen.yoru.data.PlaybackPreference
import com.xichen.yoru.data.SkipKind
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.player.MediaItems
import com.xichen.yoru.player.PlayMode
import com.xichen.yoru.player.PlaybackSession
import com.xichen.yoru.player.StageRect
import com.xichen.yoru.player.SmbMediaCache
import com.xichen.yoru.player.applyTextTrackEnabled
import com.xichen.yoru.ui.components.CircleIconButton
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.SheetOption
import com.xichen.yoru.ui.components.SheetTitle
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruSheet
import com.xichen.yoru.ui.components.YoruSlider
import com.xichen.yoru.ui.components.YoruSwitch
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.nav.OrientationController
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.nav.findActivity
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.util.MediaTypes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class PanelPage {
    ROOT, VIDEO, HDR_COLOR, AUDIO, SUBTITLE, SPEED, ASPECT, PLAYLIST, COMPLETION, INTRO
}

private data class BannerMessage(val text: String, val fromStartAt: Long? = null, val long: Boolean = false)

internal data class TrackChoice(
    val group: Tracks.Group,
    val index: Int,
    val label: String,
    val supporting: String,
    val selected: Boolean,
    val supported: Boolean
)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(vm: YoruViewModel, screen: Screen.Player) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val source: SourceRef = screen.source
    val playlist = screen.playlist
    // 所有权上提：本页只是 Chrome，借用全局唯一实例，不再 create/release。
    val controller = Yoru.playback
    val player = controller.player
    val sessionOwner = remember { Any() }
    val mode by controller.mode.collectAsStateWithLifecycle()
    val session by controller.session.collectAsStateWithLifecycle()
    val hdr by controller.hdr.collectAsStateWithLifecycle()
    val hdrState by controller.hdrState.collectAsStateWithLifecycle()
    val hdrMode by controller.hdrColorMode.collectAsStateWithLifecycle()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var index by remember { mutableIntStateOf(screen.startIndex.coerceIn(0, playlist.lastIndex)) }
    val entry = playlist[index]
    val uriMatches = session?.entry?.uri == entry.uri
    var subtitlesByBase by remember { mutableStateOf<Map<String, List<MediaEntry>>>(emptyMap()) }
    var subtitlesLoaded by remember { mutableStateOf(!settings.autoSubtitle) }
    var externalSubtitles by remember { mutableStateOf<List<androidx.media3.common.MediaItem.SubtitleConfiguration>>(emptyList()) }
    var reloadToken by remember { mutableIntStateOf(0) }
    /** 外部字幕重载：同 uri 也要强制重建 MediaItem 的那一次。 */
    var reloadUri by remember { mutableStateOf<String?>(null) }
    var pendingSeek by remember { mutableLongStateOf(screen.startPositionMs) }

    var speed by remember { mutableFloatStateOf(1f) }
    var aspect by remember { mutableStateOf(settings.aspectMode) }
    var subtitlesOn by remember { mutableStateOf(true) }
    var prefRestoredFor by remember { mutableStateOf<String?>(null) }

    var panel by remember { mutableStateOf<PanelPage?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    // 进度与时长交给 rememberPlayerTick 统一轮询，本页不再自己写 while(true)+delay。
    val tickState = rememberPlayerTick(player)
    val position = tickState.positionMs
    val duration = tickState.durationMs
    val isPlaying by controller.isPlaying.collectAsStateWithLifecycle()
    val buffering by controller.buffering.collectAsStateWithLifecycle()
    var prepared by remember { mutableStateOf(false) }
    val error by controller.error.collectAsStateWithLifecycle()
    var tracksVersion by remember { mutableIntStateOf(0) }
    var banner by remember { mutableStateOf<BannerMessage?>(null) }

    // 缩放/平移/横向 scrub 与 Feed 共用同一份实现，这里只保留只读快照。
    val gestures = remember { VideoGestureState() }
    val zoomScale = gestures.scale
    val zoomOffset = gestures.offset
    val pageSize = gestures.pageSize
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudLeft by remember { mutableStateOf(true) }
    var zoomHud by remember { mutableStateOf<Boolean?>(null) }
    val seekTarget = gestures.seekTargetMs
    val seekDelta = gestures.seekDeltaMs
    var longPressing by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0.5f) }

    // 亮屏保持收归 VideoOverlayHost（小窗跨页存活时也需要），本页不再单独设置。

    val latestEntry = rememberUpdatedState(entry)
    val latestIndex = rememberUpdatedState(index)

    fun saveProgress() {
        // 进度落盘唯一出口在 controller；页面只触发时机。
        controller.saveProgress()
    }

    fun savePlaybackPreference() {
        if (!settings.rememberPlayback) return
        val e = latestEntry.value
        var audioLang = ""
        var audioLabel = ""
        var subLang = ""
        var subLabel = ""
        for (group in player.currentTracks.groups) {
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val f = group.getTrackFormat(i)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        audioLang = f.language.orEmpty()
                        audioLabel = f.label.orEmpty()
                    }
                    C.TRACK_TYPE_TEXT -> {
                        subLang = f.language.orEmpty()
                        subLabel = f.label.orEmpty()
                    }
                }
            }
        }
        Yoru.playbackMemory.save(
            e.uri,
            PlaybackPreference(
                speed = speed,
                audioLanguage = audioLang,
                audioLabel = audioLabel,
                subtitleLanguage = subLang,
                subtitleLabel = subLabel,
                subtitlesOff = !subtitlesOn,
                aspectName = aspect.name,
                hdrModeName = controller.hdrColorMode.value.name
            )
        )
    }

    val goTo: (Int) -> Unit = { target ->
        if (target in playlist.indices && target != index) {
            saveProgress()
            savePlaybackPreference()
            pendingSeek = 0L
            prepared = false
            externalSubtitles = emptyList()
            index = target
        }
    }

    val goNext: () -> Unit = {
        if (index < playlist.lastIndex) {
            goTo(index + 1)
        } else {
            banner = BannerMessage("已是最后一个视频")
            controlsVisible = true
        }
    }

    val currentGoNext by rememberUpdatedState(goNext)
    val currentGoTo by rememberUpdatedState(goTo)

    // 自动加载同名字幕。
    val mediaSource = remember(screen.source) {
        runCatching { com.xichen.yoru.data.Sources.forRef(screen.source) }.getOrNull()
    }

    LaunchedEffect(screen.dirPath, mediaSource, entry.uri) {
        if (mediaSource != null) {
            val all = runCatching {
                kotlinx.coroutines.withTimeoutOrNull(10_000) {
                    mediaSource.list(screen.dirPath, includeSubtitles = true)
                } ?: emptyList()
            }.getOrDefault(emptyList())
            subtitlesByBase = all.filter { it.kind == MediaKind.SUBTITLE }
                .groupBy { MediaTypes.baseName(it.name).lowercase() }
        }
        subtitlesLoaded = true
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?: "外部字幕"
            val mime = MediaTypes.subtitleMime(name) ?: "text/plain"
            externalSubtitles = externalSubtitles + androidx.media3.common.MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mime)
                .setLabel(name)
                .setLanguage("und")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            pendingSeek = player.currentPosition
            subtitlesOn = true
            reloadUri = entry.uri
            reloadToken++
            YoruMessenger.show("已加载外部字幕：$name")
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED &&
                    controller.mode.value == PlayMode.FULLSCREEN &&
                    controller.session.value?.owner === sessionOwner &&
                    controller.currentUri == latestEntry.value.uri
                ) {
                    when (Yoru.settings.current.completionAction) {
                        CompletionAction.NEXT -> currentGoNext()
                        CompletionAction.LOOP -> {
                            player.seekTo(0)
                            player.play()
                        }
                        CompletionAction.PAUSE -> controlsVisible = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksVersion++
            }
        }
        player.addListener(listener)
        onDispose {
            saveProgress()
            savePlaybackPreference()
            player.removeListener(listener)
            // 只有当前会话归属本页且非小窗态才停播：
            // enterMini 后的退场、Feed→播放器转场期间的旧页退场都不会误杀播放。
            controller.stopPlayback(sessionOwner)
            controller.resetTransform()
            controller.reportStageRect(null)
            activity?.window?.let { window ->
                val attrs = window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
            }
        }
    }

    LaunchedEffect(error) {
        if (error != null) controlsVisible = true
    }

    LaunchedEffect(index, subtitlesLoaded, reloadToken) {
        if (!subtitlesLoaded) return@LaunchedEffect
        val target = playlist[index]
        val force = reloadUri == target.uri
        if (!force) {
            val pref = if (Yoru.settings.current.rememberPlayback) {
                Yoru.playbackMemory.forUri(target.uri)
            } else null
            val lockedAspect = Yoru.settings.current.lockAspect
            if (pref != null) {
                speed = pref.speed.takeIf { it > 0f } ?: 1f
                if (!lockedAspect) {
                    pref.aspectName.takeIf { it.isNotBlank() }?.let { name ->
                        runCatching { AspectMode.valueOf(name) }.getOrNull()?.let { aspect = it }
                    }
                }
                subtitlesOn = !pref.subtitlesOff
            } else {
                speed = 1f
                aspect = settings.aspectMode
                subtitlesOn = true
            }
            if (lockedAspect) {
                aspect = settings.aspectMode
            }
        } else {
            reloadUri = null
        }
        // 同 uri 复用（小窗恢复 / Feed 进播放器）：不重载媒体，不回 seek 陈旧位置。
        val reuse = controller.currentUri == target.uri &&
            controller.mode.value != PlayMode.HIDDEN && !force
        if (!reuse && !force) {
            val rememberedMode = if (Yoru.settings.current.rememberPlayback) {
                Yoru.playbackMemory.forUri(target.uri)?.hdrModeName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { HdrColorMode.valueOf(it) }.getOrNull() }
            } else null
            controller.prepareHdrMode(rememberedMode ?: Yoru.settings.current.defaultHdrMode)
        }
        val resumeMs = if (reuse) 0L else pendingSeek
        controller.openFullscreen(
            PlaybackSession(target, source, sessionOwner),
            MediaItems.build(
                target,
                if (settings.autoSubtitle) MediaItems.subtitlesFor(target, subtitlesByBase) else emptyList(),
                externalSubtitles
            ),
            resumeMs,
            forceReload = force
        )
        reloadUri = null
        vm.clearMiniReturn()
        player.setPlaybackSpeed(speed)
        applyTextTrackEnabled(player, subtitlesOn)
        prepared = true
        if (!reuse) {
            val autoCount = MediaItems.subtitlesFor(target, subtitlesByBase).size
            val seekAt = pendingSeek
            when {
                seekAt > 5_000L && !screen.fromFeed -> {
                    banner = BannerMessage(
                        "您上次看到 ${Format.duration(seekAt)}，点击此处从头播放",
                        fromStartAt = seekAt,
                        long = true
                    )
                }
                autoCount > 0 && settings.autoSubtitle -> {
                    banner = BannerMessage("已自动加载 $autoCount 条同名字幕")
                }
            }
        }
        pendingSeek = 0L
        controlsVisible = true
        tick++
    }

    LaunchedEffect(isPlaying, index) {
        if (!isPlaying) return@LaunchedEffect
        var last = player.currentPosition
        while (true) {
            delay(10_000)
            val pos = player.currentPosition
            if (abs(pos - last) >= 1_000) {
                saveProgress()
                last = pos
            }
        }
    }

    autoHideControls(
        visible = controlsVisible,
        playing = isPlaying,
        seconds = settings.autoHideSeconds,
        wake = tick,
        hold = panel != null,
        onHide = { controlsVisible = false }
    )

    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        delay(if (b.long) 6_000 else 3_000)
        banner = null
    }

    LaunchedEffect(entry.uri, tracksVersion, uriMatches) {
        if (!settings.rememberPlayback || prefRestoredFor == entry.uri) return@LaunchedEffect
        if (!uriMatches || player.currentMediaItem?.mediaId != entry.uri) return@LaunchedEffect
        val tracks = player.currentTracks
        if (tracks.groups.isEmpty()) return@LaunchedEffect
        val pref = Yoru.playbackMemory.forUri(entry.uri) ?: run {
            prefRestoredFor = entry.uri
            return@LaunchedEffect
        }
        var restored = false
        for (group in tracks.groups) {
            for (i in 0 until group.length) {
                val f = group.getTrackFormat(i)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> if (
                        f.language.orEmpty() == pref.audioLanguage &&
                        f.label.orEmpty() == pref.audioLabel
                    ) {
                        selectTrack(player, group, i)
                        restored = true
                    }
                    C.TRACK_TYPE_TEXT -> {
                        if (pref.subtitlesOff) {
                            subtitlesOn = false
                            applyTextTrackEnabled(player, false)
                            restored = true
                        } else if (
                            f.language.orEmpty() == pref.subtitleLanguage &&
                            f.label.orEmpty() == pref.subtitleLabel
                        ) {
                            subtitlesOn = true
                            selectTrack(player, group, i)
                            restored = true
                        }
                    }
                }
            }
        }
        prefRestoredFor = entry.uri
    }

    BackHandler(enabled = panel != null) {
        if (panel == PanelPage.ROOT) panel = null else panel = PanelPage.ROOT
    }

    val bump: () -> Unit = { controlsVisible = true; tick++ }
    val toggleFullscreen: () -> Unit = {
        OrientationController.toggleLandscapeLock(isLandscape, activity)
        bump()
    }
    /** 小窗键：播放不中断，导航回进入全屏前的页面（vm 记录来源页快照）。 */
    val enterMiniWindow: () -> Unit = {
        saveProgress()
        savePlaybackPreference()
        vm.enterMini(screen.copy(startIndex = index, startPositionMs = player.currentPosition))
    }

    /** 步进：以当前真实播放位置为基准，落点夹在 [0, 时长-0.5s] 内。 */
    fun seekBy(deltaMs: Long) {
        val dur = duration
        val raw = player.currentPosition + deltaMs
        val target = if (dur > 500L) {
            raw.coerceIn(0L, dur - 500L)
        } else {
            raw.coerceAtLeast(0L)
        }
        player.seekTo(target)
        SmbMediaCache.request(entry.uri, target, dur, entry.sizeBytes, immediate = true)
        bump()
    }

    var introMark by remember(entry.uri) { mutableStateOf(Yoru.introOutro.get(entry.uri)) }

    // 步进长按/耳机键与底栏的 ± 按钮用同一个步长。
    LaunchedEffect(settings.seekStepSeconds) {
        val ms = settings.seekStepSeconds * 1_000L
        player.setSeekBackIncrementMs(ms)
        player.setSeekForwardIncrementMs(ms)
    }

    IntroOutroSkip(
        player = player,
        mediaUri = if (uriMatches) entry.uri else null,
        positionMs = position,
        durationMs = duration,
        seeking = seekTarget != null,
        onSkipped = { kind, _ ->
            banner = BannerMessage(if (kind == SkipKind.INTRO) "已跳过片头" else "已跳到片尾")
            controlsVisible = true
        }
    )

    // 缩放/平移发生在手势层，画面本体在根布局的 VideoOverlayHost 里：
    // 这里把变换快照转发过去，由浮层统一应用到唯一 AndroidView。
    val preferSurface by controller.preferSurfaceView.collectAsStateWithLifecycle()
    LaunchedEffect(preferSurface) {
        if (preferSurface) gestures.resetZoom()
    }
    SideEffect {
        controller.updateTransform(gestures.scale, gestures.offset.x, gestures.offset.y)
    }

    // 画面 resize 模式（原始/拉伸/裁剪）同样交给浮层；小窗态浮层强制 FIT。
    LaunchedEffect(aspect) {
        controller.setResizeMode(
            when (aspect) {
                AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                AspectMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        )
    }

    val currentVideoLabel = remember(tracksVersion, entry.uri) {
        highestVideoLabel(player.currentTracks)
    }

    // 纯 Chrome：透明底。视频画面由根布局 VideoOverlayHost 渲染在本页之下，
    // 占位 Box 只负责把舞台矩形上报给浮层对齐。
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val ratio = when (aspect) {
                AspectMode.R16_9 -> 16f / 9f
                AspectMode.R4_3 -> 4f / 3f
                else -> null
            }
            val videoW = if (ratio == null) maxWidth else {
                if (maxWidth / maxHeight > ratio) maxHeight * ratio else maxWidth
            }
            val videoH = if (ratio == null) maxHeight else videoW / ratio
            Box(
                Modifier
                    .size(videoW, videoH)
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        controller.reportStageRect(StageRect(b.left, b.top, b.width, b.height))
                    }
            )
        }

        // 手势层
        Box(
            Modifier
                .fillMaxSize()
                .videoTapAndHold(
                    holdEnabled = settings.longPressSpeed && panel == null,
                    isZoomed = gestures.isZoomed,
                    onTap = {
                        // 单击只管控制条的显隐，不暂停播放。
                        controlsVisible = !controlsVisible
                        tick++
                    },
                    onDoubleTap = {
                        // 双击 = 画面放大 / 复原；暂停统一走控制条主按钮，不再占用双击。
                        if (controller.preferSurfaceView.value) {
                            // SurfaceView 走独立窗口，Compose 缩放带不动画面；别给假的 2× 反馈。
                            YoruMessenger.show("HDR 输出下暂不支持画面放大")
                        } else {
                            zoomHud = gestures.toggleZoom()
                        }
                        bump()
                    },
                    onHoldStart = {
                        longPressing = true
                        player.setPlaybackSpeed(settings.longPressRate)
                    },
                    onHoldEnd = {
                        longPressing = false
                        player.setPlaybackSpeed(speed)
                    }
                )
                .videoGestures(
                    state = gestures,
                    player = player,
                    enabled = panel == null && mode != PlayMode.MINI && uriMatches,
                    bottomExclusion = 72.dp,
                    zoomEnabled = !preferSurface,
                    onSeekCommit = { target -> player.seekTo(target) }
                )
                .pointerInput(settings.brightnessGesture, settings.volumeGesture, zoomScale, panel) {
                    if (gestures.isZoomed || panel != null) return@pointerInput
                    var startX = 0f
                    var totalDrag = 0f
                    var startBrightness = 1f
                    var startVolume = 0
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            startX = offset.x
                            totalDrag = 0f
                            hudLeft = offset.x < pageSize.width / 2f
                            startBrightness = brightness
                            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (pageSize.width <= 0 || pageSize.height <= 0) return@detectVerticalDragGestures
                            change.consume()
                            totalDrag += dragAmount
                            val isLeft = startX < pageSize.width / 2f
                            if (isLeft && settings.brightnessGesture) {
                                val next = (startBrightness - totalDrag / pageSize.height).coerceIn(0.01f, 1f)
                                brightness = next
                                activity?.window?.let { window ->
                                    val attrs = window.attributes
                                    attrs.screenBrightness = next
                                    window.attributes = attrs
                                }
                                hudText = "亮度 ${(next * 100).roundToInt()}%"
                            } else if (!isLeft && settings.volumeGesture) {
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val next = (startVolume - (totalDrag / pageSize.height) * max).roundToInt()
                                    .coerceIn(0, max)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                hudText = "音量 ${(next * 100f / max).roundToInt()}%"
                            }
                        },
                        onDragEnd = {
                            val keep = hudText
                            hudText = keep
                        },
                        onDragCancel = { hudText = null }
                    )
                }
        )

        LaunchedEffect(hudText) {
            if (hudText != null) {
                delay(1_100)
                hudText = null
            }
        }

        LaunchedEffect(zoomHud) {
            if (zoomHud != null) {
                delay(700)
                zoomHud = null
            }
        }

        hudText?.let { text ->
            Box(
                Modifier
                    .align(if (hudLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(Rhythm.Hairline, Noir.Bone14, RoundedCornerShape(Rhythm.CornerMedium))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(text, style = YoruType.T2.copy(color = Noir.Bone))
            }
        }

        if (longPressing) {
            HoldSpeedHud(settings.longPressRate, Modifier.align(Alignment.Center))
        }
        zoomHud?.let { ZoomHud(it, Modifier.align(Alignment.Center)) }
        PlaybackHdrBadge(
            controlsVisible = controlsVisible,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .playbackHdrBadgeSafePadding()
        )

        seekTarget?.let { target ->
            Column(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(Rhythm.Hairline, Noir.Bone26, RoundedCornerShape(Rhythm.CornerMedium))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    Format.duration(target),
                    style = YoruType.T6.copy(fontFamily = FontFamily.Monospace, color = Noir.Champagne)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (seekDelta >= 0) "+${seekDelta / 1000} 秒" else "${seekDelta / 1000} 秒",
                    style = YoruType.MetaDim,
                    color = Noir.Bone56
                )
            }
        }

        if (!prepared || buffering) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(Rhythm.CornerMedium))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = Noir.Bone,
                        strokeWidth = 1.5.dp,
                        trackColor = Noir.Bone14
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (position == 0L) "正在初始化" else "正在缓冲…",
                    style = YoruType.MetaDim.copy(letterSpacing = 0.sp),
                    color = Noir.Bone56
                )
            }
        }

        error?.let { errMsg ->
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 36.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Noir.Surface)
                    .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("播放失败", style = YoruType.T7)
                Spacer(Modifier.height(8.dp))
                Text(
                    errMsg,
                    style = YoruType.BodySmall.copy(color = Noir.Bone40, lineHeight = 16.sp),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(18.dp))
                Row {
                    TextAction("返回", { vm.pop() }, color = Noir.Champagne)
                    Spacer(Modifier.width(24.dp))
                    TextAction("重试", {
                        controller.retryPlayback()
                    }, color = Noir.Bone56)
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            Column(Modifier.fillMaxSize()) {
                PlayerTopBar(
                    title = entry.name,
                    isLandscape = isLandscape,
                    onBack = { vm.pop() },
                    onPlaylist = { panel = PanelPage.PLAYLIST; bump() },
                    onSettings = { panel = PanelPage.ROOT; bump() },
                    onFullscreen = toggleFullscreen
                )
                Spacer(Modifier.weight(1f))
                if (isLandscape) {
                    LandscapeBottomBar(
                        player = player,
                        position = position,
                        duration = duration,
                        isPlaying = isPlaying,
                        videoLabel = currentVideoLabel,
                        onTogglePlay = {
                            if (player.isPlaying) player.pause() else player.play()
                            bump()
                        },
                        onNext = { goNext(); bump() },
                        onSeek = { ms ->
                            player.seekTo(ms)
                            SmbMediaCache.request(entry.uri, ms, duration, entry.sizeBytes, immediate = true)
                            bump()
                        },
                        onScrub = {},
                        stepSeconds = settings.seekStepSeconds,
                        onSeekBack = { seekBy(-settings.seekStepSeconds * 1_000L) },
                        onSeekForward = { seekBy(settings.seekStepSeconds * 1_000L) },
                        onPlaylist = { panel = PanelPage.PLAYLIST; bump() },
                        onSpeed = { panel = PanelPage.SPEED; bump() },
                        onTrack = { panel = PanelPage.VIDEO; bump() },
                        onMiniWindow = enterMiniWindow
                    )
                } else {
                    PortraitBottomBar(
                        player = player,
                        position = position,
                        duration = duration,
                        isPlaying = isPlaying,
                        onTogglePlay = {
                            if (player.isPlaying) player.pause() else player.play()
                            bump()
                        },
                        onSeek = { ms ->
                            player.seekTo(ms)
                            SmbMediaCache.request(entry.uri, ms, duration, entry.sizeBytes, immediate = true)
                            bump()
                        },
                        onScrub = {},
                        onFullscreen = toggleFullscreen,
                        stepSeconds = settings.seekStepSeconds,
                        onSeekBack = { seekBy(-settings.seekStepSeconds * 1_000L) },
                        onSeekForward = { seekBy(settings.seekStepSeconds * 1_000L) },
                        onMiniWindow = enterMiniWindow
                    )
                }
            }
        }

        banner?.let { b ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (isLandscape) 148.dp else 94.dp, start = 24.dp, end = 24.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .border(Rhythm.Hairline, Noir.Bone14, RoundedCornerShape(Rhythm.CornerMedium))
                    .clickNoRipple {
                        if (b.fromStartAt != null) player.seekTo(0)
                        banner = null
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(
                    b.text,
                    style = YoruType.T1.copy(color = Noir.Bone, lineHeight = 16.sp)
                )
            }
        }

        YoruSheet(
            visible = panel != null,
            onDismiss = { panel = null }
        ) {
            when (panel) {
                PanelPage.ROOT -> SettingsPanel(
                    player = player,
                    entry = entry,
                    index = index,
                    playlistSize = playlist.size,
                    speed = speed,
                    aspect = aspect,
                    subtitlesOn = subtitlesOn,
                    videoLabel = currentVideoLabel,
                    hdrMode = hdrMode,
                    hdrState = hdrState,
                    introMark = introMark,
                    onOpen = { panel = it },
                    onToggleSubtitles = {
                        subtitlesOn = !subtitlesOn
                        applyTextTrackEnabled(player, subtitlesOn)
                        savePlaybackPreference()
                    }
                )
                PanelPage.VIDEO -> TrackPanel(
                    title = "视频轨道",
                    choices = buildTrackChoices(player.currentTracks, C.TRACK_TYPE_VIDEO),
                    empty = "该文件无视频轨道",
                    onSelect = { choice ->
                        selectTrack(player, choice.group, choice.index)
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.HDR_COLOR -> HdrColorPanel(
                    current = hdrMode,
                    hdrKind = hdr,
                    hdrState = hdrState,
                    onSelect = { selected ->
                        controller.setHdrColorMode(selected, reload = true)
                        savePlaybackPreference()
                        YoruMessenger.show("HDR 色彩已切换为：${selected.label}")
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.AUDIO -> TrackPanel(
                    title = "音频轨道",
                    choices = buildTrackChoices(player.currentTracks, C.TRACK_TYPE_AUDIO),
                    empty = "该文件无音频轨道",
                    onSelect = { choice ->
                        selectTrack(player, choice.group, choice.index)
                        savePlaybackPreference()
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.SUBTITLE -> SubtitlePanel(
                    player = player,
                    tracksVersion = tracksVersion,
                    external = externalSubtitles,
                    subtitlesOn = subtitlesOn,
                    offsetMs = settings.subtitleOffsetMs,
                    onOffset = { value ->
                        val next = value.coerceIn(-30_000, 30_000)
                        Yoru.settings.update { it.copy(subtitleOffsetMs = next) }
                        bump()
                    },
                    onLoadExternal = { subtitlePicker.launch(arrayOf("*/*")) },
                    onSelect = { choice ->
                        subtitlesOn = true
                        selectTrack(player, choice.group, choice.index)
                        savePlaybackPreference()
                        panel = PanelPage.ROOT
                    },
                    onOff = {
                        subtitlesOn = false
                        applyTextTrackEnabled(player, false)
                        savePlaybackPreference()
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.SPEED -> SpeedPanel(
                    current = speed,
                    onSelect = { value ->
                        speed = value
                        player.setPlaybackSpeed(value)
                        savePlaybackPreference()
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.ASPECT -> AspectPanel(
                    current = aspect,
                    onSelect = { value ->
                        aspect = value
                        Yoru.settings.update { it.copy(aspectMode = value) }
                        savePlaybackPreference()
                        panel = PanelPage.ROOT
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.PLAYLIST -> PlaylistPanel(
                    playlist = playlist,
                    currentIndex = index,
                    onSelect = { target ->
                        goTo(target)
                        panel = null
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.COMPLETION -> CompletionPanel(
                    onBack = { panel = PanelPage.ROOT }
                )
                PanelPage.INTRO -> IntroOutroPanel(
                    positionMs = position,
                    durationMs = duration,
                    mark = introMark,
                    autoSkip = settings.skipIntroOutro,
                    onToggleAutoSkip = { value ->
                        Yoru.settings.update { it.copy(skipIntroOutro = value) }
                        bump()
                    },
                    onMarkIntro = {
                        introMark = Yoru.introOutro.markIntro(entry.uri, player.currentPosition)
                        YoruMessenger.show("片头标在 ${Format.duration(introMark.introMs)}")
                        bump()
                    },
                    onMarkOutro = {
                        introMark = Yoru.introOutro.markOutro(entry.uri, player.currentPosition)
                        YoruMessenger.show("片尾从 ${Format.duration(introMark.outroMs)} 开始")
                        bump()
                    },
                    onClear = {
                        Yoru.introOutro.clear(entry.uri)
                        introMark = IntroOutroMark()
                        YoruMessenger.show("已清除这一集的片头片尾标记")
                        bump()
                    },
                    onBack = { panel = PanelPage.ROOT }
                )
                null -> Unit
            }
        }

    }
}

