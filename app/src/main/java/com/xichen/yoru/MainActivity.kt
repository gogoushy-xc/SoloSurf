package com.xichen.yoru

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import com.xichen.yoru.ui.nav.YoruRoot
import com.xichen.yoru.ui.theme.YoruTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.parseColor("#0A0A0B")))
        setContent {
            val settings by Yoru.settings.state.collectAsStateWithLifecycle()
            val hdrWindowActive by Yoru.playback.hdrWindowActive.collectAsStateWithLifecycle()
            LaunchedEffect(hdrWindowActive) {
                applyWindowHdrMode(hdrWindowActive)
            }
            YoruTheme(skin = settings.skin) {
                YoruRoot()
            }
        }
    }

    private fun applyWindowHdrMode(active: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val target = when {
            !active -> ActivityInfo.COLOR_MODE_DEFAULT
            resources.configuration.isScreenHdr -> ActivityInfo.COLOR_MODE_HDR
            resources.configuration.isScreenWideColorGamut -> ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
            else -> ActivityInfo.COLOR_MODE_DEFAULT
        }
        if (window.colorMode != target) {
            window.colorMode = target
        }
    }

    /**
     * 耳机线控与蓝牙键。
     *
     * 只做播放/暂停：上一首/下一首的列表归属在各自页面（全屏播放器与信息流各有一份），
     * 放到这里会变成"看不见的换台"。没有播放会话时返回 false，把按键交还系统。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isHandledMediaKey = event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            event.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
            event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            event.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
        if (isHandledMediaKey && Yoru.playback.hasActiveSession()) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> Yoru.playback.togglePlayPause()
                    KeyEvent.KEYCODE_MEDIA_PLAY -> Yoru.playback.resumePlayback()
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> Yoru.playback.pausePlayback()
                }
            }
            // 配对消费 DOWN 与 UP，避免放行 ACTION_UP 被系统路由给后台其他音乐 App。
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
