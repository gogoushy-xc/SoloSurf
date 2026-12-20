package com.xichen.yoru.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.xichen.yoru.model.SkinId
import com.xichen.yoru.util.HdrColorMode

enum class AspectMode(val label: String) {
    AUTO("原始比例"),
    STRETCH("拉伸铺满"),
    R16_9("16:9"),
    R4_3("4:3"),
    CROP("裁剪填充")
}

enum class CompletionAction(val label: String) {
    LOOP("循环播放"),
    PAUSE("播放暂停"),
    NEXT("播放下一个")
}

enum class SubtitleColor(val label: String, val argb: Int) {
    WHITE("白色", 0xFFFFFFFF.toInt()),
    YELLOW("黄色", 0xFFFFE082.toInt())
}

enum class SubtitleBackground(val label: String, val argb: Int) {
    BLACK_50("黑色 (50%)", 0x80000000.toInt()),
    WHITE_50("白色 (50%)", 0x80FFFFFF.toInt()),
    YELLOW_50("黄色 (50%)", 0x80FFE082.toInt()),
    TRANSPARENT("透明", 0)
}

enum class SubtitleLanguage(val label: String) {
    AUTO("自动"), CHINESE("中文"), ENGLISH("English")
}

enum class ScreenOrientation(val label: String, val hint: String) {
    SYSTEM("跟随系统", "由系统的自动旋转开关决定"),
    PORTRAIT("竖屏", "所有页面锁定竖屏"),
    LANDSCAPE("横屏", "所有页面锁定横屏"),
    SENSOR("自动感应", "忽略系统旋转锁定，横竖屏都能跟随重力")
}

