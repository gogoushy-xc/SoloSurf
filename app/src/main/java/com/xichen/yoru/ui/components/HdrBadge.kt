package com.xichen.yoru.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xichen.yoru.ui.theme.LocalSkin
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.HdrBadgeTone
import com.xichen.yoru.util.HdrKind
import com.xichen.yoru.util.HdrRules
import com.xichen.yoru.util.HdrState

/** HDR 角标宿主材质：SHELL 适配浅色瓷白/暗房石墨外壳；STAGE 恒定暗房半透玻璃。 */
enum class HdrBadgeSurface {
    SHELL,
    STAGE
}

/** HDR 角标密度：REGULAR 完整状态；COMPACT 精简辅助态；MICRO 仅指示点与格式名。 */
enum class HdrBadgeDensity {
    REGULAR,
    COMPACT,
    MICRO
}

private val StageGlassBackground = Color(0xB809090B)
private val StageGlassBorder = Color.White.copy(alpha = 0.20f)
private val StagePrimaryText = Color.White
private val StageSecondaryText = Color.White.copy(alpha = 0.78f)
private val StageDividerText = Color.White.copy(alpha = 0.36f)
private val StageMutedDot = Color.White.copy(alpha = 0.45f)

/**
 * 全局唯一的 HDR 硬件感指示胶囊。
 *
 * 首页续看、文件浏览、播放器顶栏、Feed 视频流与小窗五处共用：
 * - 外壳态（SHELL）采用克制的细描边胶囊，与瓷白/石墨卡片融为一体；
 * - 舞台态（STAGE）恒定 #09090B 暗房玻璃底配 0.5dp 白色光学描边，杜绝浅色外壳下浮窗白块刺眼；
 * - 通过 5dp 语义指示点表达激活/映射/降级，正常真 HDR 输出时不再拼冗长后缀。
 */
@Composable
fun HdrBadge(
    kind: HdrKind,
    modifier: Modifier = Modifier,
    state: HdrState? = null,
    compact: Boolean = false,
    surface: HdrBadgeSurface = HdrBadgeSurface.SHELL,
    density: HdrBadgeDensity = if (compact) HdrBadgeDensity.COMPACT else HdrBadgeDensity.REGULAR,
    shortLabel: Boolean = false
) {
    if (!kind.isHdr) return
    val skin = LocalSkin.current
    val tone = HdrRules.badgeTone(state)
    val shape = RoundedCornerShape(50)

    val bgColor = when (surface) {
        HdrBadgeSurface.SHELL -> Noir.SurfaceRaised
        HdrBadgeSurface.STAGE -> StageGlassBackground
    }
    val borderColor = when (surface) {
        HdrBadgeSurface.SHELL -> when (tone) {
            HdrBadgeTone.DEGRADED -> Noir.Danger.copy(alpha = 0.38f)
            else -> Noir.HairlineStrong
        }
        HdrBadgeSurface.STAGE -> when (tone) {
            HdrBadgeTone.DEGRADED -> skin.sealStage.copy(alpha = 0.48f)
            else -> StageGlassBorder
        }
    }
    val dotColor = when (surface) {
        HdrBadgeSurface.SHELL -> when (tone) {
            HdrBadgeTone.ACTIVE -> Noir.Champagne
            HdrBadgeTone.MUTED -> Noir.Bone40
            HdrBadgeTone.DEGRADED -> Noir.Danger
        }
        HdrBadgeSurface.STAGE -> when (tone) {
            HdrBadgeTone.ACTIVE -> skin.accentStage
            HdrBadgeTone.MUTED -> StageMutedDot
            HdrBadgeTone.DEGRADED -> skin.sealStage
        }
    }
    val primaryColor = when (surface) {
        HdrBadgeSurface.SHELL -> Noir.Bone
        HdrBadgeSurface.STAGE -> StagePrimaryText
    }
    val secondaryColor = when (surface) {
        HdrBadgeSurface.SHELL -> if (tone == HdrBadgeTone.DEGRADED) Noir.Danger else Noir.Bone56
        HdrBadgeSurface.STAGE -> if (tone == HdrBadgeTone.DEGRADED) skin.sealStage else StageSecondaryText
    }
    val dividerColor = when (surface) {
        HdrBadgeSurface.SHELL -> Noir.Bone26
        HdrBadgeSurface.STAGE -> StageDividerText
    }

    val stateSuffix: String? = when {
        state == null -> null
        density == HdrBadgeDensity.MICRO -> null
        density == HdrBadgeDensity.COMPACT -> HdrRules.compactStateLabel(state)
        else -> HdrRules.stateLabel(state)
    }

    val horizontalPad = when (density) {
        HdrBadgeDensity.REGULAR -> 8.dp
        HdrBadgeDensity.COMPACT -> 7.dp
        HdrBadgeDensity.MICRO -> 6.dp
    }
    val verticalPad = when (density) {
        HdrBadgeDensity.REGULAR -> 3.dp
        HdrBadgeDensity.COMPACT -> 2.5.dp
        HdrBadgeDensity.MICRO -> 2.dp
    }
    val dotSize = if (density == HdrBadgeDensity.MICRO) 4.5.dp else 5.dp

    Row(
        modifier
            .clip(shape)
            .background(bgColor)
            .border(Rhythm.Hairline, borderColor, shape)
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = if (shortLabel) HdrRules.microBadge(kind) else HdrRules.badge(kind),
            style = YoruType.T1.copy(
                fontWeight = FontWeight.Medium,
                color = primaryColor
            ),
            maxLines = 1
        )
        if (stateSuffix != null) {
            Text(
                text = "·",
                style = YoruType.T1.copy(color = dividerColor),
                maxLines = 1
            )
            Text(
                text = stateSuffix,
                style = YoruType.T1.copy(color = secondaryColor),
                maxLines = 1
            )
        }
    }
}
