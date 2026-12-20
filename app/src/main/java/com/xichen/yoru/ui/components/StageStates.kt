package com.xichen.yoru.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType

/** 列表类页面的五种非正常态。CONTENT 表示有内容，组件直接返回。 */
enum class StagePhase { LOADING, SLOW, EMPTY, ERROR, OFFLINE, PARTIAL, CONTENT }

/**
 * 全局唯一的列表状态组件：加载 / 慢加载 / 空 / 错误 / 离线 / 部分可用。
 *
 * 只负责"怎么呈现"，不判断"现在是哪种状态"——判定仍留在各页面，
 * 避免把页面自己的权限与连接逻辑硬塞进组件。
 */
@Composable
fun StageState(
    phase: StagePhase,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "重试",
    onSecondary: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onBack: (() -> Unit)? = null
) {
    if (phase == StagePhase.CONTENT) return
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        when (phase) {
            StagePhase.LOADING -> if (message != null) YoruLoading(message) else YoruLoading()
            StagePhase.SLOW -> SlowLoading(title, message, onRetry, onBack, retryLabel)
            StagePhase.EMPTY -> YoruEmpty(message ?: "此文件夹为空")
            StagePhase.ERROR -> YoruError(
                title = title ?: "加载失败",
                reason = message ?: "",
                retryLabel = retryLabel,
                onRetry = onRetry,
                secondaryLabel = secondaryLabel ?: if (onBack != null) "返回" else null,
                onSecondary = onSecondary ?: onBack
            )
            StagePhase.OFFLINE -> YoruError(
                title = title ?: "当前不可用",
                reason = message ?: "请检查连接后重试。",
                retryLabel = retryLabel,
                onRetry = onRetry,
                secondaryLabel = secondaryLabel ?: if (onBack != null) "返回" else null,
                onSecondary = onSecondary ?: onBack
            )
            StagePhase.PARTIAL -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    message ?: "部分内容暂时读不到",
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp),
                    color = Noir.Bone40,
                    textAlign = TextAlign.Center
                )
                if (onRetry != null) {
                    Spacer(Modifier.height(18.dp))
                    TextAction(retryLabel, onRetry)
                }
            }
            StagePhase.CONTENT -> Unit
        }
    }
}

@Composable
private fun SlowLoading(
    title: String?,
    message: String?,
    onRetry: (() -> Unit)?,
    onBack: (() -> Unit)?,
    retryLabel: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        YoruLoading()
        Spacer(Modifier.height(18.dp))
        Text(title ?: "NAS 响应慢…", style = YoruType.SectionTitle)
        Spacer(Modifier.height(8.dp))
        Text(
            message ?: "读取这个目录最长要等 35 秒。可以重新发起一次，或者先退回上一层。",
            style = YoruType.BodySmall.copy(lineHeight = 16.sp),
            color = Noir.Bone40,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(26.dp)) {
            if (onRetry != null) TextAction(retryLabel, onRetry)
            if (onBack != null) TextAction("返回", onBack, color = Noir.Bone40)
        }
    }
}
