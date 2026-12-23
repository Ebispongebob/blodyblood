package com.blodyblood.app.ui.navigation

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.POST_MEAL_PERIODS
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.reminder.ReminderNotificationHelper
import com.blodyblood.app.widget.InternalNavToken
import com.blodyblood.app.widget.WidgetNavAction
import com.blodyblood.app.widget.WidgetNavigation
import com.blodyblood.app.widget.WidgetTimerActionRouter
import com.blodyblood.app.widget.WidgetTimerRouteDecision
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import android.os.SystemClock
import java.util.UUID
import javax.inject.Inject

sealed interface ReminderNavEvent {
    val token: String

    data class OpenAddRecord(
        override val token: String,
        val period: Period?,
        val reminderId: Long?,
        val memberId: Long?,
    ) : ReminderNavEvent

    data class OpenPostMealRecord(
        override val token: String,
        val period: Period,
        val timerInstanceId: Long,
        val memberId: Long?,
    ) : ReminderNavEvent

    data class OpenReminderEdit(
        override val token: String,
        val reminderId: Long,
    ) : ReminderNavEvent

    data class OpenReminders(override val token: String) : ReminderNavEvent

    data class OpenRecords(override val token: String) : ReminderNavEvent

    data class OpenWidgetTimer(override val token: String) : ReminderNavEvent

    companion object {
        fun fromIntent(intent: Intent?, context: Context): ReminderNavEvent? {
            if (intent == null) return null
            if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
            val widgetAction = WidgetNavAction.fromExtra(intent.getStringExtra(WidgetNavigation.EXTRA_ACTION))
            if (widgetAction != null) {
                if (!InternalNavToken.verify(context, intent)) return null
                val token = "widget_${UUID.randomUUID()}_${SystemClock.elapsedRealtime()}"
                return when (widgetAction) {
                    WidgetNavAction.QUICK_RECORD -> OpenAddRecord(token, null, null, null)
                    WidgetNavAction.OPEN_RECORDS -> OpenRecords(token)
                    WidgetNavAction.OPEN_REMINDERS -> OpenReminders(token)
                    WidgetNavAction.POST_MEAL_TIMER -> OpenWidgetTimer(token)
                }
            }
            val action = intent.getStringExtra(ReminderNotificationHelper.EXTRA_NAV_ACTION)
                ?: return null
            if (!InternalNavToken.verify(context, intent)) return null
            val token = intent.getStringExtra(ReminderNotificationHelper.EXTRA_EVENT_TOKEN)
                ?.takeIf { it.isNotBlank() }
                ?: return null
            val memberId = intent.getLongExtra(ReminderNotificationHelper.EXTRA_MEMBER_ID, -1L)
                .takeIf { it > 0L }

            return when (action) {
                ReminderNotificationHelper.NAV_ADD_RECORD -> {
                    val period = intent.getStringExtra(ReminderNotificationHelper.EXTRA_PERIOD)
                        ?.let { raw -> Period.entries.firstOrNull { it.name == raw } }
                    val reminderId = intent.getLongExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, -1L)
                        .takeIf { it > 0L }
                    OpenAddRecord(
                        token = token,
                        period = period,
                        reminderId = reminderId,
                        memberId = memberId,
                    )
                }
                ReminderNotificationHelper.NAV_POST_MEAL_RECORD -> {
                    val period = intent.getStringExtra(ReminderNotificationHelper.EXTRA_PERIOD)
                        ?.let { raw -> POST_MEAL_PERIODS.firstOrNull { it.name == raw } }
                        ?: return null
                    val instanceId = intent.getLongExtra(
                        ReminderNotificationHelper.EXTRA_TIMER_INSTANCE_ID,
                        -1L,
                    )
                    if (instanceId <= 0L) return null
                    OpenPostMealRecord(
                        token = token,
                        period = period,
                        timerInstanceId = instanceId,
                        memberId = memberId,
                    )
                }
                ReminderNotificationHelper.NAV_EDIT_REMINDER -> {
                    val id = intent.getLongExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, -1L)
                    if (id <= 0L) return null
                    OpenReminderEdit(token = token, reminderId = id)
                }
                else -> null
            }
        }

        fun clearExtras(intent: Intent?) {
            if (intent == null) return
            intent.removeExtra(ReminderNotificationHelper.EXTRA_NAV_ACTION)
            intent.removeExtra(ReminderNotificationHelper.EXTRA_PERIOD)
            intent.removeExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID)
            intent.removeExtra(ReminderNotificationHelper.EXTRA_TIMER_INSTANCE_ID)
            intent.removeExtra(ReminderNotificationHelper.EXTRA_EVENT_TOKEN)
            intent.removeExtra(ReminderNotificationHelper.EXTRA_MEMBER_ID)
            intent.removeExtra(WidgetNavigation.EXTRA_ACTION)
            InternalNavToken.clear(intent)
        }
    }
}

