package com.xichen.yoru.ui.player

import androidx.compose.ui.text.font.FontFamily
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.player.HdrOutput
import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.util.HdrKind
import com.xichen.yoru.util.HdrRules
import com.xichen.yoru.util.HdrState
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Format as MediaFormat
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.AspectMode
import com.xichen.yoru.data.CompletionAction
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.SheetOption
import com.xichen.yoru.ui.components.SheetTitle
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruSwitch
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.data.IntroOutroMark
import com.xichen.yoru.util.Format
import kotlin.math.abs

/**
 * 播放器设置面板：轨道、字幕、速度、比例、播放列表与完成动作。
 *
 * 从 PlayerScreen 拆出，顺带收纳轨道标签/选择的纯函数，
 * 屏幕本体只负责决定当前打开的是哪一页。
 */
@Composable
internal fun SettingsPanel(
    player: ExoPlayer,
    entry: MediaEntry,
    index: Int,
    playlistSize: Int,
    speed: Float,
    aspect: AspectMode,
    subtitlesOn: Boolean,
    videoLabel: String,
    hdrMode: HdrColorMode,
    hdrState: HdrState,
    introMark: IntroOutroMark,
    onOpen: (PanelPage) -> Unit,
    onToggleSubtitles: () -> Unit
) {
    SheetTitle("设置", subtitle = entry.name)
    PanelRow("01", "视频轨道", videoLabel) { onOpen(PanelPage.VIDEO) }
    PanelRow("02", "HDR 色彩", hdrColorPanelSummary(hdrMode, hdrState)) { onOpen(PanelPage.HDR_COLOR) }
    PanelRow("03", "音频轨道", audioLabel(player.currentTracks)) { onOpen(PanelPage.AUDIO) }
    PanelRow("04", "字幕选择", subtitleLabel(player.currentTracks, subtitlesOn)) { onOpen(PanelPage.SUBTITLE) }
    PanelRow("05", "速度", speedLabel(speed)) { onOpen(PanelPage.SPEED) }
    PanelRow("06", "视频比例", aspect.label) { onOpen(PanelPage.ASPECT) }
    PanelRow("07", "播放列表", "${index + 1} / $playlistSize") { onOpen(PanelPage.PLAYLIST) }
    PanelRow(
        "08",
        "播放完成动作",
        com.xichen.yoru.Yoru.settings.current.completionAction.label
    ) { onOpen(PanelPage.COMPLETION) }
    PanelRow("09", "片头片尾", introOutroLabel(introMark)) { onOpen(PanelPage.INTRO) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("10", style = YoruType.T1.copy(color = Noir.Champagne))
        Spacer(Modifier.width(14.dp))
        Text(
            if (subtitlesOn) "隐藏自定义字幕" else "显示自定义字幕",
            style = YoruType.RowTitle,
            modifier = Modifier.weight(1f)
        )
        YoruSwitch(checked = subtitlesOn, onCheckedChange = { onToggleSubtitles() })
    }
    Spacer(Modifier.height(6.dp))
    Hairline()
}

@Composable
internal fun PanelRow(
    index: String,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickNoRipple(onClick = onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(index, style = YoruType.T1.copy(color = Noir.Champagne))
        Spacer(Modifier.width(14.dp))
        Text(title, style = YoruType.RowTitle, modifier = Modifier.weight(1f))
        Text(
            value,
            style = YoruType.BodySmall.copy(color = Noir.Bone40),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(150.dp).padding(end = 4.dp)
        )
        Icon(
            Icons.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = Noir.Bone26,
            modifier = Modifier.size(16.dp)
        )
    }
    Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
}

@Composable
internal fun TrackPanel(
    title: String,
    choices: List<TrackChoice>,
    empty: String,
    onSelect: (TrackChoice) -> Unit,
    onBack: () -> Unit
) {
    SheetTitle(title, onBack = onBack)
    if (choices.isEmpty()) {
        Text(empty, style = YoruType.BodySmall.copy(color = Noir.Bone40), modifier = Modifier.padding(vertical = 18.dp))
    } else {
        choices.forEach { choice ->
            SheetOption(
                label = choice.label,
                selected = choice.selected,
                supporting = choice.supporting,
                onClick = { if (choice.supported) onSelect(choice) }
            )
            Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
        }
    }
}

