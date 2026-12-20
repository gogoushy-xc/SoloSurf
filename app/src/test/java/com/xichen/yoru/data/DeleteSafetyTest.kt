package com.xichen.yoru.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeleteSafetyTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `SMB 删除拒绝空白、根目录与目录穿越路径`() {
        assertFalse(DeleteSafety.isSafeSmbDeletePath(""))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("   "))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("/"))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("\\"))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("///"))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("."))
        assertFalse(DeleteSafety.isSafeSmbDeletePath(".."))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("movies/../secret.mp4"))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("movies\\..\\secret.mp4"))
        assertFalse(DeleteSafety.isSafeSmbDeletePath("movies/./a.mp4"))
    }

    @Test
    fun `SMB 删除允许正常子路径`() {
        assertTrue(DeleteSafety.isSafeSmbDeletePath("movie.mp4"))
        assertTrue(DeleteSafety.isSafeSmbDeletePath("movies/2026/ep01.mkv"))
        assertTrue(DeleteSafety.isSafeSmbDeletePath("/movies/2026/ep01.mkv"))
        assertTrue(DeleteSafety.isSafeSmbDeletePath("movies/v1..2/ep.mkv"))
    }

    @Test
    fun `本机删除拒绝根目录本身与越界目录`() {
        val root = temp.newFolder("storage")
        val inside = File(root, "Movies/clip.mp4").apply {
            parentFile?.mkdirs()
            writeText("ok")
        }
        val outside = temp.newFile("outside.mp4")
        val siblingPrefix = temp.newFolder("storage_backup")
        val siblingFile = File(siblingPrefix, "a.mp4").apply { writeText("ok") }
        val traversal = File(root, "../outside.mp4")

        assertTrue(DeleteSafety.isSafeLocalDeleteTarget(root, inside))
        assertFalse(DeleteSafety.isSafeLocalDeleteTarget(root, root))
        assertFalse(DeleteSafety.isSafeLocalDeleteTarget(root, outside))
        assertFalse(DeleteSafety.isSafeLocalDeleteTarget(root, siblingFile))
        assertFalse(DeleteSafety.isSafeLocalDeleteTarget(root, traversal))
    }
}
