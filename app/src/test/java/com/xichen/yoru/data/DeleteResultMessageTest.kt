package com.xichen.yoru.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteResultMessageTest {

    @Test
    fun `全部成功只报删除数`() {
        assertEquals(
            "已删除 3 项",
            deleteResultMessage(cancelled = false, cancelledDeleted = 0, failure = null, summary = DeleteSummary(3, 0))
        )
    }

    @Test
    fun `部分失败要把失败数说清楚`() {
        assertEquals(
            "已删除 4 项，2 项失败",
            deleteResultMessage(cancelled = false, cancelledDeleted = 0, failure = null, summary = DeleteSummary(4, 2, "权限不足"))
        )
    }

    @Test
    fun `整体失败优先于统计`() {
        assertEquals(
            "删除失败：SMB 会话已关闭",
            deleteResultMessage(false, 0, "SMB 会话已关闭", DeleteSummary(1, 0))
        )
    }

    @Test
    fun `取消用取消前的进度而不是 summary`() {
        // summary 在取消路径上是 null，此时只有 lastProgress 可信。
        assertEquals(
            "已取消，删除了 7 项",
            deleteResultMessage(cancelled = true, cancelledDeleted = 7, failure = null, summary = null)
        )
    }

    @Test
    fun `summary 缺失时按 0 项处理`() {
        assertEquals(
            "已删除 0 项",
            deleteResultMessage(false, 0, null, null)
        )
    }
}
