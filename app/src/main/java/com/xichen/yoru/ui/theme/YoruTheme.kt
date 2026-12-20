package com.xichen.yoru.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.xichen.yoru.model.SkinId
import com.xichen.yoru.ui.nav.findActivity

private val YoruShapes = Shapes(
    extraSmall = RoundedCornerShape(Rhythm.CornerSmall),
    small = RoundedCornerShape(Rhythm.CornerSmall),
    medium = RoundedCornerShape(Rhythm.CornerMedium),
    large = RoundedCornerShape(Rhythm.CornerMedium),
    extraLarge = RoundedCornerShape(Rhythm.CornerLarge)
)

/**
 * 皮肤入口：状态栏与导航栏图标极性随当前壳层底色同步切换。
 */
@Composable
fun YoruTheme(skin: SkinId = SkinId.CYBERPUNK, content: @Composable () -> Unit) {
    val palette = skin.palette()
    val onAccent = palette.onAccent
    val outlineColor = palette.hairline ?: palette.ink.copy(alpha = palette.hairlineStrongAlpha)
    val outlineVariantColor = palette.hairline ?: palette.ink.copy(alpha = palette.hairlineAlpha)
    val colors = if (palette.dark) {
        darkColorScheme(
            primary = palette.accent, onPrimary = onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.20f), onPrimaryContainer = palette.ink,
            secondary = palette.muted, onSecondary = palette.black,
            secondaryContainer = palette.surfaceRaised, onSecondaryContainer = palette.ink,
            tertiary = palette.ambient,
            background = palette.black, onBackground = palette.ink,
            surface = palette.surface, onSurface = palette.ink,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.muted,
            outline = outlineColor,
            outlineVariant = outlineVariantColor,
            error = palette.danger, onError = onAccent,
            scrim = palette.black.copy(alpha = 0.72f)
        )
    } else {
        lightColorScheme(
            primary = palette.accent, onPrimary = onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.12f), onPrimaryContainer = palette.ink,
            secondary = palette.muted, onSecondary = palette.surface,
            secondaryContainer = palette.surfaceRaised, onSecondaryContainer = palette.ink,
            tertiary = palette.ambient,
            background = palette.black, onBackground = palette.ink,
            surface = palette.surface, onSurface = palette.ink,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.muted,
            outline = outlineColor,
            outlineVariant = outlineVariantColor,
            error = palette.danger, onError = onAccent,
            scrim = Color.Black.copy(alpha = 0.40f)
        )
    }

    val view = LocalView.current
    val activity = view.context.findActivity()
    SideEffect {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !palette.dark
            controller.isAppearanceLightNavigationBars = !palette.dark
        }
    }

    CompositionLocalProvider(LocalSkin provides palette) {
        MaterialTheme(
            colorScheme = colors,
            shapes = YoruShapes,
            typography = YoruTypography(),
            content = content
        )
    }
}

@Composable
private fun YoruTypography() = Typography(
    displayLarge = YoruType.Display,
    displayMedium = YoruType.ScreenTitle,
    headlineLarge = YoruType.Display,
    headlineMedium = YoruType.ScreenTitle,
    headlineSmall = YoruType.SectionTitle,
    titleLarge = YoruType.SectionTitle,
    titleMedium = YoruType.RowTitle,
    titleSmall = YoruType.CardTitle,
    bodyLarge = YoruType.Body,
    bodyMedium = YoruType.Body,
    bodySmall = YoruType.BodySmall,
    labelLarge = YoruType.Button,
    labelMedium = YoruType.BodySmall,
    labelSmall = YoruType.Meta
)
