package com.xichen.yoru.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import kotlin.random.Random

fun Modifier.clickNoRipple(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClick = onClick
    )
}

/** 片头式的错峰淡入：只有 8dp 位移和透明度，不做弹跳。 */
@Composable
fun Reveal(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var shown by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(40L + index * 55L)
        shown = true
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(420), label = "reveal")
    val offset by androidx.compose.animation.core.animateDpAsState(
        if (shown) 0.dp else 8.dp, tween(420), label = "reveal-y"
    )
    Box(
        modifier = modifier
            .alpha(alpha)
            .offset(y = offset),
        content = content
    )
}

@Composable
fun PlayGlyph(
    modifier: Modifier = Modifier,
    color: Color = Noir.Champagne
) {
    Canvas(modifier) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.10f)
            lineTo(size.width * 0.18f, size.height * 0.90f)
            lineTo(size.width * 0.92f, size.height * 0.50f)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
fun Hairline(
    modifier: Modifier = Modifier,
    color: Color = Noir.Hairline,
    thickness: Dp = Rhythm.Hairline
) {
    Box(modifier.fillMaxWidth().height(thickness).background(color))
}

@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Noir.Champagne,
    style: TextStyle = YoruType.Meta
) {
    Text(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    borderColor: Color = Noir.HairlineStrong,
    background: Color = Color.Transparent,
    tint: Color = Noir.Bone,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(Rhythm.Hairline, borderColor, CircleShape)
            .clickNoRipple(enabled, onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else Noir.Bone26,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun BackButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    CircleIconButton(
        icon = Icons.Outlined.ArrowBack,
        contentDescription = "返回",
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.62f else 1f, tween(120), label = "press-alpha")
    Box(
        modifier = modifier
            .alpha(if (enabled) alpha else 0.4f)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        content = content
    )
}

/**
 * 轻胶片颗粒：256px 噪声平铺，只给画面一点呼吸。
 *
 * alpha 默认跟随皮肤——蓝底要减到 .022，纸底要加到 .05，写死一个值会两头都不对。
 * 默认值用 NaN 而不是直接写 Noir.GrainAlpha：参数默认表达式不在 composable 上下文里。
 */
@Composable
fun GrainOverlay(modifier: Modifier = Modifier, alpha: Float = Float.NaN) {
    val grain = if (alpha.isNaN()) Noir.GrainAlpha else alpha
    val bitmap = remember {
        val size = 256
        val random = Random(11)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            val v = random.nextInt(256)
            val a = random.nextInt(40)
            pixels[i] = (a shl 24) or (v shl 16) or (v shl 8) or v
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val shader = remember(bitmap) { ImageShader(bitmap, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated) }
    val grainAlpha = grain
    Canvas(modifier) {
        drawRect(brush = ShaderBrush(shader), alpha = grainAlpha)
    }
}

@Composable
fun AmberGlow(modifier: Modifier = Modifier, alpha: Float = 0.20f) {
    val noirAmber = Noir.Amber
    Canvas(modifier) {
        val radius = size.width * 1.05f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(noirAmber.copy(alpha = alpha), Color.Transparent),
                center = Offset(size.width * 0.82f, size.height * 0.06f),
                radius = radius
            )
        )
    }
}

@Composable
fun FilmTicks(
    modifier: Modifier = Modifier,
    count: Int = 8,
    color: Color = Noir.Bone14
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(count) {
            Box(Modifier.width(10.dp).height(1.dp).background(color))
        }
    }
}

@Composable
fun ProgressLine(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 2.dp,
    trackColor: Color = Noir.Bone14,
    fillColor: Color = Noir.Champagne,
    handle: Boolean = false
) {
    val noirBlack = Noir.Black
    Canvas(modifier) {
        val h = height.toPx()
        val y = size.height / 2f
        drawLine(
            color = trackColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = h,
            cap = StrokeCap.Round
        )
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped > 0f) {
            drawLine(
                color = fillColor,
                start = Offset(0f, y),
                end = Offset(size.width * clamped, y),
                strokeWidth = h,
                cap = StrokeCap.Round
            )
        }
        if (handle) {
            drawCircle(
                color = fillColor,
                radius = h * 2.1f,
                center = Offset(size.width * clamped, y)
            )
            drawCircle(
                color = noirBlack,
                radius = h * 0.9f,
                center = Offset(size.width * clamped, y)
            )
        }
    }
}

@Composable
fun YoruLoading(text: String = "加载中…", modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(26.dp),
            color = Noir.Champagne,
            strokeWidth = 1.5.dp,
            trackColor = Noir.Bone08
        )
        Spacer(Modifier.height(16.dp))
        Eyebrow(text, color = Noir.Bone40, style = YoruType.BodySmall)
    }
}

@Composable
fun YoruError(
    title: String = "加载失败",
    reason: String,
    retryLabel: String = "重试",
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = YoruType.T7.copy(lineHeight = 24.sp))
        Spacer(Modifier.height(10.dp))
        Text(
            text = reason,
            style = YoruType.BodySmall.copy(lineHeight = 16.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(0.86f)
        )
        if (onRetry != null) {
            Spacer(Modifier.height(20.dp))
            TextAction(retryLabel, onRetry)
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(Modifier.height(12.dp))
            TextAction(secondaryLabel, onSecondary)
        }
    }
}

@Composable
fun YoruEmpty(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = YoruType.BodySmall.copy(color = Noir.Bone40, lineHeight = 16.sp),
        textAlign = TextAlign.Center
    )
}