@Composable
internal fun SubtitlePanel(
    player: ExoPlayer,
    tracksVersion: Int,
    external: List<androidx.media3.common.MediaItem.SubtitleConfiguration>,
    subtitlesOn: Boolean,
    offsetMs: Int,
    onOffset: (Int) -> Unit,
    onLoadExternal: () -> Unit,
    onSelect: (TrackChoice) -> Unit,
    onOff: () -> Unit,
    onBack: () -> Unit
) {
    SheetTitle("字幕选择", onBack = onBack)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (external.isEmpty()) "同名字幕会自动加载" else "已加载 ${external.size} 条外部字幕",
            style = YoruType.BodySmall.copy(color = Noir.Bone40),
            modifier = Modifier.weight(1f)
        )
        TextAction("加载外部字幕", onLoadExternal)
    }
    Spacer(Modifier.height(8.dp))
    SheetOption(
        label = "关闭字幕",
        selected = !subtitlesOn,
        onClick = onOff
    )
    Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    StepperRow(
        label = "字幕延迟",
        value = Format.subtitleOffset(offsetMs),
        hint = "正数让字幕晚出，负数提前；调整后拖一下进度条或重进播放即生效",
        showReset = offsetMs != 0,
        onMinus = { onOffset((offsetMs - 500).coerceAtLeast(-30_000)) },
        onPlus = { onOffset((offsetMs + 500).coerceAtMost(30_000)) },
        onReset = { onOffset(0) }
    )
    Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    val choices = buildTrackChoices(player.currentTracks, C.TRACK_TYPE_TEXT)
    if (choices.isEmpty()) {
        Text(
            "该文件无字幕轨道",
            style = YoruType.BodySmall.copy(color = Noir.Bone40),
            modifier = Modifier.padding(vertical = 14.dp)
        )
    } else {
        choices.forEach { choice ->
            SheetOption(
                label = choice.label,
                selected = choice.selected && subtitlesOn,
                supporting = choice.supporting,
                onClick = { if (choice.supported) onSelect(choice) }
            )
            Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
        }
    }
}

@Composable
internal fun SpeedPanel(current: Float, onSelect: (Float) -> Unit, onBack: () -> Unit) {
    SheetTitle("速度", onBack = onBack)
    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
        SheetOption(
            label = speedLabel(value),
            selected = abs(current - value) < 0.01f,
            onClick = { onSelect(value) }
        )
        Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    }
}

@Composable
internal fun AspectPanel(current: AspectMode, onSelect: (AspectMode) -> Unit, onBack: () -> Unit) {
    SheetTitle("视频比例", onBack = onBack)
    AspectMode.entries.forEach { mode ->
        SheetOption(
            label = mode.label,
            selected = current == mode,
            onClick = { onSelect(mode) }
        )
        Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    }
}

@Composable
internal fun ChipRow(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(if (selected == value) Noir.ChampagneSoft else Color.Transparent)
                    .border(
                        1.dp,
                        if (selected == value) Noir.Champagne.copy(alpha = 0.55f) else Noir.Hairline,
                        RoundedCornerShape(Rhythm.CornerMedium)
                    )
                    .clickNoRipple { onSelect(value) }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    style = YoruType.T1.copy(
                        color = if (selected == value) Noir.Champagne else Noir.Bone56
                    )
                )
            }
        }
    }
}

@Composable
internal fun ChipRowMulti(
    options: List<Pair<String, String>>,
    selected: Set<String>,
    onToggle: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (key, label) ->
            val on = key in selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(if (on) Noir.ChampagneSoft else Color.Transparent)
                    .border(
                        1.dp,
                        if (on) Noir.Champagne.copy(alpha = 0.55f) else Noir.Hairline,
                        RoundedCornerShape(Rhythm.CornerMedium)
                    )
                    .clickNoRipple { onToggle(key) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    style = YoruType.T1.copy(
                        color = if (on) Noir.Champagne else Noir.Bone56
                    )
                )
            }
        }
    }
}

@Composable
internal fun PlaylistPanel(
    playlist: List<MediaEntry>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onBack: () -> Unit
) {
    SheetTitle("播放列表", subtitle = "${playlist.size} 个视频", onBack = onBack)
    playlist.forEachIndexed { i, item ->
        SheetOption(
            label = item.name,
            selected = i == currentIndex,
            index = (i + 1).toString().padStart(2, '0'),
            onClick = { onSelect(i) }
        )
    }
}

@Composable
internal fun CompletionPanel(onBack: () -> Unit) {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    SheetTitle("播放完成动作", onBack = onBack)
    CompletionAction.entries.forEach { action ->
        SheetOption(
            label = action.label,
            selected = settings.completionAction == action,
            onClick = {
                Yoru.settings.update { it.copy(completionAction = action) }
                onBack()
            }
        )
        Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    }
}

internal fun selectTrack(player: Player, group: Tracks.Group, index: Int) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(group.type, false)
        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
        .build()
}

