package com.xichen.yoru.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SmbConnection
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.CircleIconButton
import com.xichen.yoru.ui.components.Eyebrow
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.PrimaryBottomBar
import com.xichen.yoru.ui.components.PrimaryTab
import com.xichen.yoru.ui.components.PrimaryTopBar
import com.xichen.yoru.ui.components.ProgressLine
import com.xichen.yoru.ui.components.SectionLabel
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.YoruTextField
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.home.QuickFindSheet
import com.xichen.yoru.ui.home.buildInstantShelfBooks
import com.xichen.yoru.ui.home.resolveShelfBookForOpen
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.SmbAddress
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(vm: YoruViewModel) {
    val connections by Yoru.connections.connections.collectAsStateWithLifecycle()
    val records by Yoru.history.records.collectAsStateWithLifecycle()
    val comicRecords by Yoru.manga.records.collectAsStateWithLifecycle()
    val favorites by Yoru.favorites.items.collectAsStateWithLifecycle()
    val recent = remember(records) { records.filter { it.isResumable }.take(4) }
    val scope = rememberCoroutineScope()

    var showConnect by remember { mutableStateOf(false) }
    var showQuickFind by remember { mutableStateOf(false) }
    var duplicateHint by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<SmbConnection?>(null) }
    var deleteFor by remember { mutableStateOf<SmbConnection?>(null) }

    val onAdd: () -> Unit = { showConnect = true }
    val onMore: (SmbConnection) -> Unit = { menuFor = it }
    val onQuickFind: () -> Unit = { showQuickFind = true }

    val openComicRecord: (ComicRecord) -> Unit = { record ->
        val book = buildInstantShelfBooks(listOf(record), limit = 1).firstOrNull()
        if (book != null) {
            scope.launch {
                val resolved = resolveShelfBookForOpen(book)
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
                    YoruMessenger.show("暂时无法打开《${book.title}》")
                }
            }
        }
    }

    val openFavorite: (FavoriteFolder) -> Unit = { fav ->
        Yoru.favorites.clearInvalid(fav.id)
        vm.push(Screen.Browser(fav.source, fav.path))
    }

    Box(Modifier.fillMaxSize().background(Noir.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= 840.dp) {
                TabletLibrary(vm, connections, recent, duplicateHint, onAdd, onMore, onQuickFind)
            } else {
                PhoneLibrary(vm, connections, duplicateHint, onAdd, onMore, onQuickFind)
            }
        }
    }

    QuickFindSheet(
        visible = showQuickFind,
        records = records,
        comics = comicRecords,
        favorites = favorites,
        onOpenVideo = { vm.openResume(it) },
        onOpenComic = openComicRecord,
        onOpenFavorite = openFavorite,
        onDismiss = { showQuickFind = false }
    )

    if (showConnect) {
        ConnectDialog(
            onDismiss = { showConnect = false },
            onSubmit = { host, user, pass ->
                val normalized = SmbAddress.normalize(host)
                if (normalized.isBlank()) return@ConnectDialog
                val duplicate = Yoru.connections.findDuplicate(normalized, user.trim())
                if (duplicate != null) {
                    duplicateHint = true
                    showConnect = false
                } else {
                    val conn = runCatching { Yoru.connections.add(normalized, user, pass) }
                        .onFailure { YoruMessenger.show(it.message ?: "无法安全加密保存密码，请稍后重试。") }
                        .getOrNull()
                    if (conn != null) {
                        showConnect = false
                        duplicateHint = false
                        vm.push(Screen.SharePicker(conn.id))
                    }
                }
            }
        )
    }

    menuFor?.let { conn ->
        YoruDialog(onDismiss = { menuFor = null }) {
            Text("连接", style = YoruType.SectionTitle)
            Spacer(Modifier.height(6.dp))
            Text(
                "${conn.displayName}  ·  SMB",
                style = YoruType.BodySmall.copy(color = Noir.Bone40)
            )
            Spacer(Modifier.height(20.dp))
            Hairline()
            Spacer(Modifier.height(6.dp))
            MenuAction("更换共享文件夹", enabled = true) {
                menuFor = null
                vm.push(Screen.SharePicker(conn.id))
            }
            MenuAction("删除连接", danger = true) {
                menuFor = null
                deleteFor = conn
            }
            Spacer(Modifier.height(6.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            TextAction("取消", { menuFor = null })
        }
    }

    deleteFor?.let { conn ->
        YoruDialog(onDismiss = { deleteFor = null }) {
            Text("删除连接？", style = YoruType.T7)
            Spacer(Modifier.height(10.dp))
            Text(
                "只会删除本地保存的连接信息（${conn.displayName}），不会影响服务器上的文件。",
                style = YoruType.Body.copy(color = Noir.Bone56)
            )
            Spacer(Modifier.height(22.dp))
            Hairline()
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("取消", { deleteFor = null })
                Spacer(Modifier.width(28.dp))
                TextAction("删除连接", {
                    Yoru.connections.delete(conn.id)
                    deleteFor = null
                    YoruMessenger.show("连接已删除")
                }, color = Noir.Danger)
            }
        }
    }
}