sealed interface ResolvedReminderDestination {
    data class AddRecord(
        val period: Period?,
        val memberId: Long?,
        val cheatMeal: Boolean = false,
        val timerInstanceId: Long? = null,
    ) : ResolvedReminderDestination
    data class EditReminder(val reminderId: Long) : ResolvedReminderDestination
    data object OpenReminders : ResolvedReminderDestination
    data object OpenRecords : ResolvedReminderDestination
    data class RemindersListWithTip(val message: String) : ResolvedReminderDestination
}

@HiltViewModel
class ReminderNavViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
    private val familyMemberRepository: FamilyMemberRepository,
) : ViewModel() {

    private val consumedTokens = LinkedHashSet<String>()

    fun hasConsumed(token: String): Boolean = token in consumedTokens

    fun markConsumed(token: String) {
        consumedTokens.add(token)
        if (consumedTokens.size > MAX_TRACKED_TOKENS) {
            val oldest = consumedTokens.firstOrNull()
            if (oldest != null) consumedTokens.remove(oldest)
        }
    }

    suspend fun resolve(event: ReminderNavEvent): ResolvedReminderDestination = when (event) {
        is ReminderNavEvent.OpenReminders -> ResolvedReminderDestination.OpenReminders
        is ReminderNavEvent.OpenRecords -> ResolvedReminderDestination.OpenRecords
        is ReminderNavEvent.OpenWidgetTimer -> {
            val timer = postMealTimerRepository.currentState()
            val activeMember = familyMemberRepository.getActiveMember()
            when (
                val decision = WidgetTimerActionRouter.decide(
                    timer = timer,
                    activeMemberId = activeMember.id,
                    nowWallMillis = System.currentTimeMillis(),
                    nowElapsedRealtime = SystemClock.elapsedRealtime(),
                    currentBootCount = postMealTimerRepository.currentBootCount(),
                )
            ) {
                WidgetTimerRouteDecision.OpenReminders -> ResolvedReminderDestination.OpenReminders
                is WidgetTimerRouteDecision.OpenDueRecord -> {
                    val member = runCatching { familyMemberRepository.getById(decision.memberId) }.getOrNull()
                    if (member == null) {
                        ResolvedReminderDestination.RemindersListWithTip("该次餐后提醒所属成员已不存在")
                    } else {
                        // Do NOT clear timer here; AddRecordViewModel clears it only after the record is saved.
                        ResolvedReminderDestination.AddRecord(
                            period = decision.period,
                            memberId = member.id,
                            cheatMeal = decision.cheatMeal,
                            timerInstanceId = decision.timerInstanceId,
                        )
                    }
                }
            }
        }
        is ReminderNavEvent.OpenAddRecord -> {
            val resolvedMemberId = when {
                event.reminderId != null -> {
                    val existing = runCatching { reminderRepository.getById(event.reminderId) }.getOrNull()
                    existing?.memberId ?: event.memberId
                }
                else -> event.memberId
            }
            if (resolvedMemberId != null) {
                val member = runCatching { familyMemberRepository.getById(resolvedMemberId) }.getOrNull()
                if (member == null) {
                    ResolvedReminderDestination.RemindersListWithTip("该提醒所属的家庭成员已不存在")
                } else {
                    familyMemberRepository.switchActiveMember(member.id)
                    ResolvedReminderDestination.AddRecord(event.period, member.id)
                }
            } else {
                ResolvedReminderDestination.AddRecord(event.period, null)
            }
        }
        is ReminderNavEvent.OpenPostMealRecord -> {
            val current = postMealTimerRepository.currentState()
            if (current.isActive && current.instanceId == event.timerInstanceId &&
                current.period == event.period && (event.memberId == null || event.memberId == current.memberId) &&
                postMealTimerRepository.clear(expectedInstanceId = event.timerInstanceId)
            ) {
                val targetMemberId = current.memberId
                val member = runCatching { familyMemberRepository.getById(targetMemberId) }.getOrNull()
                ReminderNotificationHelper.cancelPostMealNotification(context)
                if (member == null) {
                    ResolvedReminderDestination.RemindersListWithTip("该次餐后提醒所属成员已不存在")
                } else {
                    familyMemberRepository.switchActiveMember(member.id)
                    ResolvedReminderDestination.AddRecord(event.period, member.id, current.cheatMeal)
                }
            } else {
                ResolvedReminderDestination.RemindersListWithTip("该次餐后提醒已处理或已失效")
            }
        }
        is ReminderNavEvent.OpenReminderEdit -> {
            val existing = try {
                reminderRepository.getById(event.reminderId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return ResolvedReminderDestination.RemindersListWithTip("打开提醒失败，请重试")
            }
            if (existing != null && existing.type != ReminderType.POST_MEAL_TIMER) {
                val member = runCatching { familyMemberRepository.getById(existing.memberId) }.getOrNull()
                if (member != null) {
                    familyMemberRepository.switchActiveMember(member.id)
                }
                ResolvedReminderDestination.EditReminder(existing.id)
            } else {
                ResolvedReminderDestination.RemindersListWithTip("该条提醒已不存在")
            }
        }
    }

    private companion object {
        const val MAX_TRACKED_TOKENS = 64
    }
}