internal fun buildTrackChoices(tracks: Tracks, type: Int): List<TrackChoice> {
    val result = mutableListOf<TrackChoice>()
    for (group in tracks.groups) {
        if (group.type != type) continue
        for (i in 0 until group.length) {
            val f = group.getTrackFormat(i)
            when (type) {
                C.TRACK_TYPE_VIDEO -> result.add(
                    TrackChoice(
                        group = group,
                        index = i,
                        label = videoLabel(f),
                        supporting = videoSupporting(f),
                        selected = group.isTrackSelected(i),
                        supported = group.isTrackSupported(i)
                    )
                )
                C.TRACK_TYPE_AUDIO -> result.add(
                    TrackChoice(
                        group = group,
                        index = i,
                        label = audioTrackLabel(f),
                        supporting = audioSupporting(f),
                        selected = group.isTrackSelected(i),
                        supported = group.isTrackSupported(i)
                    )
                )
                C.TRACK_TYPE_TEXT -> result.add(
                    TrackChoice(
                        group = group,
                        index = i,
                        label = f.label ?: languageLabel(f.language) ?: "字幕",
                        supporting = f.sampleMimeType ?: "文本字幕",
                        selected = group.isTrackSelected(i),
                        supported = group.isTrackSupported(i)
                    )
                )
            }
        }
    }
    return result
}

internal fun audioLabel(tracks: Tracks): String {
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        for (i in 0 until group.length) {
            if (group.isTrackSelected(i)) return audioTrackLabel(group.getTrackFormat(i))
        }
    }
    return "自动"
}

internal fun subtitleLabel(tracks: Tracks, on: Boolean): String {
    if (!on) return "关闭"
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_TEXT) continue
        for (i in 0 until group.length) {
            if (group.isTrackSelected(i)) {
                val f = group.getTrackFormat(i)
                return f.label ?: languageLabel(f.language) ?: "字幕"
            }
        }
    }
    return "自动"
}

internal fun highestVideoLabel(tracks: Tracks): String {
    var best: MediaFormat? = null
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        for (i in 0 until group.length) {
            val f = group.getTrackFormat(i)
            if (best == null || f.height > best.height) best = f
        }
    }
    return best?.let { videoLabel(it) } ?: "视频轨道"
}

internal fun videoLabel(format: MediaFormat): String {
    val h = format.height
    val base = when {
        h >= 2160 -> "4K/UHD"
        h >= 1440 -> "2K/1440P"
        h >= 1080 -> "1080P"
        h >= 720 -> "720P"
        h > 0 -> "${h}P"
        else -> "视频"
    }
    val kind = HdrOutput.classifyFormat(format)
    return if (kind.isHdr) "$base · ${HdrRules.badge(kind)}" else base
}

internal fun videoSupporting(format: MediaFormat): String {
    val mbps = format.bitrate.takeIf { it > 0 }?.let {
        String.format(java.util.Locale.US, "%.1f Mbps", it / 1_000_000.0)
    } ?: "—"
    val codec = format.codecs ?: format.sampleMimeType ?: "视频"
    return "$mbps · $codec"
}

internal fun audioTrackLabel(format: MediaFormat): String {
    val lang = languageLabel(format.language) ?: format.label ?: "音轨"
    val kbps = format.bitrate.takeIf { it > 0 }?.let { "${it / 1000} Kbps" } ?: ""
    return if (kbps.isBlank()) lang else "$lang · $kbps"
}

internal fun audioSupporting(format: MediaFormat): String {
    val channels = format.channelCount.takeIf { it > 0 }?.let { "${it} 声道" } ?: ""
    val mime = format.sampleMimeType?.substringAfterLast('/')?.uppercase() ?: format.codecs ?: ""
    val khz = format.sampleRate.takeIf { it > 0 }?.let { "${it / 1000} kHz" } ?: ""
    return listOf(channels, mime, khz).filter { it.isNotBlank() }.joinToString(" · ")
}

internal fun languageLabel(language: String?): String? = when (language?.lowercase()) {
    "zh", "chi", "zho" -> "中文"
    "en", "eng" -> "English"
    "ja", "jpn" -> "日本語"
    "ko", "kor" -> "한국어"
    else -> language?.takeIf { it.isNotBlank() }
}

internal fun speedLabel(speed: Float): String = when {
    abs(speed - 0.5f) < 0.01f -> "0.5x"
    abs(speed - 0.75f) < 0.01f -> "0.75x"
    abs(speed - 1f) < 0.01f -> "1.0x"
    abs(speed - 1.25f) < 0.01f -> "1.25x"
    abs(speed - 1.5f) < 0.01f -> "1.5x"
    abs(speed - 2f) < 0.01f -> "2.0x"
    else -> String.format(java.util.Locale.US, "%.2fx", speed)
}