@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Noir.Champagne
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Column(
        modifier = modifier.clickable(interactionSource = source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = YoruType.Button.copy(color = if (pressed) color.copy(alpha = 0.6f) else color)
        )
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width((text.length * 12).coerceAtLeast(20).dp)
                .height(Rhythm.Hairline)
                .background(color.copy(alpha = 0.45f))
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text, style = YoruType.Meta.copy(letterSpacing = 0.sp))
            Spacer(Modifier.width(12.dp))
            Hairline(Modifier.weight(1f))
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                Eyebrow(trailing, color = Noir.Bone40, style = YoruType.T1)
            }
        }
    }
}

@Composable
fun YoruSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, tween(160), label = "switch")
    val source = remember { MutableInteractionSource() }
    val noirBone26 = Noir.Bone26
    val noirBone56 = Noir.Bone56
    val noirChampagne = Noir.Champagne
    Canvas(
        modifier = modifier
            .size(42.dp, 24.dp)
            .clickNoRipple(enabled) { onCheckedChange(!checked) }
    ) {
        val h = size.height
        val radius = h / 2f
        drawRoundRect(
            color = if (checked) noirChampagne.copy(alpha = 0.18f) else Color.Transparent,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            size = size
        )
        drawRoundRect(
            color = if (checked) noirChampagne.copy(alpha = 0.7f) else noirBone26,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            size = size,
            style = Stroke(width = 1.dp.toPx())
        )
        val thumbX = radius + (size.width - 2 * radius) * progress
        drawCircle(
            color = if (checked) noirChampagne else noirBone56,
            radius = radius - 4.dp.toPx(),
            center = Offset(thumbX, h / 2f)
        )
    }
}

@Composable
fun YoruSlider(
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDraggingChange: (Boolean) -> Unit = {}
) {
    var widthPx by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val latestOnChange by androidx.compose.runtime.rememberUpdatedState(onChange)
    val latestOnDragging by androidx.compose.runtime.rememberUpdatedState(onDraggingChange)
    val fraction = ((value - range.first).toFloat() / (range.last - range.first).coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val noirBone14 = Noir.Bone14
    val noirChampagne = Noir.Champagne
    Canvas(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(range) {
                detectTapGestures { offset ->
                    val f = (offset.x / widthPx).coerceIn(0f, 1f)
                    latestOnChange((range.first + f * (range.last - range.first)).roundToInt())
                }
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onDragStart = { latestOnDragging(true) },
                    onDragEnd = { latestOnDragging(false) },
                    onDragCancel = { latestOnDragging(false) }
                ) { change, _ ->
                    change.consume()
                    val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                    latestOnChange((range.first + f * (range.last - range.first)).roundToInt())
                }
            }
    ) {
        val y = size.height / 2f
        drawLine(
            color = noirBone14,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = noirChampagne,
            start = Offset(0f, y),
            end = Offset(size.width * fraction, y),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = noirChampagne,
            radius = 6.dp.toPx(),
            center = Offset(size.width * fraction, y)
        )
    }
}

@Composable
fun YoruSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dialog: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    // dialog=true：另开一个窗口铺满整屏。设置页的面板原本排在滚动容器里，
    // 会被顶到页面末尾，看不见也点不到，所以选项面板一律走独立窗口。
    if (dialog) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            SheetHost(visible, onDismiss, modifier, content)
        }
    } else {
        SheetHost(visible, onDismiss, modifier, content)
    }
}

@Composable
private fun SheetHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.64f))
                    .clickNoRipple { onDismiss() }
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(tween(220)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        ) {
            // 横屏时整屏只有 380dp 左右，580dp 的上限会把面板顶出屏幕。
            val sheetMaxHeight = minOf(
                580.dp,
                androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.86f
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetMaxHeight)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(Noir.Surface)
                    .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(34.dp).height(1.dp).background(Noir.Bone26))
                }
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    content()
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
fun SheetTitle(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            CircleIconButton(
                icon = Icons.Outlined.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
                size = 34.dp,
                iconSize = 16.dp
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = YoruType.SectionTitle.copy(lineHeight = 24.sp))
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = YoruType.BodySmall.copy(color = Noir.Bone40))
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Hairline()
    Spacer(Modifier.height(6.dp))
}

@Composable
fun SheetOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    index: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) Noir.ChampagneSoft.copy(alpha = 0.35f) else Color.Transparent)
            .clickNoRipple(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (index != null) {
            Text(index, style = YoruType.T1, color = if (selected) Noir.Champagne else Noir.Bone40)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = YoruType.RowTitle.copy(color = if (selected) Noir.Champagne else Noir.Bone)
            )
            if (supporting != null) {
                Spacer(Modifier.height(2.dp))
                Text(supporting, style = YoruType.BodySmall.copy(color = Noir.Bone40))
            }
        }
        if (selected) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = "已选",
                tint = Noir.Champagne,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun YoruDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // 横屏只有 ~380dp 高，排序方式这类长列表会被裁掉，所以给对话框加高度上限并允许滚动。
        val maxDialogHeight = minOf(
            520.dp,
            androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.88f
        )
        Column(
            Modifier
                .width(340.dp)
                .heightIn(max = maxDialogHeight)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(Noir.Surface)
                .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
            content = content
        )
    }
}

@Composable
fun YoruTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Column(modifier) {
        Eyebrow(label, color = Noir.Bone40, style = YoruType.T1)
        Spacer(Modifier.height(7.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = YoruType.T5.copy(color = Noir.Bone),
            cursorBrush = SolidColor(Noir.Champagne),
            keyboardOptions = keyboardOptions,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(horizontal = 12.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = YoruType.Body.copy(color = Noir.Bone40))
                    }
                    inner()
                }
            }
        )
    }
}
