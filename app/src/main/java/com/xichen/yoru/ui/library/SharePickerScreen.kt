package com.xichen.yoru.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.LocalNetworkAccess
import com.xichen.yoru.data.SmbSource
import com.xichen.yoru.data.SourceErrorKind
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.data.StorageAccess
import com.xichen.yoru.model.SmbConnection
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.BackButton
import com.xichen.yoru.ui.components.Eyebrow
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.YoruError
import com.xichen.yoru.ui.components.YoruLoading
import com.xichen.yoru.ui.components.YoruTextField
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Failures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SharePickerScreen(vm: YoruViewModel, screen: Screen.SharePicker) {
    val context = LocalContext.current
    val connections by Yoru.connections.connections.collectAsStateWithLifecycle()
    val connection = remember(screen.connectionId, connections) {
        connections.firstOrNull { it.id == screen.connectionId }
    }

    var shares by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<SourceException?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var manual by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshKey++ }

    val openShare: (String) -> Unit = { share ->
        val conn = connection
        val cleanShare = share.trim('/')
        if (conn != null && cleanShare.isNotEmpty()) {
            Yoru.connections.updateShare(conn.id, cleanShare)
            vm.openSmbShare(conn.id, cleanShare)
        }
    }

    LaunchedEffect(screen.connectionId, refreshKey) {
        val conn = connection
        if (conn == null) {
            loading = false
            error = SourceException(SourceErrorKind.NOT_FOUND, "连接信息已不存在，请重新添加 NAS。")
            return@LaunchedEffect
        }
        if (!LocalNetworkAccess.has(context)) {
            blocked = true
            loading = false
            return@LaunchedEffect
        }
        blocked = false
        loading = true
        error = null
        try {
            shares = withContext(Dispatchers.IO) { SmbSource(conn).listShares() }
        } catch (e: SourceException) {
            error = e
            shares = emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Failures.log("SharePicker·枚举共享", e)
            error = SourceException(SourceErrorKind.UNKNOWN, e.message ?: "无法读取共享列表。", e)
            shares = emptyList()
        } finally {
            loading = false
        }
    }

    Box(Modifier.fillMaxSize().background(Noir.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 48.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BackButton { vm.pop() }
                    Spacer(Modifier.weight(1f))
                    TextAction(
                        "刷新",
                        { refreshKey++ },
                        color = if (loading) Noir.Bone40 else Noir.Bone56
                    )
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .padding(horizontal = UiMetrics.gutter())
                ) {
                    Spacer(Modifier.height(14.dp))
                    Eyebrow("共享文件夹")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "选择共享文件夹",
                        style = YoruType.ScreenTitle.copy(lineHeight = 24.sp),
                        letterSpacing = 0.sp
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        connection?.host ?: screen.connectionId,
                        style = YoruType.Time.copy(color = Noir.Bone40),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    Hairline()

                    Spacer(Modifier.height(20.dp))
                    when {
                        blocked -> {
                            Box(Modifier.fillMaxWidth().padding(vertical = 50.dp), contentAlignment = Alignment.Center) {
                                YoruError(
                                    title = "需要本地网络权限",
                                    reason = "Android 17 起访问 SMB 等局域网设备需要「访问本地网络设备」权限。请在系统弹窗中允许后重试。",
                                    retryLabel = "去授权",
                                    onRetry = { permissionLauncher.launch(LocalNetworkAccess.permissionName()) },
                                    secondaryLabel = "重试",
                                    onSecondary = { refreshKey++ }
                                )
                            }
                        }
                        loading -> {
                            Box(Modifier.fillMaxWidth().padding(vertical = 70.dp), contentAlignment = Alignment.Center) {
                                YoruLoading("正在读取共享文件夹…")
                            }
                        }
                        error != null -> {
                            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                                YoruError(
                                    title = "读取共享文件夹失败",
                                    reason = error!!.message,
                                    onRetry = { refreshKey++ },
                                    secondaryLabel = "手动输入共享名",
                                    onSecondary = { manual = true }
                                )
                            }
                        }
                        shares.isEmpty() -> {
                            Box(Modifier.fillMaxWidth().padding(vertical = 50.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "没有发现可访问的共享文件夹",
                                        style = YoruType.SectionTitle
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "请检查账号是否有权限，或手动输入共享名。",
                                        style = YoruType.BodySmall.copy(
                                            color = Noir.Bone40,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 16.sp
                                        )
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    TextAction("手动输入共享名", { manual = true })
                                }
                            }
                        }
                        else -> {
                            Text(
                                "共 ${shares.size} 个共享  ·  选择后进入目录",
                                style = YoruType.BodySmall.copy(color = Noir.Bone40)
                            )
                            Spacer(Modifier.height(16.dp))
                            shares.forEachIndexed { index, share ->
                                ShareRow(index + 1, share) { openShare(share) }
                                Spacer(Modifier.height(8.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            TextAction("手动输入共享名", { manual = true })
                        }
                    }

                    if (!loading) {
                        Spacer(Modifier.height(40.dp))
                        Hairline()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "连接成功后自动列出共享  ·  不需要提前填写目录",
                            style = YoruType.T1.copy(color = Noir.Bone56, letterSpacing = 0.sp),
                            color = Noir.Bone40
                        )
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }

    if (manual) {
        ManualShareDialog(
            host = connection?.host.orEmpty(),
            onDismiss = { manual = false },
            onSubmit = { share ->
                manual = false
                openShare(share)
            }
        )
    }
}

@Composable
private fun ShareRow(index: Int, name: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
            .clickNoRipple(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            index.toString().padStart(2, '0'),
            style = YoruType.Meta.copy(color = Noir.Champagne)
        )
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(Noir.SurfaceRaised)
                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Folder,
                contentDescription = null,
                tint = Noir.Bone56,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            name,
            style = YoruType.T5,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = Noir.Bone26,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ManualShareDialog(
    host: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val valid = name.trim('/').isNotBlank()
    YoruDialog(onDismiss = onDismiss) {
        Text("共享文件夹", style = YoruType.T7)
        Spacer(Modifier.height(7.dp))
        Text(host, style = YoruType.Time.copy(color = Noir.Bone40))
        Spacer(Modifier.height(20.dp))
        YoruTextField(
            label = "共享名称（如 video）",
            value = name,
            onValueChange = { name = it },
            placeholder = "video",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
        )
        Spacer(Modifier.height(22.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction("取消", onDismiss)
            Spacer(Modifier.width(26.dp))
            TextAction(
                "使用此共享",
                { if (valid) onSubmit(name.trim('/')) },
                color = if (valid) Noir.Champagne else Noir.Bone40
            )
        }
    }
}
