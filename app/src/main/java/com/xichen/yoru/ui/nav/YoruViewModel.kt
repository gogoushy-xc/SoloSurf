package com.xichen.yoru.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.Sources
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 导航栈：首页与资料库各一条，互不干扰。
 *
 * 顶部两个分段是真正的 tab——切换只改 [activeTab]，不动任何 entries，
 * 所以另一侧的目录深度、滚动位置、搜索词原样保留。
 * 对外 API 与单栈时完全一致，页面里 47 处 push 调用不需要知道这次改动。
 */
class YoruViewModel : ViewModel() {
    private val homeStack = mutableStateListOf<NavEntry>()
    private val libraryStack = mutableStateListOf<NavEntry>()
    private var nextId = 1L

    var activeTab by mutableStateOf(TabId.HOME)
        private set

    /**
     * 页面出栈时由 YoruRoot 注册，用来释放 rememberSaveableStateHolder 里那份状态。
     * 不释放的话，翻过越多目录常驻状态越多。
     */
    var onEntryRemoved: ((Long) -> Unit)? = null
    private val pendingRemovedIds = LinkedHashSet<Long>()
    private var resumeJob: Job? = null

    fun drainPendingRemovedIds(): List<Long> = synchronized(pendingRemovedIds) {
        val copy = pendingRemovedIds.toList()
        pendingRemovedIds.clear()
        copy
    }

    fun markEntryRemovedCleaned(id: Long) {
        synchronized(pendingRemovedIds) { pendingRemovedIds.remove(id) }
    }

    private fun notifyEntryRemoved(id: Long) {
        synchronized(pendingRemovedIds) { pendingRemovedIds.add(id) }
        onEntryRemoved?.invoke(id)
    }

    /** 当前 tab 的栈。读它会同时订阅 [activeTab] 与列表内容。 */
    val stack: SnapshotStateList<NavEntry>
        get() = if (activeTab == TabId.HOME) homeStack else libraryStack

    /**
     * 小窗的来源页快照：enterMini 时记录（含当时的页码/下标与所属 tab），
     * 恢复全屏时压回同一 tab 的栈顶。小窗本身不在导航栈内（docs/05 §5）。
     */
    private var miniReturn: MiniReturn? = null

    private data class MiniReturn(val tab: TabId, val screen: Screen)

    init {
        homeStack.add(NavEntry(nextId++, Screen.Home, TabId.HOME))
        libraryStack.add(NavEntry(nextId++, Screen.Library, TabId.LIBRARY))
    }

    val current: Screen get() = stack.last().screen

    fun push(screen: Screen) {
        stack.add(NavEntry(nextId++, screen, activeTab))
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        dropAbove(stack.size - 2)
        return true
    }

    /** 只从当前 tab 的栈里移除，并把 id 交给 UI 释放保存态。 */
    private fun dropAbove(index: Int) {
        while (stack.size > index + 1) {
            val removed = stack.removeAt(stack.lastIndex)
            notifyEntryRemoved(removed.id)
        }
    }

    /** 返回键是否还有事可做：栈内还有上级，或停在资料库根（要退回首页 tab）。 */
    fun canGoBack(): Boolean = stack.size > 1 || activeTab != TabId.HOME

    /**
     * 系统返回：先退当前栈，栈到底了就退回首页 tab。
     * 排在页面级 BackHandler（阅读器缩图 / 浏览器退出模式 / 播放器关面板）之后。
     */
    fun back(): Boolean {
        if (pop()) return true
        if (activeTab != TabId.HOME) {
            activeTab = TabId.HOME
            return true
        }
        return false
    }

    /**
     * 返回上一级：当前栈里已有同来源的父目录就直接出栈，避免 A → A/B → A 重复压栈；
     * 从首页/收藏直达深层目录时栈里没有父目录，补压一次以保证父目录仍可达。
     */
    fun upOneLevel(source: SourceRef, parentPath: String) {
        val target = stack.indexOfLast { entry ->
            val s = entry.screen
            s is Screen.Browser && s.source == source && s.path == parentPath
        }
        if (target >= 0 && target < stack.lastIndex) {
            dropAbove(target)
        } else {
            push(Screen.Browser(source, parentPath))
        }
    }

    /** 面包屑直达：回到栈里最近的同来源同路径浏览器页，不新增页面。 */
    fun popToBrowser(source: SourceRef, path: String): Boolean {
        val target = stack.indexOfLast { entry ->
            val s = entry.screen
            s is Screen.Browser && s.source == source && s.path == path
        }
        if (target < 0 || target == stack.lastIndex) return false
        dropAbove(target)
        return true
    }

    /**
     * 选定新的 SMB 共享后替换当前栈顶的 SharePicker 以及同一连接的连续旧 Browser 页，
     * 避免从深层目录「换共享」后按返回退回旧共享目录。
     */
    fun openSmbShare(connectionId: String, shareName: String) {
        if (stack.lastOrNull()?.screen is Screen.SharePicker) {
            pop()
        }
        while (stack.size > 1) {
            val top = stack.last().screen
            if (top is Screen.Browser && top.source.type == SourceType.SMB && top.source.connectionId == connectionId) {
                pop()
            } else {
                break
            }
        }
        push(Screen.Browser(SourceRef(SourceType.SMB, connectionId, shareName), ""))
    }