data class AppSettings(
    val aspectMode: AspectMode = AspectMode.AUTO,
    val lockAspect: Boolean = false,
    val feedFillWindow: Boolean = false,
    val completionAction: CompletionAction = CompletionAction.NEXT,
    val rememberPlayback: Boolean = true,
    val brightnessGesture: Boolean = true,
    val volumeGesture: Boolean = true,
    val longPressSpeed: Boolean = true,
    val longPressRate: Float = 2.0f,
    val autoHideSeconds: Int = 5,
    val orientation: ScreenOrientation = ScreenOrientation.SYSTEM,
    val skin: SkinId = SkinId.CYBERPUNK,
    /** 图片阅读模式：false 连页（上下滚），true 单页（左右翻 + 缩放旋转）。 */
    val readerPaged: Boolean = false,
    val subtitleLanguage: SubtitleLanguage = SubtitleLanguage.AUTO,
    val subtitleFontSize: Int = 22,
    val subtitleColor: SubtitleColor = SubtitleColor.WHITE,
    val subtitleBackground: SubtitleBackground = SubtitleBackground.BLACK_50,
    val subtitleBottom: Int = 30,
    val autoSubtitle: Boolean = true,
    /** 字幕延迟（毫秒）：正数让字幕晚出，负数提前。NAS rip 的字幕轨经常差半秒到两秒。 */
    val subtitleOffsetMs: Int = 0,
    /** 单击步进的时间跨度（秒），横拖 scrub 仍然是连续比例。 */
    val seekStepSeconds: Int = 15,
    val skipIntroOutro: Boolean = true,
    /** 小窗位置/尺寸记忆：关闭后每次进小窗都回默认右上位。 */
    val miniWindowMemory: Boolean = true,
    /** 漫画默认阅读方向：右开/左开/条漫。单本记忆覆盖全局默认。 */
    val comicDefaultDirection: ComicDirection = ComicDirection.RIGHT,
    val defaultHdrMode: HdrColorMode = HdrColorMode.AUTO,
    val showHdrBadge: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state

    val current: AppSettings get() = _state.value

    private fun load(): AppSettings = AppSettings(
        aspectMode = enumOrDefault(prefs.getString("aspect", null), AspectMode.AUTO),
        lockAspect = prefs.getBoolean("lock_aspect", false),
        feedFillWindow = prefs.getBoolean("feed_fill_window", false),
        completionAction = enumOrDefault(prefs.getString("completion", null), CompletionAction.NEXT),
        rememberPlayback = prefs.getBoolean("remember_playback", true),
        brightnessGesture = prefs.getBoolean("gesture_brightness", true),
        volumeGesture = prefs.getBoolean("gesture_volume", true),
        longPressSpeed = prefs.getBoolean("long_press_speed", true),
        longPressRate = if (prefs.getFloat("long_press_rate", 2f) >= 2.5f) 3f else 2f,
        autoHideSeconds = prefs.getInt("auto_hide", 5).coerceIn(3, 10),
        orientation = enumOrDefault(prefs.getString("orientation", null), ScreenOrientation.SYSTEM),
        skin = enumOrDefault(prefs.getString("skin", null), SkinId.CYBERPUNK),
        readerPaged = prefs.getBoolean("reader_paged", false),
        subtitleLanguage = enumOrDefault(prefs.getString("sub_lang", null), SubtitleLanguage.AUTO),
        subtitleFontSize = prefs.getInt("sub_size", 22).coerceIn(16, 100),
        subtitleColor = enumOrDefault(prefs.getString("sub_color", null), SubtitleColor.WHITE),
        subtitleBackground = enumOrDefault(prefs.getString("sub_bg", null), SubtitleBackground.BLACK_50),
        subtitleBottom = prefs.getInt("sub_bottom", 30).coerceIn(-100, 200),
        autoSubtitle = prefs.getBoolean("sub_auto", true),
        subtitleOffsetMs = prefs.getInt("sub_offset_ms", 0).coerceIn(-30_000, 30_000),
        seekStepSeconds = prefs.getInt("seek_step", 15).let { if (it in intArrayOf(5, 10, 15, 30)) it else 15 },
        skipIntroOutro = prefs.getBoolean("skip_intro_outro", true),
        miniWindowMemory = prefs.getBoolean("mini_window_memory", true),
        comicDefaultDirection = enumOrDefault(prefs.getString("comic_default_direction", null), ComicDirection.RIGHT),
        defaultHdrMode = enumOrDefault(prefs.getString("default_hdr_mode", null), HdrColorMode.AUTO),
        showHdrBadge = prefs.getBoolean("show_hdr_badge", true),
    )

    private val lock = Any()

    fun update(transform: (AppSettings) -> AppSettings) = synchronized(lock) {
        val next = transform(_state.value)
        prefs.edit()
            .putString("aspect", next.aspectMode.name)
            .putBoolean("lock_aspect", next.lockAspect)
            .putBoolean("feed_fill_window", next.feedFillWindow)
            .putString("completion", next.completionAction.name)
            .putBoolean("remember_playback", next.rememberPlayback)
            .putBoolean("gesture_brightness", next.brightnessGesture)
            .putBoolean("gesture_volume", next.volumeGesture)
            .putBoolean("long_press_speed", next.longPressSpeed)
            .putFloat("long_press_rate", next.longPressRate)
            .putInt("auto_hide", next.autoHideSeconds)
            .putString("orientation", next.orientation.name)
            .putString("skin", next.skin.name)
            .putBoolean("reader_paged", next.readerPaged)
            .putString("sub_lang", next.subtitleLanguage.name)
            .putInt("sub_size", next.subtitleFontSize)
            .putString("sub_color", next.subtitleColor.name)
            .putString("sub_bg", next.subtitleBackground.name)
            .putInt("sub_bottom", next.subtitleBottom)
            .putBoolean("sub_auto", next.autoSubtitle)
            .putInt("sub_offset_ms", next.subtitleOffsetMs)
            .putInt("seek_step", next.seekStepSeconds)
            .putBoolean("skip_intro_outro", next.skipIntroOutro)
            .putBoolean("mini_window_memory", next.miniWindowMemory)
            .putString("comic_default_direction", next.comicDefaultDirection.name)
            .putString("default_hdr_mode", next.defaultHdrMode.name)
            .putBoolean("show_hdr_badge", next.showHdrBadge)
            .apply()
        _state.value = next
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, fallback: T): T {
        if (value == null) return fallback
        return runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
    }
}
