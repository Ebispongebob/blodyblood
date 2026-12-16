package com.blodyblood.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun `解析带可选 v 前缀的版本标签`() {
        assertEquals(AppVersion(1, 0, 0), AppVersionParser.parse("1.0.0"))
        assertEquals(AppVersion(1, 1, 0), AppVersionParser.parse("v1.1.0"))
        assertEquals(AppVersion(2, 10, 3), AppVersionParser.parse("V2.10.3"))
        assertEquals(AppVersion(1, 2, 0), AppVersionParser.parse(" v1.2 "))
    }

    @Test
    fun `非法版本标签返回空`() {
        assertNull(AppVersionParser.parse(""))
        assertNull(AppVersionParser.parse("v"))
        assertNull(AppVersionParser.parse("1"))
        assertNull(AppVersionParser.parse("1.0.0.1"))
        assertNull(AppVersionParser.parse("v1.0.0-beta"))
        assertNull(AppVersionParser.parse("v1.a.0"))
        assertNull(AppVersionParser.parse("vv1.0.0"))
    }

    @Test
    fun `按数字段比较主次修订版本号`() {
        assertEquals(true, AppVersionParser.isNewer("v1.1.0", "1.0.0"))
        assertEquals(true, AppVersionParser.isNewer("v1.10.0", "1.2.9"))
        assertEquals(true, AppVersionParser.isNewer("2.0.0", "1.9.9"))
        assertEquals(true, AppVersionParser.isNewer("v1.0.1", "1.0.0"))
        assertEquals(false, AppVersionParser.isNewer("v1.0.0", "1.0.0"))
        assertEquals(false, AppVersionParser.isNewer("v1.0.0", "1.1.0"))
        assertEquals(false, AppVersionParser.isNewer("v0.9.9", "1.0.0"))
        assertNull(AppVersionParser.isNewer("invalid", "1.0.0"))
        assertNull(AppVersionParser.isNewer("v1.1.0", "invalid"))
    }

    @Test
    fun `格式化安装包大小`() {
        assertEquals("未知", formatFileSize(0L))
        assertEquals("未知", formatFileSize(-1L))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1.5 KB", formatFileSize(1536L))
        assertEquals("18.3 MB", formatFileSize((18.3 * 1024 * 1024).toLong()))
        assertTrue(formatFileSize(2L * 1024 * 1024 * 1024).endsWith("GB"))
        assertFalse(formatFileSize(1024L).endsWith(" B"))
    }
}
