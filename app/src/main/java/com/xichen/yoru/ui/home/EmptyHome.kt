package com.xichen.yoru.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType

/** 无记录态：一句说明。资料库入口已在顶部分段，不再单独放门。 */
@Composable
internal fun EmptyHome() {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "看过的影片和漫画会留在这里，随时回到上次的地方。",
            style = YoruType.T3.copy(color = Noir.Bone56)
        )
    }
}
