package com.xichen.yoru.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType

/** 长文件名一键读全：列表行尾的 info 按钮、阅读器与信息流的标题打开，自动换行、含扩展名与所在位置。 */
@Composable
fun FileNameDialog(
    name: String,
    location: String,
    onDismiss: () -> Unit
) {
    YoruDialog(onDismiss = onDismiss) {
        Text("完整名称", style = YoruType.T2.copy(color = Noir.Bone40))
        Spacer(Modifier.height(8.dp))
        Text(name, style = YoruType.T4.copy(color = Noir.Bone))
        Spacer(Modifier.height(16.dp))
        Text("所在位置", style = YoruType.T2.copy(color = Noir.Bone40))
        Spacer(Modifier.height(4.dp))
        Text(location, style = YoruType.T2.copy(color = Noir.Bone56))
        Spacer(Modifier.height(16.dp))
        TextAction("关闭", onDismiss)
    }
}
