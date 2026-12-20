package com.xichen.yoru.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.SkinId
import com.xichen.yoru.ui.components.BackButton
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.SettingsPageKey
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.ui.theme.palette

@Composable
fun SettingsHomeScreen(vm: YoruViewModel) {
    Box(Modifier.fillMaxSize().background(Noir.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 840.dp
            Column(
                Modifier
                    .widthIn(max = if (wide) 980.dp else 840.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = UiMetrics.gutter())
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Rhythm.S1),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BackButton { vm.pop() }
                    Spacer(Modifier.width(8.dp))
                    Text("设置", style = YoruType.T5, color = Noir.Bone)
                }
                Spacer(Modifier.height(16.dp))
                val settings by Yoru.settings.state.collectAsStateWithLifecycle()
                SkinPickerGroup(
                    current = settings.skin,
                    onSelect = { skin -> Yoru.settings.update { it.copy(skin = skin) } }
                )
                Spacer(Modifier.height(18.dp))
                SettingsGroup {
                    SettingsLink(
                        title = "播放与视频",
                        subtitle = "播放器、画面比例与触屏手势"
                    ) { vm.push(Screen.SettingsPage(SettingsPageKey.PLAYBACK)) }
                    RowDivider()
                    SettingsLink(
                        title = "字幕设置",
                        subtitle = "字号、颜色与自动加载"
                    ) { vm.push(Screen.SettingsPage(SettingsPageKey.SUBTITLES)) }
                    RowDivider()
                    SettingsLink(
                        title = "存储与数据",
                        subtitle = "存储权限与播放历史"
                    ) { vm.push(Screen.SettingsPage(SettingsPageKey.STORAGE)) }
                }
                Spacer(Modifier.height(18.dp))
                SettingsGroup {
                    SettingsLink(
                        title = "关于",
                        subtitle = "版本、署名与说明"
                    ) { vm.push(Screen.SettingsPage(SettingsPageKey.ABOUT)) }
                }
                Spacer(Modifier.height(36.dp))
            }
        }
    }
}

@Composable
private fun SkinPickerGroup(
    current: SkinId,
    onSelect: (SkinId) -> Unit
) {
    SettingsGroup("界面配色") {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SkinId.entries.chunked(2).forEach { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { skin ->
                        val pal = skin.palette()
                        val selected = skin == current
                        val shape = RoundedCornerShape(Rhythm.CornerSmall)
                        Pressable(
                            onClick = { onSelect(skin) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(if (selected) pal.surfaceRaised else pal.surface)
                                    .border(
                                        if (selected) 1.dp else Rhythm.Hairline,
                                        if (selected) pal.accent else Noir.Hairline,
                                        shape
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(pal.accent)
                                    )
                                    Text(
                                        skin.label,
                                        style = YoruType.T4.copy(
                                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                            color = pal.ink
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    skin.summary,
                                    style = YoruType.T1.copy(color = pal.muted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPageScreen(vm: YoruViewModel, screen: Screen.SettingsPage) {
    val title = when (screen.page) {
        SettingsPageKey.PLAYBACK -> "播放与视频"
        SettingsPageKey.SUBTITLES -> "字幕设置"
        SettingsPageKey.STORAGE -> "存储与数据"
        SettingsPageKey.ABOUT -> "关于"
    }
    Box(Modifier.fillMaxSize().background(Noir.Black)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 980.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = UiMetrics.gutter())
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Rhythm.S1),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BackButton { vm.pop() }
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = YoruType.T5, color = Noir.Bone)
                }
                Spacer(Modifier.height(16.dp))
                when (screen.page) {
                    SettingsPageKey.PLAYBACK -> PlaybackSettings(vm)
                    SettingsPageKey.SUBTITLES -> SubtitleSettings()
                    SettingsPageKey.STORAGE -> StorageSettings()
                    SettingsPageKey.ABOUT -> AboutSettings()
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}
