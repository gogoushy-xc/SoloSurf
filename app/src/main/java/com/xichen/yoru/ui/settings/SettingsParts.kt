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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class OptionSpec(
    val title: String,
    val options: List<String>,
    val selected: String,
    val onSelect: (String) -> Unit
)
@Composable
internal fun CategoryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Pressable(onClick = onClick, modifier = modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Noir.SurfaceRaised)
                    .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Noir.Bone56, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = YoruType.T5)
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = YoruType.BodySmall.copy(color = Noir.Bone40),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Noir.Bone26,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
internal fun SettingsLink(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickNoRipple { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = YoruType.RowTitle)
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                style = YoruType.BodySmall.copy(color = Noir.Bone40),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = Noir.Bone26,
            modifier = Modifier.size(16.dp)
        )
    }
}
@Composable
internal fun ReadOnlyRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = YoruType.RowTitle, modifier = Modifier.weight(1f))
        Text(value, style = YoruType.BodySmall.copy(color = Noir.Bone56))
    }
}

@Composable
internal fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(title, style = YoruType.Meta.copy(letterSpacing = 0.sp), color = Noir.Bone40)
            Spacer(Modifier.width(12.dp))
            Hairline(Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(Noir.Surface)
            .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
    ) {
        content()
    }
}

@Composable
internal fun RowDivider() {
    Hairline(Modifier.padding(horizontal = 16.dp), color = Noir.Hairline.copy(alpha = 0.6f))
}

@Composable
internal fun OptionSetting(
    title: String,
    value: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickNoRipple(enabled, onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = YoruType.RowTitle.copy(color = if (enabled) Noir.Bone else Noir.Bone40)
            )
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = YoruType.BodySmall.copy(color = if (enabled) Noir.Bone56 else Noir.Bone40),
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = if (enabled) Noir.Bone26 else Noir.Bone14,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun SwitchSetting(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = YoruType.RowTitle)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        YoruSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun NumberSetting(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    subtitle: String? = null,
    format: (Int) -> String = Int::toString,
    onChange: (Int) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = YoruType.RowTitle)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton("−", enabled = value > range.first) {
                onChange((value - step).coerceIn(range.first, range.last))
            }
            Text(
                format(value),
                style = YoruType.T2.copy(fontFamily = FontFamily.Monospace, color = Noir.Bone),
                modifier = Modifier.width(60.dp),
                textAlign = TextAlign.Center
            )
            StepButton("+", enabled = value < range.last) {
                onChange((value + step).coerceIn(range.first, range.last))
            }
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(Rhythm.Hairline, if (enabled) Noir.HairlineStrong else Noir.Hairline, CircleShape)
            .clickNoRipple(enabled, onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = YoruType.T4.copy(fontWeight = FontWeight.Medium, color = if (enabled) Noir.Bone56 else Noir.Bone14)
        )
    }
}
