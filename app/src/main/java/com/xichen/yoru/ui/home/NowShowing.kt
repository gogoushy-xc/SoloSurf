package com.xichen.yoru.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.CircleIconButton
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.HdrBadge
import com.xichen.yoru.ui.components.HdrBadgeDensity
import com.xichen.yoru.ui.components.HdrBadgeSurface
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.HdrRules

/**
 * 首页「继续观看」器材式续看卡：
 * 整卡可点直接续播；刻度尺支持左右轻拖微调起播点；右上角 ⋯ 提供从头播放与移出续看。
 */
@Composable
internal fun NowShowingCard(
    record: ResumeRecord,
    onOpen: (ResumeRecord) -> Unit,
    onRestart: ((ResumeRecord) -> Unit)? = null,
    onRemove: ((ResumeRecord) -> Unit)? = null
) {
    val dur = record.durationMs.coerceAtLeast(1L)
    var previewPos by remember(record.mediaUri, record.positionMs) { mutableLongStateOf(record.positionMs) }
    var menuVisible by remember { mutableStateOf(false) }
    val progress = (previewPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val pct = (progress * 100f).toInt()
    val hdr = remember(record.fileName) { HdrRules.fromName(record.fileName) }
    val shape = RoundedCornerShape(Rhythm.CornerMedium)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Noir.Surface)
            .border(Rhythm.Hairline, Noir.HairlineStrong, shape)
            .clickNoRipple { onOpen(record.copy(positionMs = previewPos)) }
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (record.sourceType == SourceType.SMB) "NAS" else "本机",
                    style = YoruType.T1.copy(color = Noir.Bone56)
                )
                if (hdr.isHdr) {
                    HdrBadge(
                        kind = hdr,
                        surface = HdrBadgeSurface.SHELL,
                        density = HdrBadgeDensity.COMPACT
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("$pct%", style = YoruType.Time.copy(color = Noir.Bone56))
                if (onRestart != null || onRemove != null) {
                    CircleIconButton(
                        icon = Icons.Outlined.MoreHoriz,
                        contentDescription = "更多操作",
                        onClick = { menuVisible = true },
                        size = 28.dp,
                        iconSize = 16.dp,
                        tint = Noir.Bone56
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            record.fileName,
            style = YoruType.T5.copy(fontWeight = FontWeight.Medium, color = Noir.Bone),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(Format.duration(previewPos), style = YoruType.Time.copy(color = Noir.Bone))
            Text("左右拨刻度微调起播", style = YoruType.T1.copy(color = Noir.Bone40))
            Text(Format.duration(record.durationMs), style = YoruType.Time.copy(color = Noir.Bone40))
        }

        Spacer(Modifier.height(8.dp))
        MechanicalRulerScrubber(
            fraction = progress,
            onFractionChange = { f -> previewPos = (f * dur).toLong().coerceIn(0L, dur) }
        )

        Spacer(Modifier.height(14.dp))
        Pressable(
            onClick = { onOpen(record.copy(positionMs = previewPos)) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Rhythm.CornerSmall))
                    .background(Noir.Champagne)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "继续全屏观看",
                    style = YoruType.T3.copy(
                        fontWeight = FontWeight.Medium,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                )
            }
        }
    }

    if (menuVisible) {
        YoruDialog(onDismiss = { menuVisible = false }) {
            Text(
                record.fileName,
                style = YoruType.T5.copy(fontWeight = FontWeight.Medium, color = Noir.Bone),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            Hairline()
            Spacer(Modifier.height(6.dp))
            if (onRestart != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickNoRipple {
                            menuVisible = false
                            onRestart(record.copy(positionMs = 0L))
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("从头播放", style = YoruType.T4.copy(color = Noir.Bone))
                }
            }
            if (onRemove != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickNoRipple {
                            menuVisible = false
                            onRemove(record)
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("移出首页续看", style = YoruType.T4.copy(color = Noir.Danger))
                }
            }
            Spacer(Modifier.height(6.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("取消", { menuVisible = false })
            }
        }
    }
}

/** 实体刻度尺滑块：底线 + 等距长短刻度 + 主题强调色播放头。 */
@Composable
private fun MechanicalRulerScrubber(
    fraction: Float,
    onFractionChange: (Float) -> Unit
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val tickColor = Noir.Bone26
    val majorTickColor = Noir.Bone40
    val trackColor = Noir.Bone14
    val accentColor = Noir.Champagne
    val latestChange by androidx.compose.runtime.rememberUpdatedState(onFractionChange)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    latestChange((down.position.x / widthPx).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        latestChange((change.position.x / widthPx).coerceIn(0f, 1f))
                        if (!change.pressed) break
                    }
                }
            }
    ) {
        val w = size.width
        val baseY = size.height - 6.dp.toPx()
        val ticks = 40
        for (i in 0..ticks) {
            val x = w * i / ticks
            val major = i % 5 == 0
            val h = if (major) 11.dp.toPx() else 6.dp.toPx()
            drawLine(
                color = if (major) majorTickColor else tickColor,
                start = Offset(x, baseY - h),
                end = Offset(x, baseY),
                strokeWidth = 1.dp.toPx()
            )
        }
        drawLine(
            color = trackColor,
            start = Offset(0f, baseY),
            end = Offset(w, baseY),
            strokeWidth = 1.5.dp.toPx()
        )
        val px = (w * fraction).coerceIn(0f, w)
        drawLine(
            color = accentColor,
            start = Offset(0f, baseY),
            end = Offset(px, baseY),
            strokeWidth = 2.dp.toPx()
        )
        val thumbW = 6.dp.toPx()
        val thumbH = 16.dp.toPx()
        drawRoundRect(
            color = accentColor,
            topLeft = Offset((px - thumbW / 2f).coerceIn(0f, w - thumbW), baseY - thumbH + 3.dp.toPx()),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}
