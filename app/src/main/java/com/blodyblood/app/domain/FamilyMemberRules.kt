package com.blodyblood.app.domain

import com.blodyblood.app.data.model.FamilyMember

object FamilyMemberLimits {
    const val DEFAULT_MEMBER_ID: Long = 1L
    const val DEFAULT_MEMBER_NAME: String = "我"
    const val MAX_MEMBERS: Int = 20
    const val MAX_NAME_CODE_POINTS: Int = 12
    const val AVATAR_COLOR_COUNT: Int = 6
    const val FALLBACK_EXPORT_MEMBER_NAME: String = "成员"
}

fun normalizeMemberName(rawName: String): String = rawName.trim()

fun validateMemberName(
    rawName: String,
    existingNames: Collection<String>,
    selfName: String? = null,
): String? {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) {
        return "请输入成员姓名"
    }
    if (containsControlOrLineBreak(rawName)) {
        return "姓名不能包含换行或特殊控制字符"
    }
    val codePoints = trimmed.codePointCount(0, trimmed.length)
    if (codePoints > FamilyMemberLimits.MAX_NAME_CODE_POINTS) {
        return "姓名最多 ${FamilyMemberLimits.MAX_NAME_CODE_POINTS} 个字"
    }
    val normalizedSelf = selfName?.trim()
    val duplicate = existingNames.any { existing ->
        val normalizedExisting = existing.trim()
        normalizedExisting == trimmed && (normalizedSelf == null || normalizedExisting != normalizedSelf)
    }
    if (duplicate) {
        return "已存在同名成员"
    }
    return null
}

fun containsControlOrLineBreak(value: String): Boolean {
    var index = 0
    while (index < value.length) {
        val cp = value.codePointAt(index)
        if (cp == '\n'.code || cp == '\r'.code || Character.isISOControl(cp)) {
            return true
        }
        index += Character.charCount(cp)
    }
    return false
}

fun normalizeAvatarColorIndex(index: Int): Int =
    if (index in 0 until FamilyMemberLimits.AVATAR_COLOR_COUNT) index else 0

fun resolveActiveMember(
    members: List<FamilyMember>,
    activeMemberId: Long,
): FamilyMember? {
    if (members.isEmpty()) return null
    return members.firstOrNull { it.id == activeMemberId }
        ?: members.minByOrNull { it.id }
}

fun resolveMemberAfterDeletion(
    remainingMembers: List<FamilyMember>,
    currentActiveMemberId: Long,
    deletedMemberId: Long,
): Long? {
    if (remainingMembers.isEmpty()) return null
    if (currentActiveMemberId != deletedMemberId && remainingMembers.any { it.id == currentActiveMemberId }) {
        return currentActiveMemberId
    }
    return remainingMembers.minByOrNull { it.id }?.id
}

fun memberAvatarInitial(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return FamilyMemberLimits.DEFAULT_MEMBER_NAME
    val firstCp = trimmed.codePointAt(0)
    return String(Character.toChars(firstCp))
}

private val INVALID_FILE_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

fun sanitizeExportMemberName(name: String): String {
    val sb = StringBuilder(name.length)
    var index = 0
    while (index < name.length) {
        val cp = name.codePointAt(index)
        val charCount = Character.charCount(cp)
        val isInvalidChar = charCount == 1 && name[index] in INVALID_FILE_CHARS
        if (!isInvalidChar && !Character.isISOControl(cp)) {
            sb.appendCodePoint(cp)
        }
        index += charCount
    }
    val cleaned = sb.toString().trim()
    return cleaned.ifEmpty { FamilyMemberLimits.FALLBACK_EXPORT_MEMBER_NAME }
}
