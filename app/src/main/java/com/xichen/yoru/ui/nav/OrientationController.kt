package com.xichen.yoru.ui.nav

import android.app.Activity
import android.content.pm.ActivityInfo
import com.xichen.yoru.data.ScreenOrientation

/**
 * 全局屏幕方向策略。
 *
 * preference 来自设置里的「屏幕方向」；temporary 是播放器全屏按钮这类临时覆盖，
 * 退出播放器时必须清空，否则会把这个页面的选择带到其它页面。
 */
object OrientationController {

    private var preference: ScreenOrientation = ScreenOrientation.SYSTEM
    private var temporary: ScreenOrientation? = null

    fun setPreference(mode: ScreenOrientation, activity: Activity?) {
        preference = mode
        apply(activity)
    }

    fun setTemporary(mode: ScreenOrientation?, activity: Activity?) {
        temporary = mode
        apply(activity)
    }

    /** 播放器全屏按钮用：横屏时显式切回竖屏，竖屏时切横屏，避免横握或全局横屏下点击无效。 */
    fun toggleLandscapeLock(landscapeNow: Boolean, activity: Activity?) {
        temporary = if (landscapeNow) ScreenOrientation.PORTRAIT else ScreenOrientation.LANDSCAPE
        apply(activity)
    }

    fun apply(activity: Activity?) {
        val target = temporary ?: preference
        activity?.requestedOrientation = when (target) {
            ScreenOrientation.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ScreenOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            // 不理会系统的旋转锁定，横竖都能跟着重力走。
            ScreenOrientation.SENSOR -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }
}
