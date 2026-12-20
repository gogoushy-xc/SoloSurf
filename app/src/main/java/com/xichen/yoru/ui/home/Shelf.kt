package com.xichen.yoru.ui.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.SmbAccess
import com.xichen.yoru.data.Sources
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** 书架上的一本续读漫画：首页首屏直接由本地 ComicRecord 瞬时渲染，点击时再按需解析目录或压缩包。 */
data class ShelfBook(
    val title: String,
    val source: SourceRef,
    val dirPath: String,
    val images: List<MediaEntry>,
    val page: Int,
    val pageCount: Int,
    val cover: File?,
    /** 非空表示压缩包漫画，点击时交给 Screen.Manga 的 archive 通道。 */
    val archive: MediaEntry? = null,
    /** 仅首屏懒加载占位使用：记录原始压缩包路径，用户点击时再回父目录取回 entry。 */
    val archivePath: String? = null
) {
    val total: Int get() = if (images.isNotEmpty()) images.size else pageCount
    val isArchiveBook: Boolean get() = archive != null || !archivePath.isNullOrBlank()
    val needsResolve: Boolean get() = if (isArchiveBook) archive == null else images.isEmpty()
}

/**
 * 零网络首屏书架构造（纯本地元数据，不触发任何 SMB / 磁盘列目录）：
 * 既让首页冷启动秒开，也避免反复唤醒 NAS 机械盘。
 */
fun buildInstantShelfBooks(
    records: List<ComicRecord>,
    limit: Int = 6
): List<ShelfBook> {
    if (limit <= 0 || records.isEmpty()) return emptyList()
    val books = ArrayList<ShelfBook>(minOf(limit, records.size))
    val seen = HashSet<String>()
    for (record in records) {
        if (books.size >= limit) break
        val source = SourceRef(record.sourceType, record.connectionId, record.shareName)
        val dedupKey = dirKey(source, record.path)
        if (!seen.add(dedupKey)) continue
        val safeTotal = record.pageCount.coerceAtLeast(1)
        val safePage = record.page.coerceIn(0, safeTotal - 1)
        val dirPath = if (record.archive) record.path.substringBeforeLast('/', "") else record.path
        books.add(
            ShelfBook(
                title = record.title.ifBlank {
                    record.path.substringAfterLast('/').ifBlank { "漫画" }
                },
                source = source,
                dirPath = dirPath,
                images = emptyList(),
                page = safePage,
                pageCount = safeTotal,
                cover = null,
                archive = null,
                archivePath = if (record.archive) record.path else null
            )
        )
    }
    return books
}

/**
 * 用户真正点击某本续读书时，再按需解析其图片列表或压缩包 entry。
 */
