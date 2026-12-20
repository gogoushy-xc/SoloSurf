package com.xichen.yoru.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.ui.browser.BrowserScreen
import com.xichen.yoru.ui.feed.FeedScreen
import com.xichen.yoru.ui.home.HomeScreen
import com.xichen.yoru.ui.library.LibraryScreen
import com.xichen.yoru.ui.library.SharePickerScreen
import com.xichen.yoru.ui.manga.MangaScreen
import com.xichen.yoru.ui.player.PlayerScreen
import com.xichen.yoru.ui.player.VideoOverlayHost
import com.xichen.yoru.ui.settings.SettingsHomeScreen
import com.xichen.yoru.ui.settings.SettingsPageScreen
import com.xichen.yoru.ui.theme.LocalSkin
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.ui.theme.forStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun YoruRoot(vm: YoruViewModel = viewModel()) {
    val entry = vm.stack.last()
    val screen = entry.screen
    val immersive = screen is Screen.Feed || screen is Screen.Player ||
        screen is Screen.Manga
    val isLightShell = !LocalSkin.current.dark
    SystemBarsEffect(immersive = immersive, lightBars = isLightShell)

    // 屏幕方向：设置里的偏好随时生效；播放器的全屏按钮只是临时覆盖，退出后自动恢复。
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(settings.orientation, activity) {
        OrientationController.setPreference(settings.orientation, activity)
    }
    // 离开播放器页时统一清空临时横竖屏锁，避免快速退进播放器被旧页 onDispose 误清。
    LaunchedEffect(screen is Screen.Player, activity) {
        if (screen !is Screen.Player) {
            OrientationController.setTemporary(null, activity)
        }
    }

    BackHandler(enabled = vm.canGoBack()) {
        vm.back()
    }

    val stateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    LaunchedEffect(stateHolder, vm) {
        vm.drainPendingRemovedIds().forEach { stateHolder.removeState(it) }
    }
    DisposableEffect(stateHolder, vm) {
        vm.onEntryRemoved = { id ->
            scope.launch {
                // 等淡出转场走完再丢保存态，别把正在 compositing 的旧页状态抽掉。
                delay(400)
                stateHolder.removeState(id)
                vm.markEntryRemovedCleaned(id)
            }
        }
        onDispose { vm.onEntryRemoved = null }
    }
    Box(Modifier.fillMaxSize().background(if (immersive) Noir.Stage else Noir.Black)) {
        AnimatedContent(
            targetState = entry,
            transitionSpec = {
                // 切 tab 是换栈，不该有页面转场的拖沓感；同栈内才走淡入淡出。
                if (targetState.tab != initialState.tab) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(90))
                }
            },
            contentKey = { it.id },
            label = "yoru-nav"
        ) { nav ->
            // 舞台屏（连续播放 / 播放器 / 漫画）永远暗底，浅色皮肤在这里自动反相。
            val target = nav.screen
            val onStage = target is Screen.Feed || target is Screen.Player || target is Screen.Manga
            CompositionLocalProvider(
                LocalSkin provides if (onStage) LocalSkin.current.forStage() else LocalSkin.current
            ) {
                stateHolder.SaveableStateProvider(nav.id) {
                    when (val s = nav.screen) {
                        Screen.Home -> HomeScreen(vm)
                        Screen.Library -> LibraryScreen(vm)
                        Screen.SettingsHome -> SettingsHomeScreen(vm)
                        is Screen.SettingsPage -> SettingsPageScreen(vm, s)
                        is Screen.Browser -> BrowserScreen(vm, s)
                        is Screen.SharePicker -> SharePickerScreen(vm, s)
                        is Screen.Feed -> FeedScreen(vm, s)
                        is Screen.Player -> PlayerScreen(vm, s)
                        is Screen.Manga -> MangaScreen(vm, s)
                    }
                }
            }
        }

        // 全局视频浮层：唯一 PlayerView 常驻在 AnimatedContent 之外，导航转场不重建画面。
        // 全屏态沉到页面之下（舞台页透明透出画面），小窗态浮到所有页面/面板之上。
        VideoOverlayHost(vm)

        // 提示条永远浮在当前屏与小窗之上：舞台屏用它自己的暗色版本。
        CompositionLocalProvider(
            LocalSkin provides if (immersive) LocalSkin.current.forStage() else LocalSkin.current
        ) {
            MessageHost(Modifier.align(Alignment.BottomCenter).zIndex(2f))
        }
    }
}

@Composable
private fun MessageHost(modifier: Modifier = Modifier) {
    val message by YoruMessenger.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        if (message != null) {
            delay(2400)
            YoruMessenger.clear()
        }
    }
    val value = message ?: return
    Box(
        modifier
            .navigationBarsPadding()
            .padding(bottom = Rhythm.S5, start = UiMetrics.gutter(), end = UiMetrics.gutter())
            .background(Noir.SurfaceRaised.copy(alpha = 0.96f), RoundedCornerShape(Rhythm.CornerMedium))
            .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(value, style = YoruType.T2.copy(color = Noir.Bone))
    }
}
