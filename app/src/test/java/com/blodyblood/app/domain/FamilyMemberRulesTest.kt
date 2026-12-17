package com.blodyblood.app.domain

import com.blodyblood.app.data.model.FamilyMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FamilyMemberRulesTest {

    private fun member(id: Long, name: String): FamilyMember = FamilyMember(
        id = id,
        name = name,
        avatarColorIndex = 0,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
    )

    @Test
    fun `成员姓名拒绝空串与纯空白`() {
        assertEquals("请输入成员姓名", validateMemberName("", emptyList()))
        assertEquals("请输入成员姓名", validateMemberName("   \t  ", emptyList()))
    }

    @Test
    fun `成员姓名拒绝换行与控制字符`() {
        assertNotNull(validateMemberName("妈妈\n", emptyList()))
        assertNotNull(validateMemberName("爸\r爸", emptyList()))
        assertNotNull(validateMemberName("爷爷\u0000", emptyList()))
    }

    @Test
    fun `成员姓名按码点校验最大 12 个字符`() {
        assertNull(validateMemberName("一二三四五六七八九十十一", emptyList()))
        assertEquals("姓名最多 12 个字", validateMemberName("一二三四五六七八九十十一二", emptyList()))
        assertNull(validateMemberName("  爸爸  ", emptyList()))
        val twelveEmoji = "\uD83D\uDE00".repeat(12)
        val thirteenEmoji = "\uD83D\uDE00".repeat(13)
        assertNull(validateMemberName(twelveEmoji, emptyList()))
        assertEquals("姓名最多 12 个字", validateMemberName(thirteenEmoji, emptyList()))
    }

    @Test
    fun `成员姓名重复校验与编辑保留自身`() {
        val existing = listOf("我", "妈妈", "爸爸")
        assertEquals("已存在同名成员", validateMemberName("妈妈", existing))
        assertEquals("已存在同名成员", validateMemberName(" 妈妈 ", existing))
        assertNull(validateMemberName("妈妈", existing, selfName = "妈妈"))
        assertNull(validateMemberName(" 妈妈 ", existing, selfName = "妈妈"))
        assertEquals("已存在同名成员", validateMemberName("爸爸", existing, selfName = "妈妈"))
        assertNull(validateMemberName("奶奶", existing, selfName = "妈妈"))
    }

    @Test
    fun `当前成员不存在时回退到 ID 最小成员`() {
        val members = listOf(member(5L, "妈妈"), member(2L, "爸爸"), member(9L, "我"))
        assertEquals(5L, resolveActiveMember(members, 5L)?.id)
        assertEquals(2L, resolveActiveMember(members, 99L)?.id)
        assertNull(resolveActiveMember(emptyList(), 1L))
    }

    @Test
    fun `删除成员后正确解析当前成员`() {
        val remaining = listOf(member(3L, "妈妈"), member(7L, "爸爸"))
        assertEquals(3L, resolveMemberAfterDeletion(remaining, currentActiveMemberId = 1L, deletedMemberId = 1L))
        assertEquals(7L, resolveMemberAfterDeletion(remaining, currentActiveMemberId = 7L, deletedMemberId = 1L))
        assertEquals(3L, resolveMemberAfterDeletion(remaining, currentActiveMemberId = 99L, deletedMemberId = 1L))
        assertNull(resolveMemberAfterDeletion(emptyList(), currentActiveMemberId = 1L, deletedMemberId = 1L))
    }

    @Test
    fun `头像首字提取与颜色索引规范化`() {
        assertEquals("妈", memberAvatarInitial("妈妈"))
        assertEquals("A", memberAvatarInitial(" Alice "))
        assertEquals("\uD83D\uDE00", memberAvatarInitial("\uD83D\uDE00笑脸"))
        assertEquals("我", memberAvatarInitial("   "))
        assertEquals(0, normalizeAvatarColorIndex(-1))
        assertEquals(0, normalizeAvatarColorIndex(6))
        assertEquals(5, normalizeAvatarColorIndex(5))
    }

    @Test
    fun `导出文件名成员名清洗非法字符并兜底`() {
        assertEquals("妈妈", sanitizeExportMemberName("妈妈"))
        assertEquals("爸爸记录", sanitizeExportMemberName("爸/爸\\:*?\"<>|记\n录"))
        assertEquals("成员", sanitizeExportMemberName("///:*?\"<>|"))
        assertEquals("成员", sanitizeExportMemberName("   "))
    }
}
