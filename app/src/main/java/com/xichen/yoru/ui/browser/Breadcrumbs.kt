package com.xichen.yoru.ui.browser

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.xichen.yoru.data.Sources
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType

/**
 * 可点面包屑：每一级都能直达，配合 YoruViewModel.popToBrowser 做单栈回退。
 * 祖先路径由 Sources.parentOf 逐级上溯，根目录显示来源名。
 */
@Composable
internal fun Breadcrumbs(
    source: SourceRef,
    path: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val crumbs = remember(source, path) { buildCrumbs(source, path) }
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        crumbs.forEachIndexed { index, (label, target) ->
            if (index > 0) {
                Text(" / ", style = YoruType.T1.copy(color = Noir.Bone40))
            }
            val isCurrent = index == crumbs.lastIndex
            Text(
                label,
                style = YoruType.T1.copy(
                    color = if (isCurrent) Noir.Bone56 else Noir.Bone40
                ),
                maxLines = 1,
                modifier = if (isCurrent) {
                    Modifier
                } else {
                    Modifier.clickNoRipple { onNavigate(target) }
                }
            )
        }
    }
}

internal fun buildCrumbs(source: SourceRef, path: String): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    val seen = HashSet<String>()
    var current = path
    while (seen.add(current)) {
        val label = when {
            current.isBlank() -> if (source.type == SourceType.LOCAL) "内部存储" else "/"
            else -> current.trim('/').substringAfterLast('/', "").ifBlank { "/" }
        }
        result.add(label to current)
        if (Sources.isRoot(source, current)) break
        val parent = Sources.parentOf(source, current)
        if (parent == current) break
        current = parent
    }
    return result.reversed()
}
