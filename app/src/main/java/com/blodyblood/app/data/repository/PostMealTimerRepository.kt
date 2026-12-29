package com.blodyblood.app.data.repository

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.blodyblood.app.reminder.ReminderNotificationHelper
import com.blodyblood.app.widget.WidgetRefresh
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.blodyblood.app.data.model.Period
import com.blodyblood.app.domain.FamilyMemberLimits
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

const val POST_MEAL_DURATION_MILLIS: Long = 2L * 60L * 60L * 1000L

// 计时器只针对三餐，区别于统计和目标判定中包含加餐的餐后时段。
val POST_MEAL_PERIODS: List<Period> = listOf(
    Period.AFTER_BREAKFAST,
    Period.AFTER_LUNCH,
    Period.AFTER_DINNER,
)

enum class PostMealTimerStatus {
    IDLE,
    RUNNING,
    DUE,
}

data class PostMealTimerState(
    val status: PostMealTimerStatus = PostMealTimerStatus.IDLE,
    val instanceId: Long = 0L,
    val memberId: Long = FamilyMemberLimits.DEFAULT_MEMBER_ID,
    val period: Period? = null,
    val startedWallMillis: Long = 0L,
    val dueWallMillis: Long = 0L,
    val startedElapsedRealtime: Long = 0L,
    val durationMillis: Long = POST_MEAL_DURATION_MILLIS,
    val cheatMeal: Boolean = false,
    val dueNotified: Boolean = false,
    val bootCountAtStart: Int = -1,
) {
    val isActive: Boolean
        get() = status == PostMealTimerStatus.RUNNING || status == PostMealTimerStatus.DUE

    fun remainingMillis(
        nowWallMillis: Long = System.currentTimeMillis(),
        nowElapsedRealtime: Long = SystemClock.elapsedRealtime(),
        currentBootCount: Int = -1,
    ): Long {
        if (status != PostMealTimerStatus.RUNNING) return 0L
        val sameBoot = bootCountAtStart >= 0 &&
            currentBootCount >= 0 &&
            currentBootCount == bootCountAtStart &&
            nowElapsedRealtime >= startedElapsedRealtime
        return if (sameBoot) {
            val elapsed = nowElapsedRealtime - startedElapsedRealtime
            (durationMillis - elapsed).coerceAtLeast(0L)
        } else {
            (dueWallMillis - nowWallMillis).coerceAtLeast(0L)
        }
    }

    fun effectiveDueWallMillis(
        nowWallMillis: Long = System.currentTimeMillis(),
        nowElapsedRealtime: Long = SystemClock.elapsedRealtime(),
        currentBootCount: Int = -1,
    ): Long {
        if (status != PostMealTimerStatus.RUNNING) return dueWallMillis
        val sameBoot = bootCountAtStart >= 0 &&
            currentBootCount >= 0 &&
            currentBootCount == bootCountAtStart &&
            nowElapsedRealtime >= startedElapsedRealtime
        return if (sameBoot) {
            nowWallMillis + remainingMillis(nowWallMillis, nowElapsedRealtime, currentBootCount)
        } else {
            dueWallMillis
        }
    }
}

interface PostMealTimerRepository {
    val state: Flow<PostMealTimerState>
    val notificationPermissionRequested: Flow<Boolean>

    suspend fun currentState(): PostMealTimerState
    suspend fun restoreForScheduling(): PostMealTimerState
    suspend fun start(period: Period, memberId: Long, hours: Int, cheatMeal: Boolean): PostMealTimerState
    suspend fun markDue(instanceId: Long, notified: Boolean): Boolean
    suspend fun clear(expectedInstanceId: Long? = null): Boolean
    suspend fun markNotificationPermissionRequested()
    fun currentBootCount(): Int
}

