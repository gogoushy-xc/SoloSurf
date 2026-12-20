package com.xichen.yoru.ui.nav

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 统一控制系统栏显隐与图标极性：
 * - 沉浸舞台（Player / Feed / Manga）永远使用浅色图标（暗底）。
 * - 非沉浸页按 [lightBars]（浅色皮肤 = true，暗房皮肤 = false）实时恢复极性，
 *   防止从后台返回或退出播放器后把浅色页状态栏图标锁死为白底白字。
 */
fun setImmersive(activity: Activity?, immersive: Boolean, lightBars: Boolean = false) {
    if (activity == null) return
    val window = activity.window
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    val useDarkIcons = !immersive && lightBars
    controller.isAppearanceLightStatusBars = useDarkIcons
    controller.isAppearanceLightNavigationBars = useDarkIcons
    if (immersive) {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
fun SystemBarsEffect(immersive: Boolean, lightBars: Boolean = false) {
    val activity = LocalContext.current.findActivity()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(activity, immersive, lightBars) {
        setImmersive(activity, immersive, lightBars)
    }
    // 从后台、通知栏或 Dialog 返回前台时重新套用沉浸与极性状态，避免状态栏错乱。
    DisposableEffect(lifecycleOwner, activity, immersive, lightBars) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                setImmersive(activity, immersive, lightBars)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
