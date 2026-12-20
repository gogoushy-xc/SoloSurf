package com.xichen.yoru.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType

/**
 * 全局统一页面头部：20sp 主标题 + 11sp 副信息（或可点面包屑）+ 统一间距。
 * 首页、浏览器、媒体库、设置一律用它，取消各页自定的英文 eyebrow 与巨型衬线标题。
 * 分隔线由各页原有的 Hairline() 负责，避免双线。
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    compact: Boolean = false
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            title,
            style = YoruType.T6.copy(color = Noir.Bone),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(Rhythm.S1))
        if (subtitleContent != null) {
            subtitleContent()
        } else if (subtitle != null) {
            Text(
                subtitle,
                style = YoruType.T1.copy(color = Noir.Bone40),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(if (compact) Rhythm.S2 else Rhythm.S3))
    }
}