@Singleton
class PostMealTimerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named(DATASTORE_NAME) private val dataStore: DataStore<Preferences>,
) : PostMealTimerRepository {

    override val state: Flow<PostMealTimerState> = dataStore.data.map(::toState)

    override val notificationPermissionRequested: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_NOTIF_PERM_REQUESTED] ?: false
    }

    override suspend fun currentState(): PostMealTimerState = toState(dataStore.data.first())

    override suspend fun restoreForScheduling(): PostMealTimerState {
        val boot = currentBootCount()
        val restored = dataStore.edit { prefs ->
            val timer = toState(prefs)
            if (timer.status != PostMealTimerStatus.RUNNING || boot < 0) return@edit
            val now = System.currentTimeMillis()
            val elapsed = SystemClock.elapsedRealtime()
            if (timer.bootCountAtStart != boot) {
                // 跨重启只用一次系统时间恢复进度，之后继续按本次开机的单调时钟计时。
                val remaining = (timer.dueWallMillis - now).coerceIn(0L, timer.durationMillis)
                prefs[KEY_STARTED_ELAPSED] = elapsed - (timer.durationMillis - remaining)
                prefs[KEY_BOOT_COUNT] = boot
                prefs[KEY_DUE_WALL] = now + remaining
            } else {
                // 用户调时后保存新的到期时间，供下次重启恢复。
                val due = timer.effectiveDueWallMillis(now, elapsed, boot)
                if (kotlin.math.abs(due - timer.dueWallMillis) >= 1000L) prefs[KEY_DUE_WALL] = due
            }
        }
        return toState(restored)
    }

    override suspend fun start(period: Period, memberId: Long, hours: Int, cheatMeal: Boolean): PostMealTimerState {
        require(hours in 1..2)
        val duration = hours * 3_600_000L
        require(period in POST_MEAL_PERIODS) { "餐后计时仅支持早、午、晚餐后时段" }
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootCount = currentBootCount()
        var created = PostMealTimerState()
        dataStore.edit { prefs ->
            val prevId = prefs[KEY_LAST_INSTANCE_ID] ?: 0L
            val nextId = maxOf(prevId + 1L, nowWall)
            val dueWall = nowWall + duration
            prefs[KEY_LAST_INSTANCE_ID] = nextId
            prefs[KEY_STATUS] = PostMealTimerStatus.RUNNING.name
            prefs[KEY_INSTANCE_ID] = nextId
            prefs[KEY_MEMBER_ID] = memberId
            prefs[KEY_PERIOD] = period.name
            prefs[KEY_STARTED_WALL] = nowWall
            prefs[KEY_DUE_WALL] = dueWall
            prefs[KEY_STARTED_ELAPSED] = nowElapsed
            prefs[KEY_DURATION] = duration
            prefs[KEY_CHEAT_MEAL] = cheatMeal
            prefs[KEY_DUE_NOTIFIED] = false
            prefs[KEY_BOOT_COUNT] = bootCount
            created = PostMealTimerState(
                status = PostMealTimerStatus.RUNNING,
                instanceId = nextId,
                memberId = memberId,
                period = period,
                startedWallMillis = nowWall,
                dueWallMillis = dueWall,
                startedElapsedRealtime = nowElapsed,
                durationMillis = duration,
                cheatMeal = cheatMeal,
                dueNotified = false,
                bootCountAtStart = bootCount,
            )
        }
        WidgetRefresh.request(context)
        return created
    }

    override suspend fun markDue(instanceId: Long, notified: Boolean): Boolean {
        var updated = false
        var changed = false
        dataStore.edit { prefs ->
            val current = toState(prefs)
            if (current.instanceId != instanceId || current.status == PostMealTimerStatus.IDLE) {
                return@edit
            }
            val alreadyNotified = current.dueNotified
            changed = current.status != PostMealTimerStatus.DUE || (notified && !alreadyNotified)
            prefs[KEY_STATUS] = PostMealTimerStatus.DUE.name
            prefs[KEY_DUE_NOTIFIED] = alreadyNotified || notified
            updated = !alreadyNotified
        }
        if (changed) WidgetRefresh.request(context)
        return updated
    }

    override suspend fun clear(expectedInstanceId: Long?): Boolean {
        var cleared = false
        dataStore.edit { prefs ->
            val current = toState(prefs)
            if (expectedInstanceId != null && current.instanceId != expectedInstanceId) {
                return@edit
            }
            prefs[KEY_STATUS] = PostMealTimerStatus.IDLE.name
            prefs.remove(KEY_INSTANCE_ID)
            prefs.remove(KEY_MEMBER_ID)
            prefs.remove(KEY_PERIOD)
            prefs.remove(KEY_STARTED_WALL)
            prefs.remove(KEY_DUE_WALL)
            prefs.remove(KEY_STARTED_ELAPSED)
            prefs.remove(KEY_DURATION)
            prefs.remove(KEY_CHEAT_MEAL)
            prefs.remove(KEY_DUE_NOTIFIED)
            prefs.remove(KEY_BOOT_COUNT)
            cleared = true
        }
        if (cleared) {
            ReminderNotificationHelper.cancelPostMealNotification(context)
            WidgetRefresh.request(context)
        }
        return cleared
    }

    override suspend fun markNotificationPermissionRequested() {
        dataStore.edit { prefs ->
            prefs[KEY_NOTIF_PERM_REQUESTED] = true
        }
    }

    override fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun toState(prefs: Preferences): PostMealTimerState {
        val status = prefs[KEY_STATUS]
            ?.let { raw -> PostMealTimerStatus.entries.firstOrNull { it.name == raw } }
            ?: PostMealTimerStatus.IDLE
        if (status == PostMealTimerStatus.IDLE) {
            return PostMealTimerState()
        }
        val period = prefs[KEY_PERIOD]
            ?.let { raw -> POST_MEAL_PERIODS.firstOrNull { it.name == raw } }
            ?: return PostMealTimerState()
        val instanceId = prefs[KEY_INSTANCE_ID] ?: return PostMealTimerState()
        return PostMealTimerState(
            status = status,
            instanceId = instanceId,
            memberId = prefs[KEY_MEMBER_ID] ?: FamilyMemberLimits.DEFAULT_MEMBER_ID,
            period = period,
            startedWallMillis = prefs[KEY_STARTED_WALL] ?: 0L,
            dueWallMillis = prefs[KEY_DUE_WALL] ?: 0L,
            startedElapsedRealtime = prefs[KEY_STARTED_ELAPSED] ?: 0L,
            cheatMeal = prefs[KEY_CHEAT_MEAL] ?: false,
            durationMillis = prefs[KEY_DURATION] ?: POST_MEAL_DURATION_MILLIS,
            dueNotified = prefs[KEY_DUE_NOTIFIED] ?: false,
            bootCountAtStart = prefs[KEY_BOOT_COUNT] ?: -1,
        )
    }

    companion object {
        const val DATASTORE_NAME = "post_meal_timer"

        private val KEY_LAST_INSTANCE_ID = longPreferencesKey("last_instance_id")
        private val KEY_STATUS = stringPreferencesKey("status")
        private val KEY_INSTANCE_ID = longPreferencesKey("instance_id")
        private val KEY_MEMBER_ID = longPreferencesKey("member_id")
        private val KEY_PERIOD = stringPreferencesKey("period")
        private val KEY_STARTED_WALL = longPreferencesKey("started_wall_millis")
        private val KEY_DUE_WALL = longPreferencesKey("due_wall_millis")
        private val KEY_STARTED_ELAPSED = longPreferencesKey("started_elapsed_realtime")
        private val KEY_CHEAT_MEAL = booleanPreferencesKey("cheat_meal")
        private val KEY_DURATION = longPreferencesKey("duration_millis")
        private val KEY_DUE_NOTIFIED = booleanPreferencesKey("due_notified")
        private val KEY_BOOT_COUNT = intPreferencesKey("boot_count_at_start")
        private val KEY_NOTIF_PERM_REQUESTED = booleanPreferencesKey("notification_permission_requested")
    }
}