@Composable
private fun PhoneLibrary(
    vm: YoruViewModel,
    connections: List<SmbConnection>,
    duplicateHint: Boolean,
    onAdd: () -> Unit,
    onMore: (SmbConnection) -> Unit,
    onQuickFind: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = UiMetrics.gutter())
        ) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("片库", style = YoruType.T5Medium.copy(color = Noir.Bone))
                TextAction("+ 添加 SMB", onAdd, color = Noir.Champagne)
            }
            if (duplicateHint) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "已有同一台 NAS，直接在下面打开就好。",
                    style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone56)
                )
            }
            Spacer(Modifier.height(24.dp))
            LocalSourceBlock(vm)
            Spacer(Modifier.height(28.dp))
            SmbSourceBlock(vm, connections, onAdd, onMore)
            Spacer(Modifier.height(36.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            Text(
                "只保留本机与 SMB 只读浏览。",
                style = YoruType.T1.copy(color = Noir.Bone40)
            )
            Spacer(Modifier.height(28.dp))
        }
        PrimaryBottomBar(
            selected = PrimaryTab.Library,
            onSelect = { tab ->
                if (tab == PrimaryTab.Home) vm.showHome()
            },
            onSettings = { vm.push(Screen.SettingsHome) },
            onQuickFind = onQuickFind
        )
    }
}

@Composable
private fun TabletLibrary(
    vm: YoruViewModel,
    connections: List<SmbConnection>,
    recent: List<ResumeRecord>,
    duplicateHint: Boolean,
    onAdd: () -> Unit,
    onMore: (SmbConnection) -> Unit,
    onQuickFind: () -> Unit
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .widthIn(max = 1120.dp)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = UiMetrics.gutter(), vertical = Rhythm.S2)
        ) {
            Column(
                Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(end = 56.dp)
            ) {
                PrimaryTopBar(
                    selected = PrimaryTab.Library,
                    onSelect = { tab ->
                        if (tab == PrimaryTab.Home) vm.showHome()
                    },
                    onSettings = { vm.push(Screen.SettingsHome) },
                    onQuickFind = onQuickFind
                )
                if (duplicateHint) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "已有同一台 NAS，直接在下面打开就好。",
                        style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone56)
                    )
                }
                Spacer(Modifier.height(32.dp))
                LocalSourceBlock(vm)
                Spacer(Modifier.height(32.dp))
                SmbSourceBlock(vm, connections, onAdd, onMore)
                Spacer(Modifier.height(40.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))
                Text(
                    "只保留本机与 SMB 只读浏览。",
                    style = YoruType.T1.copy(color = Noir.Bone56, letterSpacing = 0.sp),
                    color = Noir.Bone40
                )
                Spacer(Modifier.height(28.dp))
            }

            Box(Modifier.width(1.dp).fillMaxHeight().background(Noir.Hairline))

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 56.dp, top = 58.dp)
            ) {
                Eyebrow("最近观看")
                Spacer(Modifier.height(16.dp))
                if (recent.isEmpty()) {
                    Text(
                        "看过的视频会出现在这里，下一次可以从上次的位置继续。",
                        style = YoruType.T2.copy(lineHeight = 20.sp),
                        color = Noir.Bone40
                    )
                } else {
                    recent.forEach { record ->
                        RecentRow(record) { vm.openResume(record) }
                        Spacer(Modifier.height(18.dp))
                    }
                }
                Spacer(Modifier.height(28.dp))
                Hairline()
                Spacer(Modifier.height(22.dp))
                Eyebrow("连接方式")
                Spacer(Modifier.height(14.dp))
                HowStep("01", "添加 NAS", "只填 IP、账号和密码")
                HowStep("02", "自动列出共享", "连上后直接选择共享文件夹")
                HowStep("03", "选目录播放", "视频上滑连播，图片进入漫画模式")
                Spacer(Modifier.height(38.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))
                Text(
                    "独享",
                    style = YoruType.T1.copy(color = Noir.Bone56, letterSpacing = 0.sp),
                    color = Noir.Bone40
                )
            }
        }
    }
}

