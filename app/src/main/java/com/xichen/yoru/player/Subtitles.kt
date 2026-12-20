package com.xichen.yoru.player

import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.xichen.yoru.data.AppSettings

fun PlayerView.applySubtitleStyle(settings: AppSettings) {
    subtitleView?.apply {
        setStyle(
            CaptionStyleCompat(
                settings.subtitleColor.argb,
                settings.subtitleBackground.argb,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                Color.BLACK,
                Typeface.DEFAULT
            )
        )
        setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.subtitleFontSize.toFloat())
        translationY = -settings.subtitleBottom * resources.displayMetrics.density
    }
}

fun applyTextTrackEnabled(player: Player, enabled: Boolean) {
    player.trackSelectionParameters = player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
        .build()
}
