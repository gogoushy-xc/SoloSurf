package com.xichen.yoru.ui.home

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SkinId
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.PrimaryBottomBar
import com.xichen.yoru.ui.components.PrimaryTab
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.LocalSkin
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.ResumeRules
import kotlinx.coroutines.launch

/**
 * 首页：Apple 瓷白画廊浅色默认壳 + 0 网络冷启动书架 + 乐观直达收藏 + 本地 0ms 快找。
 */
@Composable
fun HomeScreen(vm: YoruViewModel) {
    val records by Yoru.history.records.collectAsStateWithLifecycle()
    val resume = remember(records) { ResumeRules.pickResume(records) }
    val comicRecords by Yoru.manga.records.collectAsStateWithLifecycle()
    val books = remember(comicRecords) { buildInstantShelfBooks(comicRecords, limit = 6) }
    val favorites by Yoru.favorites.items.collectAsStateWithLifecycle()
    val invalidIds by Yoru.favorites.invalid.collectAsStateWithLifecycle()
    val connections by Yoru.connections.connections.collectAsStateWithLifecycle()
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val isDarkShell = LocalSkin.current.dark
    val scope = rememberCoroutineScope()

    var openingBookKey by remember { mutableStateOf<String?>(null) }
    var showQuickFind by remember { mutableStateOf(false) }

    // NAS 连接被删除时无需联网即可判定收藏失效。
    val brokenIds = remember(favorites, connections) {
        favorites.filter { fav ->
            fav.sourceType == SourceType.SMB &&
                (fav.connectionId == null || connections.none { it.id == fav.connectionId })
        }.map { it.id }.toSet()
    }
    val effectiveInvalid = invalidIds + brokenIds

    val onResume: (ResumeRecord) -> Unit = { vm.openResume(it) }
    val onRestart: (ResumeRecord) -> Unit = { vm.openResume(it.copy(positionMs = 0L)) }
    val onRemoveResume: (ResumeRecord) -> Unit = { rec ->
        Yoru.history.removeMatching { it.mediaUri == rec.mediaUri }
    }

    val openShelfBook: (ShelfBook) -> Unit = { book ->
        val key = book.archivePath ?: book.dirPath
        if (openingBookKey == null) {
            openingBookKey = key
            scope.launch {
                val resolved = resolveShelfBookForOpen(book)
                openingBookKey = null
                if (resolved != null) {
                    vm.push(
                        Screen.Manga(
                            source = resolved.source,
                            dirPath = resolved.dirPath,
                            images = resolved.images,
                            startIndex = resolved.page,
                            archive = resolved.archive
                        )
                    )
                } else {
                    YoruMessenger.show("暂时无法打开《${book.title}》，请检查存储或 NAS 连接")
                }
            }
        }
    }

    val openComicRecord: (ComicRecord) -> Unit = { record ->
        buildInstantShelfBooks(listOf(record), limit = 1).firstOrNull()?.let(openShelfBook)
    }

    // 0ms 乐观直达：不先探活丢弃结果，由 BrowserScreen 统一走 DirCache 加载并在 NOT_FOUND 时回写失效。
    val onQuickOpen: (FavoriteFolder) -> Unit = { fav ->
        if (fav.id in brokenIds) {
            YoruMessenger.show("对应的 NAS 连接已删除")
        } else {
            Yoru.favorites.clearInvalid(fav.id)
            vm.push(Screen.Browser(fav.source, fav.path))
        }
    }

    val onSettings: () -> Unit = { vm.push(Screen.SettingsHome) }
    val onToggleNight: () -> Unit = {
        val nextSkin = if (isDarkShell) SkinId.NOIR else SkinId.CYBERPUNK
        Yoru.settings.update { it.copy(skin = nextSkin) }
    }

    Column(Modifier.fillMaxSize().background(Noir.Black)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 600.dp
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = if (wide) 640.dp else 560.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .padding(
                            start = UiMetrics.gutter(),
                            end = UiMetrics.gutter(),
                            top = Rhythm.S3,
                            bottom = Rhythm.S5
                        )
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "独映",
                                style = YoruType.T5Medium.copy(color = Noir.Bone)
                            )
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Noir.Surface)
                                    .border(Rhythm.Hairline, Noir.Hairline, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Noir.StatusOk)
                                )
                                Text(
                                    "NAS · READ-ONLY",
                                    style = YoruType.Time.copy(color = Noir.Bone56)
                                )
                            }
                        }
                        val toggleShape = CircleShape
                        Pressable(onClick = onToggleNight) {
                            Row(
                                Modifier
                                    .clip(toggleShape)
                                    .background(Noir.Surface)
                                    .border(Rhythm.Hairline, Noir.Hairline, toggleShape)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Noir.Champagne)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isDarkShell) "切瓷白" else "切午夜",
                                    style = YoruType.T1.copy(color = Noir.Bone56)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Rhythm.S4))

                    val hasResume = resume != null && resume.isResumable
                    val hasBooks = books.isNotEmpty()

                    if (hasResume || hasBooks) {
                        if (hasResume) {
                            SectionText("继续观看")
                            Spacer(Modifier.height(Rhythm.S2))
                            resume?.let {
                                NowShowingCard(
                                    record = it,
                                    onOpen = onResume,
                                    onRestart = onRestart,
                                    onRemove = onRemoveResume
                                )
                            }
                            Spacer(Modifier.height(Rhythm.S5))
                        }
                        if (hasBooks) {
                            SectionText("在读漫画")
                            Spacer(Modifier.height(Rhythm.S2))
                            ShelfSection(
                                books = books,
                                onOpen = openShelfBook,
                                openingKey = openingBookKey
                            )
                            Spacer(Modifier.height(Rhythm.S5))
                        }
                    } else {
                        EmptyHome()
                        Spacer(Modifier.height(Rhythm.S5))
                    }

                    if (favorites.isNotEmpty()) {
                        SectionText("常去目录")
                        Spacer(Modifier.height(Rhythm.S2))
                        QuickAccessSection(
                            favorites = favorites,
                            invalidIds = effectiveInvalid,
                            openingId = null,
                            onOpen = onQuickOpen,
                            onRemove = { Yoru.favorites.remove(it.id) }
                        )
                    }
                }
            }
        }
        PrimaryBottomBar(
            selected = PrimaryTab.Home,
            onSelect = { tab ->
                if (tab == PrimaryTab.Library) vm.showLibrary()
            },
            onSettings = onSettings,
            onQuickFind = { showQuickFind = true }
        )
    }

    QuickFindSheet(
        visible = showQuickFind,
        records = records,
        comics = comicRecords,
        favorites = favorites,
        onOpenVideo = onResume,
        onOpenComic = openComicRecord,
        onOpenFavorite = onQuickOpen,
        onDismiss = { showQuickFind = false }
    )
}

@Composable
private fun SectionText(text: String) {
    Text(text, style = YoruType.T2.copy(color = Noir.Bone56))
}
