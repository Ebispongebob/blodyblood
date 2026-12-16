package com.blodyblood.app.ui.navigation

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.data.model.ReminderType
import com.blodyblood.app.data.repository.POST_MEAL_PERIODS
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.reminder.ReminderNotificationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

sealed interface ReminderNavEvent {
    val token: String

    data class OpenAddRecord(
        override val token: String,
        val period: Period?,
    ) : ReminderNavEvent

    data class OpenPostMealRecord(
        override val token: String,
        val period: Period,
        val timerInstanceId: Long,
    ) : ReminderNavEvent

    data class OpenReminderEdit(
        override val token: String,
        val reminderId: Long,
    ) : ReminderNavEvent

    companion object {
        fun fromIntent(intent: Intent?): ReminderNavEvent? {
            if (intent == null) return null
            if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
            val action = intent.getStringExtra(ReminderNotificationHelper.EXTRA_NAV_ACTION)
                ?: return null
            val token = intent.getStringExtra(ReminderNotificationHelper.EXTRA_EVENT_TOKEN)
                ?.takeIf { it.isNotBlank() }
                ?: return null

            return when (action) {
                ReminderNotificationHelper.NAV_ADD_RECORD -> {
                    val period = intent.getStringExtra(ReminderNotificationHelper.EXTRA_PERIOD)
                        ?.let { raw -> Period.entries.firstOrNull { it.name == raw } }
                    OpenAddRecord(token = token, period = period)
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
        }
    }
}

sealed interface ResolvedReminderDestination {
    data class AddRecord(val period: Period?) : ResolvedReminderDestination
    data class EditReminder(val reminderId: Long) : ResolvedReminderDestination
    data class RemindersListWithTip(val message: String) : ResolvedReminderDestination
}

@HiltViewModel
class ReminderNavViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val postMealTimerRepository: PostMealTimerRepository,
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
        is ReminderNavEvent.OpenAddRecord -> ResolvedReminderDestination.AddRecord(event.period)
        is ReminderNavEvent.OpenPostMealRecord -> {
            val current = postMealTimerRepository.currentState()
            if (current.isActive && current.instanceId == event.timerInstanceId) {
                ReminderNotificationHelper.cancelPostMealNotification(context)
                postMealTimerRepository.clear(expectedInstanceId = event.timerInstanceId)
                ResolvedReminderDestination.AddRecord(event.period)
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