internal fun applyAspect(view: PlayerView, mode: AspectMode) {
    view.resizeMode = when (mode) {
        AspectMode.AUTO, AspectMode.R16_9, AspectMode.R4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }
}

/** 面板上"片头片尾"那一行显示的摘要。 */
internal fun introOutroLabel(mark: IntroOutroMark): String = when {
    mark.isEmpty -> "未标记"
    mark.introMs > 0L && mark.outroMs > 0L ->
        "${Format.duration(mark.introMs)} / ${Format.duration(mark.outroMs)}"
    mark.introMs > 0L -> "片头 ${Format.duration(mark.introMs)}"
    else -> "片尾 ${Format.duration(mark.outroMs)}"
}

@Composable
internal fun IntroOutroPanel(
    positionMs: Long,
    durationMs: Long,
    mark: IntroOutroMark,
    autoSkip: Boolean,
    onToggleAutoSkip: (Boolean) -> Unit,
    onMarkIntro: () -> Unit,
    onMarkOutro: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit
) {
    SheetTitle("片头片尾", subtitle = "按这一集记住标记")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("自动跳过", style = YoruType.RowTitle)
            Spacer(Modifier.height(3.dp))
            Text(
                "标了片头就从片头结束处开始播；播到片尾直接收尾。",
                style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
            )
        }
        Spacer(Modifier.width(14.dp))
        YoruSwitch(checked = autoSkip, onCheckedChange = onToggleAutoSkip)
    }
    Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    PanelRow(
        "01",
        "把当前 ${Format.duration(positionMs)} 标为片头",
        if (mark.introMs > 0L) "已标 ${Format.duration(mark.introMs)}" else "未标记",
        onMarkIntro
    )
    Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
    PanelRow(
        "02",
        "把当前 ${Format.duration(positionMs)} 标为片尾",
        if (mark.outroMs > 0L) "已标 ${Format.duration(mark.outroMs)}" else "未标记",
        onMarkOutro
    )
    if (!mark.isEmpty && durationMs > 0L) {
        Spacer(Modifier.height(10.dp))
        val parts = buildList {
            if (mark.introMs > 0L) add("片头 ${Format.duration(mark.introMs)}")
            if (mark.outroMs > 0L) {
                add("片尾 ${Format.duration((durationMs - mark.outroMs).coerceAtLeast(0L))}")
            }
        }
        Text(
            "片长 ${Format.duration(durationMs)}，跳过${parts.joinToString("、")}。",
            style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
        )
    }
    if (!mark.isEmpty) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction("清除标记", onClear, color = Noir.Danger)
        }
    }
}

/** 带 +/- 与复位的数值行，字幕延迟这类微调用它。 */
@Composable
internal fun StepperRow(
    label: String,
    value: String,
    hint: String,
    showReset: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = YoruType.RowTitle)
            Spacer(Modifier.height(3.dp))
            Text(
                hint,
                style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
            )
        }
        Spacer(Modifier.width(12.dp))
        StepButton("−", onMinus)
        Text(
            value,
            style = YoruType.T2.copy(fontFamily = FontFamily.Monospace, color = Noir.Champagne),
            modifier = Modifier.padding(horizontal = 10.dp),
            textAlign = TextAlign.Center
        )
        StepButton("+", onPlus)
        if (showReset) {
            Spacer(Modifier.width(10.dp))
            TextAction("复位", onReset, color = Noir.Bone40)
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
            .clickNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = YoruType.T4.copy(fontFamily = FontFamily.Monospace, color = Noir.Bone72))
    }
}

private fun hdrColorPanelSummary(mode: HdrColorMode, state: HdrState): String {
    if (state == HdrState.PENDING) return mode.label
    return "${mode.label} · ${HdrRules.stateLabel(state)}"
}

@Composable
internal fun HdrColorPanel(
    current: HdrColorMode,
    hdrKind: HdrKind,
    hdrState: HdrState,
    onSelect: (HdrColorMode) -> Unit,
    onBack: () -> Unit
) {
    val sub = if (hdrKind.isHdr) {
        "${HdrRules.badge(hdrKind)} · ${HdrRules.stateLabel(hdrState)}"
    } else {
        "当前未检测到原生 HDR 标签"
    }
    SheetTitle("HDR 色彩", subtitle = sub, onBack = onBack)
    HdrColorMode.entries.forEachIndexed { idx, mode ->
        SheetOption(
            label = mode.label,
            supporting = mode.hint,
            selected = mode == current,
            index = "0${idx + 1}",
            onClick = { onSelect(mode) }
        )
    }
}
