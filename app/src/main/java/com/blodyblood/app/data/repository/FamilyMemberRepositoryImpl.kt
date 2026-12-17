package com.blodyblood.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.blodyblood.app.data.local.BlodyDatabase
import com.blodyblood.app.data.local.FamilyMemberDao
import com.blodyblood.app.data.model.FamilyMember
import com.blodyblood.app.domain.FamilyMemberLimits
import com.blodyblood.app.domain.normalizeAvatarColorIndex
import com.blodyblood.app.domain.normalizeMemberName
import com.blodyblood.app.domain.resolveActiveMember
import com.blodyblood.app.domain.resolveMemberAfterDeletion
import com.blodyblood.app.domain.validateMemberName
import com.blodyblood.app.reminder.ReminderAlarmScheduler
import com.blodyblood.app.reminder.ReminderDeliveryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FamilyMemberRepositoryImpl @Inject constructor(
    private val database: BlodyDatabase,
    private val familyMemberDao: FamilyMemberDao,
    private val settingsRepository: SettingsRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
    private val scheduler: ReminderAlarmScheduler,
    private val deliveryStore: ReminderDeliveryStore,
) : FamilyMemberRepository {

    private val ensureMutex = Mutex()

    override val members: Flow<List<FamilyMember>> = familyMemberDao.observeAll()
        .onStart { ensureDefaultMember() }

    override val activeMember: Flow<FamilyMember> = combine(
        members,
        settingsRepository.activeMemberId,
    ) { allMembers, activeId ->
        allMembers to activeId
    }.map { (allMembers, activeId) ->
        val effectiveMembers = if (allMembers.isEmpty()) {
            listOf(ensureDefaultMember())
        } else {
            allMembers
        }
        val resolved = resolveActiveMember(effectiveMembers, activeId) ?: ensureDefaultMember()
        if (resolved.id != activeId) {
            settingsRepository.setActiveMemberId(resolved.id)
        }
        resolved
    }.distinctUntilChanged()

    override suspend fun ensureDefaultMember(): FamilyMember = ensureMutex.withLock {
        val currentMembers = database.withTransaction {
            val existing = familyMemberDao.getAllSnapshot()
            if (existing.isEmpty()) {
                val now = System.currentTimeMillis()
                val defaultMember = FamilyMember(
                    id = FamilyMemberLimits.DEFAULT_MEMBER_ID,
                    name = FamilyMemberLimits.DEFAULT_MEMBER_NAME,
                    avatarColorIndex = 0,
                    createdAt = now,
                    updatedAt = now,
                )
                familyMemberDao.insertIgnore(defaultMember)
                familyMemberDao.getAllSnapshot()
            } else {
                existing
            }
        }
        val activeId = settingsRepository.getActiveMemberId()
        val resolved = resolveActiveMember(currentMembers, activeId)
            ?: currentMembers.first()
        if (resolved.id != activeId) {
            settingsRepository.setActiveMemberId(resolved.id)
        }
        resolved
    }

    override suspend fun getAllSnapshot(): List<FamilyMember> {
        ensureDefaultMember()
        return familyMemberDao.getAllSnapshot()
    }

    override suspend fun getActiveMember(): FamilyMember = ensureDefaultMember()

    override suspend fun getById(id: Long): FamilyMember? = familyMemberDao.getById(id)

    override suspend fun switchActiveMember(memberId: Long): Boolean {
        val target = familyMemberDao.getById(memberId) ?: return false
        settingsRepository.setActiveMemberId(target.id)
        return true
    }

    override suspend fun addMember(name: String, avatarColorIndex: Int): MemberMutationResult {
        ensureDefaultMember()
        val colorIndex = normalizeAvatarColorIndex(avatarColorIndex)
        val trimmedName = normalizeMemberName(name)
        val created = try {
            database.withTransaction {
                val existing = familyMemberDao.getAllSnapshot()
                if (existing.size >= FamilyMemberLimits.MAX_MEMBERS) {
                    return@withTransaction MemberMutationResult.Error(
                        "最多支持添加 ${FamilyMemberLimits.MAX_MEMBERS} 位家庭成员",
                    )
                }
                val error = validateMemberName(
                    rawName = name,
                    existingNames = existing.map { it.name },
                )
                if (error != null) {
                    return@withTransaction MemberMutationResult.Error(error)
                }
                val now = System.currentTimeMillis()
                val entity = FamilyMember(
                    name = trimmedName,
                    avatarColorIndex = colorIndex,
                    createdAt = now,
                    updatedAt = now,
                )
                val newId = familyMemberDao.insert(entity)
                MemberMutationResult.Success(entity.copy(id = newId))
            }
        } catch (_: SQLiteConstraintException) {
            return MemberMutationResult.Error("已存在同名成员")
        }

        if (created is MemberMutationResult.Success) {
            settingsRepository.updateTargetsForMember(created.member.id, MemberTargets())
            settingsRepository.setActiveMemberId(created.member.id)
        }
        return created
    }

    override suspend fun updateMember(
        memberId: Long,
        name: String,
        avatarColorIndex: Int,
    ): MemberMutationResult {
        val colorIndex = normalizeAvatarColorIndex(avatarColorIndex)
        val trimmedName = normalizeMemberName(name)
        return try {
            database.withTransaction {
                val existing = familyMemberDao.getAllSnapshot()
                val target = existing.firstOrNull { it.id == memberId }
                    ?: return@withTransaction MemberMutationResult.Error("未找到该成员")
                val error = validateMemberName(
                    rawName = name,
                    existingNames = existing.map { it.name },
                    selfName = target.name,
                )
                if (error != null) {
                    return@withTransaction MemberMutationResult.Error(error)
                }
                val updated = target.copy(
                    name = trimmedName,
                    avatarColorIndex = colorIndex,
                    updatedAt = System.currentTimeMillis(),
                )
                familyMemberDao.update(updated)
                MemberMutationResult.Success(updated)
            }
        } catch (_: SQLiteConstraintException) {
            MemberMutationResult.Error("已存在同名成员")
        }
    }

    override suspend fun deleteMember(memberId: Long): MemberDeleteResult {
        var deletedReminderIds: List<Long> = emptyList()
        var remainingMembers: List<FamilyMember> = emptyList()
        var errorMessage: String? = null

        database.withTransaction {
            val allMembers = familyMemberDao.getAllSnapshot()
            if (allMembers.size <= 1) {
                errorMessage = "至少保留一位家庭成员"
                return@withTransaction
            }
            if (allMembers.none { it.id == memberId }) {
                errorMessage = "该成员不存在或已被删除"
                return@withTransaction
            }
            val memberReminders = database.reminderDao().getSnapshotByMember(memberId)
            deletedReminderIds = memberReminders.map { it.id }
            database.glucoseRecordDao().deleteByMember(memberId)
            database.reminderDao().deleteByMember(memberId)
            familyMemberDao.deleteById(memberId)
            remainingMembers = familyMemberDao.getAllSnapshot()
        }

        errorMessage?.let { return MemberDeleteResult.Error(it) }

        deletedReminderIds.forEach { reminderId ->
            scheduler.cancelReminder(reminderId)
            deliveryStore.remove(reminderId)
        }

        val currentTimer = postMealTimerRepository.currentState()
        if (currentTimer.isActive && currentTimer.memberId == memberId) {
            scheduler.cancelPostMealTimer()
            postMealTimerRepository.clear(currentTimer.instanceId)
        }

        settingsRepository.clearTargetsForMember(memberId)

        val currentActiveId = settingsRepository.getActiveMemberId()
        val fallbackId = resolveMemberAfterDeletion(
            remainingMembers = remainingMembers,
            currentActiveMemberId = currentActiveId,
            deletedMemberId = memberId,
        ) ?: FamilyMemberLimits.DEFAULT_MEMBER_ID

        if (fallbackId != currentActiveId) {
            settingsRepository.setActiveMemberId(fallbackId)
        }

        return MemberDeleteResult.Success(fallbackMemberId = fallbackId)
    }
}
