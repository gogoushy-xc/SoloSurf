package com.xichen.yoru.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType

enum class PrimaryTab { Home, Library }

/**
 * 底部单手拇指导航栏（仅在首页 / 片库根页展示，深层目录不放 tab）。
 * 左侧「正在看 / 片库」两段带 2dp 信号强调指示条，右侧并排「快找 + 设置」，大拇指自然可达。
 */
@Composable
fun PrimaryBottomBar(
    selected: PrimaryTab,
    onSelect: (PrimaryTab) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onQuickFind: (() -> Unit)? = null
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Noir.Black)
    ) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UiMetrics.gutter(), vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                BottomTabItem(
                    label = "正在看",
                    selected = selected == PrimaryTab.Home,
                    onClick = { onSelect(PrimaryTab.Home) }
                )
                BottomTabItem(
                    label = "片库",
                    selected = selected == PrimaryTab.Library,
                    onClick = { onSelect(PrimaryTab.Library) }
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onQuickFind != null) {
                    ChromeActionButton(
                        icon = Icons.Outlined.Search,
                        contentDescription = "快找",
                        onClick = onQuickFind
                    )
                }
                ChromeActionButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = "设置",
                    onClick = onSettings
                )
            }
        }
    }
}

@Composable
private fun ChromeActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(Rhythm.CornerSmall)
    Pressable(onClick = onClick) {
        Box(
            Modifier
                .size(38.dp)
                .clip(shape)
                .background(Noir.Surface)
                .border(Rhythm.Hairline, Noir.Hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = Noir.Bone56,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun BottomTabItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Pressable(onClick = onClick) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 2.dp)
        ) {
            Text(
                label,
                style = YoruType.T4.copy(
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) Noir.Bone else Noir.Bone56
                )
            )
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .width(18.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (selected) Noir.Champagne else Color.Transparent)
            )
        }
    }
}

/** 保留给平板双栏顶部复用。 */
@Composable
fun PrimaryTopBar(
    selected: PrimaryTab,
    onSelect: (PrimaryTab) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onQuickFind: (() -> Unit)? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "独映",
            style = YoruType.T5.copy(fontWeight = FontWeight.Medium)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            BottomTabItem("正在看", selected == PrimaryTab.Home) { onSelect(PrimaryTab.Home) }
            BottomTabItem("片库", selected == PrimaryTab.Library) { onSelect(PrimaryTab.Library) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onQuickFind != null) {
                ChromeActionButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = "快找",
                    onClick = onQuickFind
                )
            }
            ChromeActionButton(
                icon = Icons.Outlined.Settings,
                contentDescription = "设置",
                onClick = onSettings
            )
        }
    }
}
