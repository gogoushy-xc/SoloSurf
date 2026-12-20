package com.xichen.yoru.ui.manga

import android.graphics.BitmapFactory
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.ComicSource
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.model.MediaEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * 阅读器统一的页源抽象。
 *
 * 文件夹漫画沿用现有 images 列表 + ImageCache（保留预取/校验策略）；
 * 压缩包漫画接 W1 的 ComicSource.pageFile。两种来源对阅读器呈现同一接口，
 * 用毕必须 [close]（文件夹空操作，压缩包释放 ComicSource）。
 */
interface PageSource : Closeable {
    val title: String
    val pageCount: Int
    fun pageName(index: Int): String
    suspend fun pageFile(index: Int): File
    override fun close() {}
}

/** 文件夹漫画：页序由浏览器传入的有序 images 决定（自然排序），取页走 ImageCache。 */
class FolderPageSource(
    private val images: List<MediaEntry>,
    override val title: String
) : PageSource {
    override val pageCount: Int get() = images.size
    override fun pageName(index: Int): String = images[index].name
    override suspend fun pageFile(index: Int): File = Yoru.imageCache.fileFor(images[index])
}

/** 压缩包漫画：委托 ComicSource，close 时释放整包索引与解压句柄。 */
class ArchivePageSource(private val source: ComicSource) : PageSource {
    override val title: String get() = source.title
    override val pageCount: Int get() = source.pageCount
    override fun pageName(index: Int): String = source.pageName(index)
    override suspend fun pageFile(index: Int): File = source.pageFile(index)
    override fun close() = source.close()
}

/** 只解文件头拿宽高比，供条漫按原比例占位；拿不到时回退 0.7，避免布局塌成一条线。 */
suspend fun pageRatio(file: File): Float = withContext(Dispatchers.IO) {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    if (options.outWidth > 0 && options.outHeight > 0) {
        (options.outWidth.toFloat() / options.outHeight.toFloat()).coerceIn(0.15f, 3f)
    } else {
        0.7f
    }
}

/**
 * 错误文案出口（docs/05 §4）。
 *
 * 压缩层的具体场景（损坏/加密/空包/超限/单页失败）由 W1 抛 SourceException 时带上中文 message，
 * 这里只负责取标题与原因，不吞异常、不改写原因。空包单独走空态。
 */
object ComicErrors {
    fun openTitle(archive: Boolean): String = if (archive) "无法打开压缩包" else "无法打开漫画"
    fun reason(e: Throwable): String = when (e) {
        is SourceException -> e.message
        else -> e.message?.takeIf { it.isNotBlank() } ?: "读取出错，可以重试，或先返回上一层。"
    }
    const val PAGE_FAILED = "这一页加载失败。"
    const val EMPTY_ARCHIVE = "压缩包里没有可读取的图片。"
    const val EMPTY_FOLDER = "目录里没有图片。"
}