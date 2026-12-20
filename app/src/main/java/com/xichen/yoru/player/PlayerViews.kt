package com.xichen.yoru.player

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.xichen.yoru.R

/**
 * 两个 PlayerView 共用一个 ExoPlayer。
 *
 * - 普通片源走 TextureView：Compose 的双击/双指缩放才带得动画面。
 * - HDR 片源且屏幕、解码器都具备条件时走 SurfaceView：官方只有它是完整 HDR 输出。
 * - 小窗恒走 TextureView：SurfaceView 无法跟随圆角裁剪与位移。
 *
 * 切换时先清旧视图的 player 再挂新视图，避免两个表面同时持有播放器。
 */
@UnstableApi
class YoruPlayerViews(private val context: Context) {

    val container: FrameLayout = FrameLayout(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    private val surfaceView: PlayerView = inflate(R.layout.view_yoru_surface)
    private val textureView: PlayerView = inflate(R.layout.view_yoru_player)
    private var active: PlayerView? = null

    init {
        container.addView(surfaceView, MATCH_PARENT)
        container.addView(textureView, MATCH_PARENT)
        listOf(surfaceView, textureView).forEach {
            it.setShutterBackgroundColor(Color.BLACK)
            it.visibility = View.GONE
        }
    }

    private fun inflate(layout: Int): PlayerView =
        LayoutInflater.from(context).inflate(layout, container, false) as PlayerView

    /** 返回当前生效的视图，调用方把 resize 与字幕样式应用到它。 */
    fun attach(player: Player, preferSurface: Boolean, resizeMode: Int): PlayerView {
        val next = if (preferSurface) surfaceView else textureView
        if (active !== next) {
            active?.player = null
            next.player = player
            active = next
        }
        surfaceView.visibility = if (active === surfaceView) View.VISIBLE else View.GONE
        textureView.visibility = if (active === textureView) View.VISIBLE else View.GONE
        next.resizeMode = resizeMode
        return next
    }

    fun release() {
        active?.player = null
        active = null
    }

    private companion object {
        const val MATCH_PARENT = -1
    }
}
