package com.xichen.yoru.data

import android.content.Context
import androidx.core.content.edit

/** 一部片子的片头/片尾标记（毫秒）。0 表示没标。 */
data class IntroOutroMark(
    val introMs: Long = 0L,
    val outroMs: Long = 0L
) {
    val isEmpty: Boolean get() = introMs <= 0L && outroMs <= 0L
}

enum class SkipKind { INTRO, OUTRO }

data class SkipDecision(val targetMs: Long, val kind: SkipKind)

/**
 * 跳过片头片尾的判定。
 *
 * 规则单独拎出来是为了能单测：什么时候跳、跳到哪、跳几次，
 * 都不该等到真机上追一集剧才发现错。
 */
object IntroOutroRules {

    /** 片尾跳到片长前这点余量，留给你看清"演完了"。 */
    private const val END_MARGIN_MS = 1_000L

    /**
     * 返回这次该跳的位置；null 表示继续正常播放。
     *
     * @param seeking 用户正在拖进度条，此时不能抢他的落点
     * @param skippedIntro / skippedOutro 本集已经跳过一次；倒回去重看片头不该再被弹走
     */
    fun nextSkip(
        positionMs: Long,
        durationMs: Long,
        mark: IntroOutroMark,
        enabled: Boolean,
        seeking: Boolean,
        skippedIntro: Boolean,
        skippedOutro: Boolean
    ): SkipDecision? {
        if (!enabled || seeking || durationMs <= 0L || mark.isEmpty) return null

        val outro = mark.outroMs
        if (!skippedOutro && outro in 1 until durationMs && positionMs >= outro) {
            return SkipDecision((durationMs - END_MARGIN_MS).coerceAtLeast(outro), SkipKind.OUTRO)
        }

        val intro = mark.introMs
        if (!skippedIntro && intro in 1 until durationMs && positionMs < intro) {
            return SkipDecision(intro, SkipKind.INTRO)
        }
        return null
    }
}

/**
 * 片头片尾标记的存储：按媒体 uri 记，一集一份。
 * 只写应用自己的偏好文件，不碰 NAS。
 */
class IntroOutroStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_intro_outro", Context.MODE_PRIVATE)

    fun get(uri: String): IntroOutroMark = IntroOutroMark(
        introMs = prefs.getLong(introKey(uri), 0L),
        outroMs = prefs.getLong(outroKey(uri), 0L)
    )

    fun markIntro(uri: String, positionMs: Long): IntroOutroMark {
        write(introKey(uri), positionMs.coerceAtLeast(0L))
        return get(uri)
    }

    fun markOutro(uri: String, positionMs: Long): IntroOutroMark {
        write(outroKey(uri), positionMs.coerceAtLeast(0L))
        return get(uri)
    }

    fun clear(uri: String) {
        prefs.edit { remove(introKey(uri)); remove(outroKey(uri)) }
    }

    private fun write(key: String, value: Long) {
        prefs.edit { putLong(key, value) }
    }

    private fun introKey(uri: String) = "intro|$uri"
    private fun outroKey(uri: String) = "outro|$uri"
}
