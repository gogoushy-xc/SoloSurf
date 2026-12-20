package com.xichen.yoru.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.IntroOutroRules
import com.xichen.yoru.data.SkipKind

/**
 * 片头片尾自动跳过。Feed 与全屏播放器共用同一份判定与记账。
 *
 * 每个条目单独记"这一集已经跳过没有"：用户倒回去重看片头时不该再被弹走。
 * 拖动进度条期间不介入，避免和用户抢落点。
 */
@Composable
fun IntroOutroSkip(
    player: Player?,
    mediaUri: String?,
    positionMs: Long,
    durationMs: Long,
    seeking: Boolean,
    onSkipped: (SkipKind, Long) -> Unit = { _, _ -> }
) {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    var skippedIntro by remember(mediaUri) { mutableStateOf(false) }
    var skippedOutro by remember(mediaUri) { mutableStateOf(false) }

    LaunchedEffect(positionMs, mediaUri, seeking, settings.skipIntroOutro) {
        if (player == null || mediaUri == null || !settings.skipIntroOutro || seeking) {
            return@LaunchedEffect
        }
        if (skippedIntro && skippedOutro) return@LaunchedEffect
        val mark = Yoru.introOutro.get(mediaUri)
        if (mark.isEmpty) return@LaunchedEffect
        val decision = IntroOutroRules.nextSkip(
            positionMs = positionMs,
            durationMs = durationMs,
            mark = mark,
            enabled = true,
            seeking = false,
            skippedIntro = skippedIntro,
            skippedOutro = skippedOutro
        ) ?: return@LaunchedEffect
        when (decision.kind) {
            SkipKind.INTRO -> skippedIntro = true
            SkipKind.OUTRO -> skippedOutro = true
        }
        player.seekTo(decision.targetMs)
        onSkipped(decision.kind, decision.targetMs)
    }
}
