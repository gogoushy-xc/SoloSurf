package com.xichen.yoru.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteRulesTest {

    private val local = SourceRef(SourceType.LOCAL)
    private val nas = SourceRef(SourceType.SMB, "conn-1", "media")

    private fun item(id: String, addedAt: Long) = FavoriteFolder(id = id, addedAt = addedAt)

    @Test
    fun `同一来源同一路径 key 稳定`() {
        assertEquals(
            FavoriteRules.key(nas, "动画/2026"),
            FavoriteRules.key(SourceRef(SourceType.SMB, "conn-1", "media"), "动画/2026")
        )
    }

    @Test
    fun `不同来源同一路径视为两条收藏`() {
        val a = FavoriteRules.key(local, "动画")
        val b = FavoriteRules.key(nas, "动画")
        assertTrue(a != b)
    }

    @Test
    fun `连接或共享不同视为两条收藏`() {
        val a = FavoriteRules.key(nas, "动画")
        val b = FavoriteRules.key(SourceRef(SourceType.SMB, "conn-2", "media"), "动画")
        val c = FavoriteRules.key(SourceRef(SourceType.SMB, "conn-1", "backup"), "动画")
        assertTrue(a != b)
        assertTrue(a != c)
    }

    @Test
    fun `根目录路径 key 稳定且可识别`() {
        assertEquals("LOCAL|null|null|", FavoriteRules.key(local, ""))
        assertEquals("SMB|conn-1|media|", FavoriteRules.key(nas, ""))
    }

    @Test
    fun `重复收藏合并为一条且保留较新记录`() {
        val old = item("k1", 100L)
        val incoming = item("k1", 200L)
        val merged = FavoriteRules.merge(listOf(old, item("k2", 150L)), incoming)
        assertEquals(2, merged.size)
        assertEquals("k1", merged.first().id)
        assertEquals(200L, merged.first().addedAt)
    }

    @Test
    fun `按添加时间倒序`() {
        val merged = FavoriteRules.merge(
            listOf(item("old", 10L)),
            item("new", 999L)
        )
        assertEquals(listOf("new", "old"), merged.map { it.id })
    }

    @Test
    fun `超出上限裁掉最旧`() {
        val current = (1..5).map { item("k$it", it.toLong()) }
        val merged = FavoriteRules.merge(current, item("k6", 6L), limit = 3)
        assertEquals(listOf("k6", "k5", "k4"), merged.map { it.id })
    }

    @Test
    fun `文件夹名取路径末段`() {
        assertEquals("2026", FavoriteRules.folderName(nas, "动画/2026"))
        assertEquals("2026", FavoriteRules.folderName(nas, "/动画/2026/"))
    }

    @Test
    fun `根目录退回可识别的来源名`() {
        assertEquals("内部存储", FavoriteRules.folderName(local, ""))
        assertEquals("media", FavoriteRules.folderName(nas, ""))
        assertEquals("NAS 根目录", FavoriteRules.folderName(SourceRef(SourceType.SMB, "c", null), ""))
    }

    @Test
    fun `来源标签区分本机与 NAS`() {
        assertEquals("本机", FavoriteRules.sourceLabel(local, null))
        assertEquals("NAS · 极空间", FavoriteRules.sourceLabel(nas, "极空间"))
        assertEquals("NAS", FavoriteRules.sourceLabel(nas, null))
    }

    @Test
    fun `失效标记可增删且不重复`() {
        val marked = FavoriteRules.markInvalid(FavoriteRules.markInvalid(emptySet(), "k1"), "k1")
        assertEquals(setOf("k1"), marked)
        assertTrue(FavoriteRules.clearInvalid(marked, "k1").isEmpty())
        assertFalse(FavoriteRules.markInvalid(marked, " ").contains(" "))
    }

    @Test
    fun `重启后 JSON 往返能完整还原来源与路径`() {
        val gson = Gson()
        val type = object : TypeToken<List<FavoriteFolder>>() {}.type
        val item = FavoriteFolder(
            id = FavoriteRules.key(nas, "动画/2026"),
            sourceType = SourceType.SMB,
            connectionId = "conn-1",
            shareName = "media",
            path = "动画/2026",
            label = "2026",
            sourceLabel = "NAS · 极空间",
            displayPath = "/动画/2026",
            addedAt = 1_700_000_000_000L
        )
        val restored: List<FavoriteFolder> = gson.fromJson(gson.toJson(listOf(item)), type)
        assertEquals(1, restored.size)
        val r = restored.first()
        assertEquals(item.id, r.id)
        assertEquals(SourceType.SMB, r.sourceType)
        assertEquals(item.source, r.source)
        assertEquals("动画/2026", r.path)
        assertEquals("2026", r.label)
        assertEquals("NAS · 极空间", r.sourceLabel)
        assertEquals(1_700_000_000_000L, r.addedAt)
    }
}