@Composable
private fun LocalSourceBlock(vm: YoruViewModel) {
    Column {
        SectionLabel("本机  /  ON DEVICE", trailing = "01")
        Spacer(Modifier.height(12.dp))
        Pressable(
            onClick = {
                vm.push(Screen.Browser(SourceRef(SourceType.LOCAL), ""))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Noir.Surface)
                    .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("01", style = YoruType.Meta.copy(color = Noir.Champagne))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("内部存储", style = YoruType.T5)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "浏览本机上的文件，需要存储权限",
                        style = YoruType.BodySmall.copy(color = Noir.Bone40)
                    )
                }
                Icon(
                    Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Noir.Bone40,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SmbSourceBlock(
    vm: YoruViewModel,
    connections: List<SmbConnection>,
    onAdd: () -> Unit,
    onMore: (SmbConnection) -> Unit
) {
    Column {
        SectionLabel(
            "NAS  /  SMB",
            trailing = if (connections.isEmpty()) null else connections.size.toString().padStart(2, '0')
        )
        Spacer(Modifier.height(12.dp))
        if (connections.isEmpty()) {
            Pressable(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Rhythm.CornerMedium))
                        .background(Noir.Surface)
                        .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                                .background(Noir.SurfaceRaised)
                                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("NAS", style = YoruType.T1.copy(color = Noir.Bone56))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("连接一台 NAS", style = YoruType.T5)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "只需要 IP、账号和密码",
                                style = YoruType.BodySmall.copy(color = Noir.Bone40)
                            )
                        }
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = null,
                            tint = Noir.Champagne,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "连接成功后会自动列出全部共享文件夹，不需要提前填写目录。",
                        style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
                    )
                }
            }
        } else {
            connections.forEachIndexed { index, conn ->
                ConnectionRow(
                    index = index + 1,
                    conn = conn,
                    onOpen = {
                        if (conn.shareName.isNullOrBlank()) {
                            vm.push(Screen.SharePicker(conn.id))
                        } else {
                            vm.push(
                                Screen.Browser(
                                    SourceRef(SourceType.SMB, conn.id, conn.shareName),
                                    ""
                                )
                            )
                        }
                    },
                    onMore = { onMore(conn) }
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(4.dp))
            TextAction("添加另一台 NAS", onAdd, color = Noir.Champagne)
        }
    }
}

@Composable
private fun ConnectionRow(
    index: Int,
    conn: SmbConnection,
    onOpen: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(Noir.Surface)
            .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
            .padding(start = 16.dp, end = 2.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            index.toString().padStart(2, '0'),
            style = YoruType.Meta.copy(color = Noir.Champagne)
        )
        Spacer(Modifier.width(16.dp))
        Column(
            Modifier
                .weight(1f)
                .clickNoRipple(onClick = onOpen)
                .padding(vertical = 4.dp)
        ) {
            Text(
                conn.displayName,
                style = YoruType.T5,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                if (conn.hasShare) "SMB  ·  ${conn.shareName}" else "SMB  ·  连接后选择共享文件夹",
                style = YoruType.BodySmall.copy(color = Noir.Bone40),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CircleIconButton(
            icon = Icons.Outlined.MoreVert,
            contentDescription = "更多",
            onClick = onMore,
            size = 42.dp,
            iconSize = 18.dp,
            borderColor = Color.Transparent
        )
    }
}

@Composable
private fun RecentRow(record: ResumeRecord, onOpen: () -> Unit) {
    val progress = (record.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().clickNoRipple(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                record.fileName,
                style = YoruType.T5,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text("继续  →", style = YoruType.T1.copy(fontWeight = FontWeight.Medium, color = Noir.Champagne))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "看到 ${Format.duration(record.positionMs)} / ${Format.duration(record.durationMs)}",
            style = YoruType.Time.copy(color = Noir.Bone40)
        )
        Spacer(Modifier.height(8.dp))
        ProgressLine(progress = progress, modifier = Modifier.fillMaxWidth().height(2.dp))
    }
}

@Composable
private fun HowStep(index: String, title: String, desc: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Text(index, style = YoruType.Meta.copy(color = Noir.Champagne))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = YoruType.RowTitle)
            Spacer(Modifier.height(2.dp))
            Text(desc, style = YoruType.BodySmall.copy(color = Noir.Bone40))
        }
    }
}

@Composable
private fun MenuAction(
    label: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickNoRipple(enabled, onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = YoruType.Body.copy(
                color = when {
                    danger -> Noir.Danger
                    enabled -> Noir.Bone
                    else -> Noir.Bone40
                }
            )
        )
    }
}

@Composable
private fun ConnectDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, String) -> Unit
) {
    var host by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val valid = host.isNotBlank()

    YoruDialog(onDismiss = onDismiss) {
        Text("连接 NAS", style = YoruType.T7)
        Spacer(Modifier.height(8.dp))
        Text(
            "只需要地址、账号和密码，下一步会自动列出共享。",
            style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40)
        )
        Spacer(Modifier.height(20.dp))
        YoruTextField(
            label = "服务器地址",
            value = host,
            onValueChange = { host = it },
            placeholder = "192.168.1.10",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
        )
        Spacer(Modifier.height(12.dp))
        YoruTextField(
            label = "用户名",
            value = user,
            onValueChange = { user = it },
            placeholder = "留空则按访客访问",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )
        Spacer(Modifier.height(12.dp))
        YoruTextField(
            label = "密码",
            value = pass,
            onValueChange = { pass = it },
            placeholder = "••••••",
            password = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
        )
        Spacer(Modifier.height(22.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextAction("取消", onDismiss)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .border(
                        Rhythm.Hairline,
                        if (valid) Noir.Champagne.copy(alpha = 0.7f) else Noir.Bone14,
                        RoundedCornerShape(Rhythm.CornerMedium)
                    )
                    .clickNoRipple(valid) { onSubmit(host, user, pass) }
                    .padding(horizontal = 22.dp, vertical = 11.dp)
            ) {
                Text(
                    "下一步",
                    style = YoruType.Button.copy(color = if (valid) Noir.Champagne else Noir.Bone40)
                )
            }
        }
    }
}
