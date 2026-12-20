package com.xichen.yoru.ui.settings

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.components.ScreenHeader
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.BuildConfig
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.AspectMode
import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.data.CompletionAction
import com.xichen.yoru.data.ScreenOrientation
import com.xichen.yoru.data.StorageAccess
import com.xichen.yoru.data.Thumbnails
import com.xichen.yoru.player.DecoderKernel
import com.xichen.yoru.player.SmbMediaCache
import com.xichen.yoru.util.Format
import com.xichen.yoru.data.SubtitleBackground
import com.xichen.yoru.data.SubtitleColor
import com.xichen.yoru.data.SubtitleLanguage
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.SkinId
import com.xichen.yoru.ui.components.BackButton
import com.xichen.yoru.ui.components.Eyebrow
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.SheetOption
import com.xichen.yoru.ui.components.SheetTitle
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.YoruSheet
import com.xichen.yoru.ui.components.YoruSwitch
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.SettingsPageKey
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.HdrColorMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun PlaybackSettings(vm: YoruViewModel) {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<OptionSpec?>(null) }

    SettingsGroup("画面") {
        OptionSetting(
            title = "全局画面比例",
            value = settings.aspectMode.label
        ) {
            sheet = OptionSpec(
                title = "全局画面比例",
                options = AspectMode.entries.map { it.label },
                selected = settings.aspectMode.label
            ) { label ->
                val mode = AspectMode.entries.first { it.label == label }
                Yoru.settings.update { it.copy(aspectMode = mode) }
                sheet = null
            }
        }
        RowDivider()
        SwitchSetting(
            title = "锁定视频比例",
            subtitle = "所有文件都使用上面的全局比例",
            checked = settings.lockAspect,
            onChange = { on -> Yoru.settings.update { it.copy(lockAspect = on) } }
        )
        RowDivider()
        OptionSetting(
            title = "屏幕方向",
            subtitle = "整个 App 的横竖屏，选「横屏」或「自动感应」即可横屏使用",
            value = settings.orientation.label
        ) {
            sheet = OptionSpec(
                title = "屏幕方向",
                options = ScreenOrientation.entries.map { it.label },
                selected = settings.orientation.label
            ) { label ->
                val mode = ScreenOrientation.entries.first { it.label == label }
                Yoru.settings.update { it.copy(orientation = mode) }
                sheet = null
            }
        }
        RowDivider()
        OptionSetting(
            title = "默认 HDR 色彩",
            subtitle = "播放页内可针对单个视频临时切换",
            value = settings.defaultHdrMode.label
        ) {
            sheet = OptionSpec(
                title = "默认 HDR 色彩",
                options = HdrColorMode.entries.map { it.label },
                selected = settings.defaultHdrMode.label
            ) { label ->
                val mode = HdrColorMode.entries.first { it.label == label }
                Yoru.settings.update { it.copy(defaultHdrMode = mode) }
                sheet = null
            }
        }
        RowDivider()
        SwitchSetting(
            title = "显示 HDR 状态角标",
            subtitle = "开播短暂提示 3 秒，呼出控制栏时同步显示",
            checked = settings.showHdrBadge,
            onChange = { on -> Yoru.settings.update { it.copy(showHdrBadge = on) } }
        )

    }

    Spacer(Modifier.height(22.dp))
    SettingsGroup("漫画") {
        OptionSetting(
            title = "漫画默认方向",
            subtitle = "右开从右往左读，左开相反，条漫无缝竖排；单本记忆会覆盖这个默认",
            value = settings.comicDefaultDirection.label
        ) {
            sheet = OptionSpec(
                title = "漫画默认方向",
                options = ComicDirection.entries.map { it.label },
                selected = settings.comicDefaultDirection.label
            ) { label ->
                val mode = ComicDirection.entries.first { it.label == label }
                Yoru.settings.update { it.copy(comicDefaultDirection = mode) }
                sheet = null
            }
        }
    }

    Spacer(Modifier.height(22.dp))
    SettingsGroup("播放行为") {
        OptionSetting(
            title = "播放完成动作",
            value = settings.completionAction.label
        ) {
            sheet = OptionSpec(
                title = "播放完成动作",
                options = CompletionAction.entries.map { it.label },
                selected = settings.completionAction.label
            ) { label ->
                Yoru.settings.update { it.copy(completionAction = CompletionAction.entries.first { it.label == label }) }
                sheet = null
            }
        }
        RowDivider()
        SwitchSetting(
            title = "记住播放偏好",
            subtitle = "按文件记住音轨、字幕轨、倍速与比例",
            checked = settings.rememberPlayback,
            onChange = { on -> Yoru.settings.update { it.copy(rememberPlayback = on) } }
        )
        RowDivider()
        OptionSetting(
            title = "快进快退步长",
            value = "${settings.seekStepSeconds} 秒",
            subtitle = "播放器底栏 ± 按钮一次跳过的时间"
        ) {
            sheet = OptionSpec(
                title = "快进快退步长",
                options = listOf(5, 10, 15, 30).map { "$it 秒" },
                selected = "${settings.seekStepSeconds} 秒"
            ) { label ->
                val seconds = label.filter { it.isDigit() }.toIntOrNull() ?: 15
                Yoru.settings.update { it.copy(seekStepSeconds = seconds) }
                sheet = null
            }
        }
        RowDivider()
        SwitchSetting(
            title = "自动跳过片头片尾",
            subtitle = "在播放器里标好片头片尾后，这一集之后自动跳过",
            checked = settings.skipIntroOutro,
            onChange = { on -> Yoru.settings.update { it.copy(skipIntroOutro = on) } }
        )
    }

    Spacer(Modifier.height(22.dp))
    SettingsGroup("触屏手势") {
        SwitchSetting(
            title = "左侧上下滑调节亮度",
            checked = settings.brightnessGesture,
            onChange = { on -> Yoru.settings.update { it.copy(brightnessGesture = on) } }
        )
        RowDivider()
        SwitchSetting(
            title = "右侧上下滑调节音量",
            checked = settings.volumeGesture,
            onChange = { on -> Yoru.settings.update { it.copy(volumeGesture = on) } }
        )
        RowDivider()
        SwitchSetting(
            title = "长按侧边倍速播放",
            subtitle = "长按左右两侧临时加速，松手恢复原倍速",
            checked = settings.longPressSpeed,
            onChange = { on -> Yoru.settings.update { it.copy(longPressSpeed = on) } }
        )
        RowDivider()
        OptionSetting(
            title = "长按时的倍速",
            value = String.format(Locale.US, "%.1fx", settings.longPressRate),
            enabled = settings.longPressSpeed
        ) {
            sheet = OptionSpec(
                title = "长按时的倍速",
                options = listOf("2.0x", "3.0x"),
                selected = String.format(Locale.US, "%.1fx", settings.longPressRate)
            ) { label ->
                Yoru.settings.update { it.copy(longPressRate = if (label.startsWith("3")) 3f else 2f) }
                sheet = null
            }
        }
        RowDivider()
        OptionSetting(
            title = "控制栏自动隐藏",
            value = "${settings.autoHideSeconds} 秒",
            subtitle = "播放中无操作后自动收起控制栏（暂停时不收起）"
        ) {
            sheet = OptionSpec(
                title = "控制栏自动隐藏",
                options = listOf("3 秒", "5 秒", "8 秒", "10 秒"),
                selected = "${settings.autoHideSeconds} 秒"
            ) { label ->
                val seconds = label.filter { it.isDigit() }.toIntOrNull() ?: 5
                Yoru.settings.update { it.copy(autoHideSeconds = seconds) }
                sheet = null
            }
        }
    }

    sheet?.let { spec ->
        YoruSheet(visible = true, onDismiss = { sheet = null }, dialog = true) {
            SheetTitle(spec.title)
            spec.options.forEach { option ->
                SheetOption(
                    label = option,
                    selected = option == spec.selected,
                    onClick = { spec.onSelect(option) }
                )
                Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
internal fun SubtitleSettings() {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<OptionSpec?>(null) }

    SettingsGroup("字幕") {
        SwitchSetting(
            title = "自动加载同名字幕",
            subtitle = "播放时自动扫描视频所在目录并加载同名字幕",
            checked = settings.autoSubtitle,
            onChange = { on -> Yoru.settings.update { it.copy(autoSubtitle = on) } }
        )
        RowDivider()
        OptionSetting(
            title = "字幕首选语言",
            value = settings.subtitleLanguage.label
        ) {
            sheet = OptionSpec(
                title = "字幕首选语言",
                options = SubtitleLanguage.entries.map { it.label },
                selected = settings.subtitleLanguage.label
            ) { label ->
                Yoru.settings.update {
                    it.copy(subtitleLanguage = SubtitleLanguage.entries.first { lang -> lang.label == label })
                }
                sheet = null
            }
        }
        RowDivider()
        NumberSetting(
            title = "字体大小",
            value = settings.subtitleFontSize,
            range = 16..100,
            step = 2,
            onChange = { value -> Yoru.settings.update { it.copy(subtitleFontSize = value) } }
        )
        RowDivider()
        OptionSetting(
            title = "字体颜色",
            value = settings.subtitleColor.label
        ) {
            sheet = OptionSpec(
                title = "字体颜色",
                options = SubtitleColor.entries.map { it.label },
                selected = settings.subtitleColor.label
            ) { label ->
                Yoru.settings.update {
                    it.copy(subtitleColor = SubtitleColor.entries.first { c -> c.label == label })
                }
                sheet = null
            }
        }
        RowDivider()
        OptionSetting(
            title = "背景颜色",
            value = settings.subtitleBackground.label
        ) {
            sheet = OptionSpec(
                title = "背景颜色",
                options = SubtitleBackground.entries.map { it.label },
                selected = settings.subtitleBackground.label
            ) { label ->
                Yoru.settings.update {
                    it.copy(subtitleBackground = SubtitleBackground.entries.first { b -> b.label == label })
                }
                sheet = null
            }
        }
        RowDivider()
        NumberSetting(
            title = "字幕延迟",
            subtitle = "正数让字幕晚出，负数提前。NAS 压制的字幕轨常差半秒到两秒",
            value = settings.subtitleOffsetMs,
            range = -30_000..30_000,
            step = 500,
            format = Format::subtitleOffset,
            onChange = { value -> Yoru.settings.update { it.copy(subtitleOffsetMs = value) } }
        )
        RowDivider()
        NumberSetting(
            title = "距离底部位置",
            subtitle = "负值向下，正值向上",
            value = settings.subtitleBottom,
            range = -100..200,
            step = 10,
            onChange = { value -> Yoru.settings.update { it.copy(subtitleBottom = value) } }
        )
    }

    Spacer(Modifier.height(16.dp))
    Text(
        "字号、颜色与位置会立即作用于播放中的文本字幕；PGS 等图形字幕由播放内核绘制，不受这些设置影响。",
        style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
    )

    sheet?.let { spec ->
        YoruSheet(visible = true, onDismiss = { sheet = null }, dialog = true) {
            SheetTitle(spec.title)
            spec.options.forEach { option ->
                SheetOption(
                    label = option,
                    selected = option == spec.selected,
                    onClick = { spec.onSelect(option) }
                )
                Hairline(color = Noir.Hairline.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
internal fun StorageSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh++
    }
    val hasAccess = remember(refresh) { StorageAccess.hasAllFiles(context) }

    SettingsGroup("存储相关权限") {
        Row(
            Modifier
                .fillMaxWidth()
                .clickNoRipple {
                    launcher.launch(StorageAccess.requestIntent(context))
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("所有文件访问权限（推荐）", style = YoruType.RowTitle)
                Spacer(Modifier.height(3.dp))
                Text(
                    "允许独映读取设备上的视频、图片与字幕文件；Android 11+ 浏览本机目录需要它。",
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                if (hasAccess) "已授权" else "未授权",
                style = YoruType.BodySmall.copy(color = if (hasAccess) Noir.Champagne else Noir.Danger)
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Noir.Bone26,
                modifier = Modifier.size(16.dp)
            )
        }
    }

    Spacer(Modifier.height(22.dp))
    CacheStorageGroup()
    Spacer(Modifier.height(22.dp))
    SettingsGroup("数据库管理") {
        Row(
            Modifier
                .fillMaxWidth()
                .clickNoRipple { confirmClear = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("清空播放历史", style = YoruType.RowTitle)
                Spacer(Modifier.height(3.dp))
                Text(
                    "确定要清空全部播放记录与播放进度吗？此操作不可恢复。",
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
        }
    }

    if (confirmClear) {
        YoruDialog(onDismiss = { confirmClear = false }) {
            Text("清空播放历史？", style = YoruType.T7)
            Spacer(Modifier.height(10.dp))
            Text(
                "播放记录、续播进度都会被删除，漫画页码不受影响。",
                style = YoruType.Body.copy(color = Noir.Bone56)
            )
            Spacer(Modifier.height(22.dp))
            Hairline()
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("取消", { confirmClear = false })
                Spacer(Modifier.width(26.dp))
                TextAction("清空", {
                    Yoru.history.clear()
                    confirmClear = false
                    YoruMessenger.show("播放历史已清空")
                }, color = Noir.Danger)
            }
        }
    }
}

@Composable
private fun CacheStorageGroup() {
    var usage by remember { mutableStateOf(CacheUsage.ZERO) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { usage = readCacheUsage() }

    SettingsGroup("本地缓存") {
        Row(
            Modifier
                .fillMaxWidth()
                .clickNoRipple { if (!busy) confirm = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("清理缓存", style = YoruType.RowTitle)
                Spacer(Modifier.height(3.dp))
                Text(
                    "封面 ${Format.sizeOrZero(usage.thumbs)} · NAS 图片 ${Format.sizeOrZero(usage.images)} · " +
                        "漫画 ${Format.sizeOrZero(usage.comics)} · 播放预取 ${Format.sizeOrZero(usage.stream)}；" +
                        "只删本机副本，NAS 上的文件不受影响。",
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                if (busy) "清理中" else Format.sizeOrZero(usage.total),
                style = YoruType.BodySmall.copy(color = Noir.Bone56)
            )
        }
    }

    if (confirm) {
        YoruDialog(onDismiss = { confirm = false }) {
            Text("清理本地缓存？", style = YoruType.T7)
            Spacer(Modifier.height(10.dp))
            Text(
                "共 ${Format.sizeOrZero(usage.total)}。封面、NAS 图片副本与播放预取都会删掉，" +
                    "下次浏览时按需重新生成；正在播放时预取缓存可能暂时无法释放，那一部分会保留。",
                style = YoruType.Body.copy(color = Noir.Bone56)
            )
            Spacer(Modifier.height(22.dp))
            Hairline()
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("取消", { confirm = false })
                Spacer(Modifier.width(26.dp))
                TextAction("清理", {
                    confirm = false
                    busy = true
                    scope.launch {
                        val streamCleared = clearLocalCaches()
                        usage = readCacheUsage()
                        busy = false
                        YoruMessenger.show(
                            if (streamCleared) "缓存已清理" else "封面与图片已清理，播放预取稍后再试"
                        )
                    }
                }, color = Noir.Danger)
            }
        }
    }
}

private data class CacheUsage(
    val thumbs: Long,
    val images: Long,
    val comics: Long,
    val stream: Long
) {
    val total: Long get() = thumbs + images + comics + stream

    companion object {
        val ZERO = CacheUsage(0L, 0L, 0L, 0L)
    }
}

private suspend fun readCacheUsage(): CacheUsage = withContext(Dispatchers.IO) {
    CacheUsage(
        thumbs = Thumbnails.usage(),
        images = Yoru.imageCache.usage(),
        comics = Yoru.comicCache.usage(),
        stream = SmbMediaCache.usage()
    )
}

/** 只清应用缓存目录；返回值是流缓存是否真的释放并清空。 */
private suspend fun clearLocalCaches(): Boolean = withContext(Dispatchers.IO) {
    Thumbnails.clear()
    Yoru.imageCache.clear()
    Yoru.comicCache.clear()
    SmbMediaCache.clear()
}

@Composable
internal fun AboutSettings() {
    SettingsGroup {
        ReadOnlyRow("版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        RowDivider()
        ReadOnlyRow("解码内核", DecoderKernel.describe())
        RowDivider()
        ReadOnlyRow("FFmpeg 补充轨道", DecoderKernel.extraFormats())
        RowDivider()
        ReadOnlyRow("作者", "xichen")
    }
    Spacer(Modifier.height(22.dp))
    Text("独映 · SoloSurf", style = YoruType.T6)
    Spacer(Modifier.height(6.dp))
    Text(
        "这是我独享的 moment",
        style = YoruType.RowTitle.copy(lineHeight = 20.sp, color = Noir.Champagne)
    )
    Spacer(Modifier.height(10.dp))
    Text(
        "只属于你的 NAS 媒体流。视频上滑即播，漫画连页阅读，不搬家、不转码。",
        style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
    )
    Spacer(Modifier.height(18.dp))
    Text(
        "免责声明：本软件仅供学习交流使用，不提供任何媒体资源。",
        style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
    )
    Spacer(Modifier.height(10.dp))
    Text(
        "Copyright © 2026 xichen. All Rights Reserved.",
        style = YoruType.BodySmall.copy(color = Noir.Bone40)
    )
}
