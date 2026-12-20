package com.xichen.yoru.ui.feed

import androidx.compose.ui.text.font.FontFamily
import android.content.res.Configuration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.xichen.yoru.ui.components.FileNameDialog
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.MediaSource
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.data.Sources
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.player.MediaItems
import com.xichen.yoru.player.PlayMode
import com.xichen.yoru.player.PlaybackSession
import com.xichen.yoru.player.PlayerEngine
import com.xichen.yoru.player.SmbMediaCache
import com.xichen.yoru.player.applySubtitleStyle
import com.xichen.yoru.ui.player.HoldSpeedHud
import com.xichen.yoru.ui.player.ZoomHud
import com.xichen.yoru.ui.player.PlaybackHdrBadge
import com.xichen.yoru.ui.player.playbackHdrBadgeSafePadding
import com.xichen.yoru.ui.player.VideoGestureState
import com.xichen.yoru.ui.player.autoHideControls
import com.xichen.yoru.ui.player.rememberPlayerTick
import com.xichen.yoru.ui.player.videoGestures
import com.xichen.yoru.ui.player.videoTapAndHold
import com.xichen.yoru.player.applyTextTrackEnabled
import com.xichen.yoru.player.describePlaybackError
import com.xichen.yoru.player.isDecoderFailure
import com.xichen.yoru.player.retryWithoutAudio
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.data.SkipKind
import com.xichen.yoru.ui.player.IntroOutroSkip
import com.xichen.yoru.ui.components.PlayGlyph
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.ui.components.YoruEmpty
import com.xichen.yoru.ui.nav.KeepScreenOn
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.MediaTypes
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(UnstableApi::class)
@Composable
fun FeedScreen(vm: YoruViewModel, screen: Screen.Feed) {
    val context = LocalContext.current
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val source: MediaSource? = remember(screen.source) {
        runCatching { Sources.forRef(screen.source) }.getOrNull()
    }
    val pagerState = rememberPagerState(initialPage = screen.startIndex) { screen.videos.size }
    // 所有权上提：per-page player map 已删除，全 Feed 借用全局唯一实例。
    val controller = Yoru.playback
    val player = controller.player
    val sessionOwner = remember { Any() }
    val mode by controller.mode.collectAsStateWithLifecycle()
    val session by controller.session.collectAsStateWithLifecycle()
    var subtitlesByBase by remember { mutableStateOf<Map<String, List<MediaEntry>>>(emptyMap()) }
    var subtitlesLoaded by remember { mutableStateOf(!settings.autoSubtitle) }
    val resumeMap = remember { mutableStateMapOf<Int, Long>() }
    var speed by remember { mutableFloatStateOf(1f) }
    var crop by remember { mutableStateOf(settings.feedFillWindow) }
    var subtitlesOn by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var longPressing by remember { mutableStateOf(false) }
    var zoomHud by remember { mutableStateOf<Boolean?>(null) }
    var infoOpen by remember { mutableStateOf(false) }
    // 缩放与 scrub 的规则和全屏播放器一致，状态收在 VideoGestureState 里。
    val gestures = remember { VideoGestureState() }
    val zoomScale = gestures.scale
    val isSeeking = gestures.seekTargetMs != null
    val isPlaying by controller.isPlaying.collectAsStateWithLifecycle()
    val buffering by controller.buffering.collectAsStateWithLifecycle()
    val hasText by controller.hasTextTracks.collectAsStateWithLifecycle()
    val error by controller.error.collectAsStateWithLifecycle()

    // 放大角标只闪一下，不长期占屏。
    LaunchedEffect(zoomHud) {
        if (zoomHud != null) {
            delay(1_100)
            zoomHud = null
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, screen.videos.lastIndex)
    val currentEntry = screen.videos[currentIndex]
    val uriMatches = session?.entry?.uri == currentEntry.uri
    // 进度与时长由 rememberPlayerTick 统一轮询，本页不再自己写 while(true)+delay。
    val tickState = rememberPlayerTick(player)
    val position = tickState.positionMs
    val duration = tickState.durationMs
    val sourceLabel = if (screen.source.type == SourceType.SMB) "SMB" else "LOCAL"

    // 亮屏保持收归 VideoOverlayHost；小窗跨页存活时同样生效。

    IntroOutroSkip(
        player = player,
        mediaUri = if (uriMatches) currentEntry.uri else null,
        positionMs = position,
        durationMs = duration,
        seeking = isSeeking,
        onSkipped = { kind, _ ->
            YoruMessenger.show(if (kind == SkipKind.INTRO) "已跳过片头" else "已跳到片尾")
        }
    )

    // feed 每 5 秒落一次进度，位置差小于 2 秒不写；落盘出口在 controller。
    LaunchedEffect(currentIndex, isPlaying, uriMatches) {
        if (!isPlaying || !uriMatches) return@LaunchedEffect
        var lastPosition = player.currentPosition
        while (true) {
            kotlinx.coroutines.delay(5_000)
            if (!player.isPlaying) continue
            val pos = player.currentPosition
            if (abs(pos - lastPosition) >= 2_000) {
                controller.saveProgress()
                lastPosition = pos
            }
        }
    }

    LaunchedEffect(screen.dirPath, settings.autoSubtitle, source) {
        if (settings.autoSubtitle && source != null) {
            subtitlesByBase = runCatching {
                source.list(screen.dirPath, includeSubtitles = true)
                    .filter { it.kind == MediaKind.SUBTITLE }
                    .groupBy { MediaTypes.baseName(it.name).lowercase() }
            }.getOrDefault(emptyMap())
        }
        subtitlesLoaded = true
    }

    LaunchedEffect(currentIndex) {
        gestures.resetZoom()
    }

    // 翻页：存旧位置 → setMediaItem → seekTo（controller 收口）。
    // 滑走暂停/滑回续播语义保留：续播位置仍走 history.resumeFor；
    // 滑到小窗正在播的同一条时直接收编，不重载媒体。
    val preferSurface by controller.preferSurfaceView.collectAsStateWithLifecycle()
    LaunchedEffect(preferSurface) {
        if (preferSurface) gestures.resetZoom()
    }
    LaunchedEffect(currentIndex, subtitlesLoaded, source) {
        if (source == null || !subtitlesLoaded) return@LaunchedEffect
        val entry = screen.videos[currentIndex]
        val resume = Yoru.history.resumeFor(entry.uri)
        val resumeMs = if (resume != null && resume.isResumable) resume.positionMs else 0L
        val reused = controller.currentUri == entry.uri && controller.mode.value != PlayMode.HIDDEN
        if (!reused) {
            val savedMode = if (Yoru.settings.current.rememberPlayback) {
                Yoru.playbackMemory.forUri(entry.uri)?.hdrModeName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { HdrColorMode.valueOf(it) }.getOrNull() }
            } else null
            controller.prepareHdrMode(savedMode ?: Yoru.settings.current.defaultHdrMode)
        }
        controller.playFeedItem(
            PlaybackSession(entry, screen.source, sessionOwner),
            MediaItems.build(entry, MediaItems.subtitlesFor(entry, subtitlesByBase)),
            resumeMs
        )
        if (!reused && resumeMs > 0L) resumeMap[currentIndex] = resumeMs
    }

    LaunchedEffect(error) {
        if (error != null) controlsVisible = true
    }

    autoHideControls(
        visible = controlsVisible,
        playing = isPlaying,
        seconds = settings.autoHideSeconds,
        wake = tick,
        onHide = { controlsVisible = false }
    )

    LaunchedEffect(session?.entry?.uri, speed, subtitlesOn, longPressing) {
        if (!longPressing) player.setPlaybackSpeed(speed)
        applyTextTrackEnabled(player, subtitlesOn)
    }

    // 画面裁剪/原比例与缩放变换交给根布局浮层。
    LaunchedEffect(crop) {
        controller.setResizeMode(
            if (crop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        )
    }
    SideEffect {
        controller.updateTransform(gestures.scale, gestures.offset.x, gestures.offset.y)
    }
    // Feed 态浮层矩形跟随 pager 页偏移平移。
    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.currentPageOffsetFraction }
            .collect { controller.updateFeedOffset(it) }
    }

    val bump: () -> Unit = {
        controlsVisible = true
        tick++
    }
    DisposableEffect(Unit) {
        onDispose {
            // 小窗态不停播（enterMini 后的退场正是靠这条保活）；
            // 会话归属校验避免转场期间误杀接管的页面。SMB 预取取消收归 controller。
            controller.stopPlayback(sessionOwner)
            controller.updateFeedOffset(0f)
            controller.resetTransform()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (source == null) {
            Box(Modifier.fillMaxSize().background(Noir.Stage))
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("播放源不可用", style = YoruType.SectionTitle)
                    Spacer(Modifier.height(10.dp))
                    Text("NAS 连接信息可能已被删除。", style = YoruType.BodySmall.copy(color = Noir.Bone40))
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "返回",
                        style = YoruType.Button.copy(color = Noir.Champagne),
                        modifier = Modifier.pointerInput(Unit) { detectTapGestures { vm.pop() } }
                    )
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = if (screen.source.type == SourceType.LOCAL) 1 else 0,
                userScrollEnabled = zoomScale == 1f && !longPressing
            ) { page ->
                FeedPage(
                    index = page,
                    entry = screen.videos[page],
                    count = screen.videos.size,
                    isCurrent = page == currentIndex,
                    controlsVisible = controlsVisible,
                    player = player,
                    gesturesEnabled = page == currentIndex && uriMatches && mode != PlayMode.MINI,
                    zoomEnabled = !preferSurface,
                    gestures = gestures,
                    speed = speed,
                    onTap = {
                        // 单击只唤醒/收起控制条，不参与播放暂停。
                        if (controlsVisible) controlsVisible = false else bump()
                    },
                    onDoubleTap = {
                        // 双击 = 画面放大 / 复原；暂停统一走控制条主按钮。
                        if (controller.preferSurfaceView.value) {
                            // SurfaceView 走独立窗口，Compose 缩放带不动画面；别给假的 2× 反馈。
                            YoruMessenger.show("HDR 输出下暂不支持画面放大")
                        } else {
                            zoomHud = gestures.toggleZoom()
                        }
                        bump()
                    },
                    holdEnabled = settings.longPressSpeed,
                    isZoomed = gestures.isZoomed,
                    onHoldStart = {
                        longPressing = true
                        player.setPlaybackSpeed(settings.longPressRate)
                    },
                    onHoldEnd = {
                        longPressing = false
                        player.setPlaybackSpeed(speed)
                    }
                )
            }

            val resumeAt = resumeMap[currentIndex]
            LaunchedEffect(currentIndex, resumeAt) {
                if (resumeAt != null) {
                    kotlinx.coroutines.delay(4200)
                    resumeMap.remove(currentIndex)
                }
            }
            if (resumeAt != null) {
                ResumePill(
                    positionMs = resumeAt,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (isLandscape) 40.dp else 96.dp),
                    onFromStart = {
                        player.seekTo(0)
                        resumeMap.remove(currentIndex)
                        bump()
                    }
                )
            }

            if (buffering || !isPlaying) {
                // 中央暂停键：只在暂停且没有缓冲、没有错误时出现。
                if (!isPlaying && !buffering && error == null && zoomScale == 1f && !isSeeking) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(Rhythm.Hairline, Noir.Bone40, CircleShape)
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    player.play()
                                    bump()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PlayGlyph(Modifier.size(26.dp), Noir.Bone)
                    }
                }
            }

            if (buffering && error == null) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = Noir.Bone,
                        strokeWidth = 1.5.dp,
                        trackColor = Noir.Bone14
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (screen.source.type == SourceType.SMB) "连接 NAS…" else "准备播放…",
                        style = YoruType.MetaDim.copy(letterSpacing = 0.sp),
                        color = Noir.Bone56
                    )
                }
            }

            if (error != null) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(Rhythm.CornerMedium))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("这一条播放不了", style = YoruType.T7)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        error!!,
                        style = YoruType.BodySmall.copy(color = Noir.Bone40, lineHeight = 16.sp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "重试",
                        style = YoruType.Button.copy(color = Noir.Champagne),
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures {
                                controller.retryPlayback()
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    val latestIndex by androidx.compose.runtime.rememberUpdatedState(currentIndex)
                    val latestPosition by androidx.compose.runtime.rememberUpdatedState(position)
                    Text(
                        "用完整播放器打开",
                        style = YoruType.Button.copy(color = Noir.Bone56),
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures {
                                // 同 uri 进播放器由 controller 直接复用，不再暂停/取消预取。
                                vm.openPlayerFromFeed(
                                    screen.source,
                                    screen.dirPath,
                                    screen.videos,
                                    latestIndex,
                                    latestPosition
                                )
                            }
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                FeedOverlay(
                    entry = currentEntry,
                    index = currentIndex,
                    count = screen.videos.size,
                    sourceLabel = sourceLabel,
                    player = player,
                    isPlaying = isPlaying,
                    speed = speed,
                    crop = crop,
                    hasText = hasText,
                    subtitlesOn = subtitlesOn,
                    position = position,
                    duration = duration,
                    isLandscape = isLandscape,
                    onBack = { vm.pop() },
                    onShowInfo = { infoOpen = true },
                    onTogglePlay = {
                        if (player.isPlaying) player.pause() else player.play()
                        bump()
                    },
                    onCycleSpeed = {
                        speed = when (speed) {
                            1f -> 1.5f
                            1.5f -> 2f
                            else -> 1f
                        }
                        bump()
                    },
                    onToggleCrop = {
                        val next = !crop
                        crop = next
                        Yoru.settings.update { it.copy(feedFillWindow = next) }
                        bump()
                    },
                    onToggleSubtitles = {
                        subtitlesOn = !subtitlesOn
                        bump()
                    },
                    onOpenPlayer = {
                        vm.openPlayerFromFeed(
                            screen.source,
                            screen.dirPath,
                            screen.videos,
                            currentIndex,
                            position
                        )
                    },
                    onMiniWindow = {
                        controller.saveProgress()
                        vm.enterMini(screen.copy(startIndex = currentIndex))
                    },
                    onSeek = { ms -> player.seekTo(ms); bump() },
                    onInteract = bump
                )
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
            if (infoOpen) {
                FileNameDialog(
                    name = currentEntry.name,
                    location = Sources.displayPath(screen.source, screen.dirPath),
                    onDismiss = { infoOpen = false }
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FeedPage(
    index: Int,
    entry: MediaEntry,
    count: Int,
    isCurrent: Boolean,
    controlsVisible: Boolean,
    player: ExoPlayer,
    gesturesEnabled: Boolean,
    zoomEnabled: Boolean,
    gestures: VideoGestureState,
    speed: Float,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    holdEnabled: Boolean,
    isZoomed: Boolean,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit
) {
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val seekTarget = gestures.seekTargetMs
    val seekDelta = gestures.seekDeltaMs

    // 画面由根布局 VideoOverlayHost 渲染（全屏态沉到导航内容之下），本页只是透明手势面。
    // 当前页接手势（单击唤醒、双击暂停、横拖 scrub、捏合缩放）；非当前页/小窗态只留点按唤醒。
    Box(Modifier.fillMaxSize()) {
        if (gesturesEnabled) {
            Box(
                Modifier
                    .fillMaxSize()
                    .videoTapAndHold(
                        holdEnabled = holdEnabled,
                        isZoomed = isZoomed,
                        onTap = onTap,
                        onDoubleTap = onDoubleTap,
                        onHoldStart = onHoldStart,
                        onHoldEnd = onHoldEnd
                    )
                    .videoGestures(
                        state = gestures,
                        player = player,
                        enabled = true,
                        bottomExclusion = 64.dp,
                        zoomEnabled = zoomEnabled,
                        onSeekCommit = { target ->
                            // 松手落点顺手预取，回拖时不必再等 NAS 重新开文件。
                            SmbMediaCache.request(
                                entry.uri,
                                target,
                                player.duration,
                                entry.sizeBytes,
                                immediate = true
                            )
                            player.seekTo(target)
                        }
                    )
            )
        } else {
            val latestTap by androidx.compose.runtime.rememberUpdatedState(onTap)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { latestTap() }) }
            ) {
                if (!isCurrent) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.10f),
                                    0.55f to Color.Black.copy(alpha = 0.32f),
                                    1f to Color.Black.copy(alpha = 0.78f)
                                )
                            )
                    ) {
                        Column(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(
                                    start = if (isLandscape) 32.dp else 24.dp,
                                    end = 24.dp,
                                    bottom = if (isLandscape) 36.dp else 120.dp
                                )
                        ) {
                            Text(
                                (index + 1).toString().padStart(2, '0'),
                                style = YoruType.Meta.copy(letterSpacing = 0.sp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                entry.name,
                                style = if (isLandscape) YoruType.T6 else YoruType.T7,
                                maxLines = if (isLandscape) 2 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${index + 1} / $count",
                                style = YoruType.Time.copy(color = Noir.Bone40)
                            )
                        }
                    }
                }
            }
        }

        seekTarget?.let { target ->
            Column(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .border(Rhythm.Hairline, Noir.Bone14, RoundedCornerShape(50))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    Format.duration(target),
                    style = YoruType.T6.copy(fontFamily = FontFamily.Monospace, color = Noir.Champagne)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (seekDelta >= 0) "+${seekDelta / 1000} 秒" else "${seekDelta / 1000} 秒",
                    style = YoruType.MetaDim,
                    color = Noir.Bone56
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun saveFeedHistory(player: ExoPlayer, entry: MediaEntry, source: SourceRef) {
    val duration = player.duration
    val position = player.currentPosition
    if (duration <= 0L || position <= 0L) return
    Yoru.history.upsert(
        ResumeRecord(
            mediaUri = entry.uri,
            fileName = entry.name,
            positionMs = position,
            durationMs = duration,
            sourceType = source.type,
            connectionId = source.connectionId,
            shareName = source.shareName,
            path = entry.path,
            timestamp = System.currentTimeMillis(),
            mediaType = "video"
        )
    )
}