suspend fun resolveShelfBookForOpen(book: ShelfBook): ShelfBook? = withContext(Dispatchers.IO) {
    if (!book.needsResolve) return@withContext book
    try {
        if (book.isArchiveBook) {
            val targetPath = book.archivePath ?: return@withContext null
            val parent = targetPath.substringBeforeLast('/', "")
            val entry = Sources.forRef(book.source).list(parent)
                .firstOrNull { !it.isDirectory && it.path == targetPath }
                ?: return@withContext null
            book.copy(dirPath = parent, archive = entry)
        } else {
            val images = Sources.forRef(book.source).list(book.dirPath)
                .filter { it.kind == MediaKind.IMAGE }
            if (images.isEmpty()) return@withContext null
            book.copy(
                images = images,
                page = book.page.coerceIn(0, images.lastIndex),
                pageCount = images.size
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

/**
 * 保留兼容的完整解析接口（仅用于需要预解全部目录的调用方）。
 */
suspend fun resolveShelfBooks(
    records: List<ComicRecord>,
    progress: Map<String, Int>,
    limit: Int = 3
): List<ShelfBook> = withContext(Dispatchers.IO) {
    val books = ArrayList<ShelfBook>(limit)
    val seen = HashSet<String>()
    for (record in records) {
        if (books.size >= limit) break
        currentCoroutineContext().ensureActive()
        val book = try {
            resolveRecord(record)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (book != null && seen.add(dirKey(book.source, book.archive?.path ?: book.dirPath))) books.add(book)
    }
    for ((key, page) in progress) {
        if (books.size >= limit) break
        currentCoroutineContext().ensureActive()
        val uri = key.removePrefix("page:")
        if (!uri.contains("://")) continue
        val book = try {
            resolveLegacyBook(uri, page)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (book != null && seen.add(dirKey(book.source, book.archive?.path ?: book.dirPath))) books.add(book)
    }
    books
}

private fun dirKey(source: SourceRef, dirPath: String): String =
    "${source.type}|${source.connectionId}|${source.shareName}|$dirPath"

private suspend fun resolveRecord(record: ComicRecord): ShelfBook? {
    val source = SourceRef(record.sourceType, record.connectionId, record.shareName)
    if (record.archive) {
        val parent = record.path.substringBeforeLast('/', "")
        val entry = Sources.forRef(source).list(parent)
            .firstOrNull { !it.isDirectory && it.path == record.path }
            ?: return null
        return ShelfBook(
            title = record.title,
            source = source,
            dirPath = parent,
            images = emptyList(),
            page = record.page.coerceIn(0, (record.pageCount - 1).coerceAtLeast(0)),
            pageCount = record.pageCount,
            cover = null,
            archive = entry,
            archivePath = record.path
        )
    }
    val images = Sources.forRef(source).list(record.path).filter { it.kind == MediaKind.IMAGE }
    if (images.isEmpty()) return null
    return ShelfBook(
        title = record.title,
        source = source,
        dirPath = record.path,
        images = images,
        page = record.page.coerceIn(0, images.lastIndex),
        pageCount = images.size,
        cover = null
    )
}

private suspend fun resolveLegacyBook(firstImageUri: String, page: Int): ShelfBook? {
    val source: SourceRef
    val dirPath: String
    if (firstImageUri.startsWith("file://")) {
        val path = Uri.parse(firstImageUri).path ?: return null
        dirPath = path.substringBeforeLast('/', "")
        if (dirPath.isBlank()) return null
        source = SourceRef(SourceType.LOCAL)
    } else {
        val target = SmbAccess.parse(firstImageUri) ?: return null
        dirPath = target.path.substringBeforeLast('/', "")
        source = SourceRef(SourceType.SMB, target.connection.id, target.share)
    }

    val images = Sources.forRef(source).list(dirPath).filter { it.kind == MediaKind.IMAGE }
    if (images.isEmpty()) return null
    val title = dirPath.substringAfterLast('/').ifBlank {
        if (source.type == SourceType.SMB) source.shareName ?: "漫画" else "漫画"
    }
    return ShelfBook(
        title = title,
        source = source,
        dirPath = dirPath,
        images = images,
        page = page.coerceIn(0, images.lastIndex),
        pageCount = images.size,
        cover = null
    )
}

/** 续读列表：每本一行，书脊色条 + 书名 + 页码 + 百分比。 */
@Composable
internal fun ShelfSection(
    books: List<ShelfBook>,
    onOpen: (ShelfBook) -> Unit,
    openingKey: String? = null
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        books.forEach { book ->
            val key = book.archivePath ?: book.dirPath
            BookCard(
                book = book,
                opening = openingKey == key,
                modifier = Modifier.fillMaxWidth(),
                onOpen = onOpen
            )
        }
    }
}

@Composable
private fun BookCard(
    book: ShelfBook,
    opening: Boolean,
    modifier: Modifier,
    onOpen: (ShelfBook) -> Unit
) {
    val progress = if (book.total > 0) {
        ((book.page + 1).toFloat() / book.total.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val pct = (progress * 100f).toInt()
    val shape = RoundedCornerShape(Rhythm.CornerSmall)
    Pressable(onClick = { onOpen(book) }, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Noir.Surface)
                .border(Rhythm.Hairline, Noir.Hairline, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Noir.Champagne)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    book.title,
                    style = YoruType.T4.copy(color = Noir.Bone),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (opening) "正在打开…" else "${book.page + 1} / ${book.total} 页",
                    style = YoruType.Time.copy(color = if (opening) Noir.Champagne else Noir.Bone40)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text("$pct%", style = YoruType.Time.copy(color = Noir.Bone56))
        }
    }
}