    /** 清空两条栈，各自回到根页面。 */
    fun resetToHome() {
        homeStack.forEach { notifyEntryRemoved(it.id) }
        libraryStack.forEach { notifyEntryRemoved(it.id) }
        homeStack.clear()
        libraryStack.clear()
        homeStack.add(NavEntry(nextId++, Screen.Home, TabId.HOME))
        libraryStack.add(NavEntry(nextId++, Screen.Library, TabId.LIBRARY))
        activeTab = TabId.HOME
    }

    /** 顶部分段「首页」：切换到首页栈，不弹出任何页面。 */
    fun showHome() {
        activeTab = TabId.HOME
    }

    /** 顶部分段「资料库」：切换到资料库栈，保留上次停留的目录。 */
    fun showLibrary() {
        activeTab = TabId.LIBRARY
    }

    /**
     * 从播放器/Feed 进小窗：controller 切 MINI（播放不中断），
     * 导航回进入前的页面。[returnTo] 由页面带上实时下标/位置快照。
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun enterMini(returnTo: Screen) {
        if (Yoru.playback.mode.value != com.xichen.yoru.player.PlayMode.FULLSCREEN) return
        miniReturn = MiniReturn(activeTab, returnTo)
        val (list, index) = when (returnTo) {
            is Screen.Feed -> returnTo.videos to returnTo.startIndex
            is Screen.Player -> returnTo.playlist to returnTo.startIndex
            else -> emptyList<com.xichen.yoru.model.MediaEntry>() to 0
        }
        Yoru.playback.setMiniPlaylist(list, index)
        Yoru.playback.enterMini()
        pop()
        // 从信息流上的完整播放器进小窗时，也把信息流弹出。
        // 否则底下的 Feed 一露出来就会把小窗收编回全屏。
        if (returnTo is Screen.Player && returnTo.fromFeed) {
            if (stack.lastOrNull()?.screen is Screen.Feed) pop()
        }
    }

    /** 小窗双击/恢复键：展开回完整播放器，回到来源页所在的 tab。 */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun restoreMini() {
        val snapshot = miniReturn
        miniReturn = null
        if (snapshot == null) return
        if (Yoru.playback.mode.value != com.xichen.yoru.player.PlayMode.MINI) return
        // 用户可能已经切到另一个 tab，恢复全屏时回到它原来所属的那条栈。
        activeTab = snapshot.tab
        val target = snapshot.screen
        val index = Yoru.playback.miniPlaylistIndex()
        val patched = when (target) {
            is Screen.Feed -> if (target.videos.isEmpty()) target else {
                target.copy(startIndex = index.coerceIn(0, target.videos.lastIndex))
            }
            is Screen.Player -> if (target.playlist.isEmpty()) target else {
                target.copy(
                    startIndex = index.coerceIn(0, target.playlist.lastIndex),
                    startPositionMs = Yoru.playback.player.currentPosition
                )
            }
            else -> target
        }
        Yoru.playback.restoreFullscreen()
        push(patched)
    }

    /** 小窗被关闭/另一视频接管后，来源页快照作废。 */
    fun clearMiniReturn() {
        miniReturn = null
    }

    /** 首页「上次看到」直接进入完整播放器，并从历史位置继续。 */
    fun openResume(record: ResumeRecord) {
        clearMiniReturn()
        val originTab = activeTab
        val originTopId = stack.last().id
        resumeJob?.cancel()
        resumeJob = viewModelScope.launch {
            val dir = Sources.parentOf(record.source, record.path)
            val videos = try {
                Sources.forRef(record.source)
                    .list(dir)
                    .filter { it.kind == MediaKind.VIDEO }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YoruMessenger.show(e.message ?: "无法读取上次的视频。")
                return@launch
            }
            // 等待期间用户已切 tab 或跳转其他页面，则放弃压栈避免串页。
            if (activeTab != originTab || stack.last().id != originTopId) return@launch
            val currentEntry = videos.firstOrNull { it.uri == record.mediaUri }
                ?: MediaEntry(
                    name = record.fileName,
                    path = record.path,
                    isDirectory = false,
                    sizeBytes = 0,
                    kind = MediaKind.VIDEO,
                    uri = record.mediaUri
                )
            val playlist = if (videos.any { it.uri == record.mediaUri }) videos else videos + currentEntry
            val index = playlist.indexOfFirst { it.uri == record.mediaUri }.coerceAtLeast(0)
            push(
                Screen.Player(
                    source = record.source,
                    dirPath = dir,
                    playlist = playlist,
                    startIndex = index,
                    startPositionMs = record.positionMs,
                    fromFeed = false
                )
            )
        }
    }

    fun playFromLibrary(record: ResumeRecord) = openResume(record)

    fun openFeed(
        source: com.xichen.yoru.model.SourceRef,
        dirPath: String,
        videos: List<MediaEntry>,
        startIndex: Int
    ) {
        if (videos.isEmpty()) return
        clearMiniReturn()
        push(Screen.Feed(source, dirPath, videos, startIndex.coerceIn(0, videos.lastIndex)))
    }

    fun openPlayerFromFeed(
        source: SourceRef,
        dirPath: String,
        videos: List<MediaEntry>,
        index: Int,
        positionMs: Long
    ) {
        // Feed→播放器若正是小窗里的同一文件，controller 会直接复用；来源页快照不再需要。
        clearMiniReturn()
        push(
            Screen.Player(
                source = source,
                dirPath = dirPath,
                playlist = videos,
                startIndex = index.coerceIn(0, videos.lastIndex),
                startPositionMs = positionMs,
                fromFeed = true
            )
        )
    }

    fun imageSourceLabel(type: SourceType): String = when (type) {
        SourceType.LOCAL -> "LOCAL"
        SourceType.SMB -> "SMB"
    }
}
