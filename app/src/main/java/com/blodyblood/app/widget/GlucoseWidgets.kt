package com.blodyblood.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.widget.RemoteViews
import com.blodyblood.app.MainActivity
import com.blodyblood.app.R
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class WidgetKind { QUICK_RECORD, SUMMARY, POST_MEAL_TIMER }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDependencies {
    fun glucoseRepository(): GlucoseRepository
    fun settingsRepository(): SettingsRepository
    fun familyMemberRepository(): FamilyMemberRepository
    fun postMealTimerRepository(): PostMealTimerRepository
}

/**
 * Generates and verifies a per-install random token stored in MODE_PRIVATE preferences.
 * Attached to internal widget and notification PendingIntents so external callers cannot spoof
 * NAV_ACTION extras against exported MainActivity.
 */
object InternalNavToken {
    private const val PREFS_FILE = "internal_nav_guard"
    private const val KEY_TOKEN = "nav_source_token"
    private val lock = Any()

    fun getOrCreate(context: Context): String = synchronized(lock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val generated = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_TOKEN, generated).commit()
        generated
    }

    fun attach(context: Context, intent: Intent) {
        intent.putExtra(InternalNavTokenVerifier.EXTRA_SOURCE_TOKEN, getOrCreate(context))
    }

    fun verify(context: Context, intent: Intent?): Boolean {
        if (intent == null) return false
        val actual = intent.getStringExtra(InternalNavTokenVerifier.EXTRA_SOURCE_TOKEN)
        val expected = getOrCreate(context)
        return InternalNavTokenVerifier.isValid(expected, actual)
    }

    fun clear(intent: Intent?) {
        intent?.removeExtra(InternalNavTokenVerifier.EXTRA_SOURCE_TOKEN)
    }
}

object WidgetNavigation {
    const val EXTRA_ACTION = "com.blodyblood.app.widget.NAV_ACTION"

    fun activityPendingIntent(
        context: Context,
        appWidgetId: Int,
        action: WidgetNavAction,
        slot: Int = WidgetRequestCodes.SLOT_ROOT,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ACTION, action.extraValue)
            InternalNavToken.attach(context, this)
            data = Uri.parse("blodyblood://widget/${action.extraValue}/$appWidgetId/$slot")
        }
        return PendingIntent.getActivity(
            context,
            WidgetRequestCodes.activity(appWidgetId, action, slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun bindSummaryActions(context: Context, views: RemoteViews, appWidgetId: Int) {
        views.setOnClickPendingIntent(
            R.id.widget_root,
            activityPendingIntent(context, appWidgetId, WidgetNavAction.OPEN_RECORDS, WidgetRequestCodes.SLOT_ROOT),
        )
        views.setOnClickPendingIntent(
            R.id.widget_record,
            activityPendingIntent(
                context,
                appWidgetId,
                WidgetNavAction.QUICK_RECORD,
                WidgetRequestCodes.SLOT_RECORD_BUTTON,
            ),
        )
        views.setOnClickPendingIntent(
            R.id.widget_reveal,
            privacyPendingIntent(context, appWidgetId),
        )
    }

    private fun privacyPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetPrivacyReceiver::class.java).apply {
            action = WidgetPrivacyReceiver.ACTION_TOGGLE_PRIVACY
            data = Uri.parse("blodyblood://widget/privacy/$appWidgetId")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            WidgetRequestCodes.privacy(appWidgetId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

private class SharedPrefsDisclosureStore(context: Context) : DisclosureKeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)

    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val FILE = "widget_disclosure"
    }
}

object WidgetDisclosureStore {
    private fun policy(context: Context) = WidgetDisclosurePolicy(SharedPrefsDisclosureStore(context))

    fun isRevealed(context: Context, appWidgetId: Int, memberId: Long): Boolean =
        policy(context).isRevealed(appWidgetId, memberId)

    fun toggle(context: Context, appWidgetId: Int, memberId: Long): Boolean =
        policy(context).toggle(appWidgetId, memberId)

    fun forget(context: Context, appWidgetIds: IntArray) {
        policy(context).forget(appWidgetIds)
    }

    fun clearAll(context: Context) {
        policy(context).clearAll()
    }
}

object WidgetRefresh {
    private val providers = listOf(
        WidgetKind.QUICK_RECORD to QuickRecordWidgetProvider::class.java,
        WidgetKind.SUMMARY to GlucoseSummaryWidgetProvider::class.java,
        WidgetKind.POST_MEAL_TIMER to PostMealTimerWidgetProvider::class.java,
    )

    fun request(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        providers.forEach { (kind, provider) ->
            val ids = manager.getAppWidgetIds(ComponentName(app, provider))
            if (ids.isNotEmpty()) {
                WidgetUpdateEngine.refreshInProcess(app, ids, kind)
            }
        }
    }

    fun requestSummary(context: Context, appWidgetId: Int) {
        WidgetUpdateEngine.refreshInProcess(
            context.applicationContext,
            intArrayOf(appWidgetId),
            WidgetKind.SUMMARY,
        )
    }
}

abstract class GlucoseWidgetProvider : AppWidgetProvider() {
    protected abstract val kind: WidgetKind

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        WidgetUpdateEngine.updateFromReceiver(context, appWidgetIds, kind, goAsync())
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WidgetUpdateEngine.updateFromReceiver(context, intArrayOf(appWidgetId), kind, goAsync())
    }
}

class QuickRecordWidgetProvider : GlucoseWidgetProvider() {
    override val kind = WidgetKind.QUICK_RECORD
}

class GlucoseSummaryWidgetProvider : GlucoseWidgetProvider() {
    override val kind = WidgetKind.SUMMARY

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetDisclosureStore.forget(context, appWidgetIds)
    }
}

class PostMealTimerWidgetProvider : GlucoseWidgetProvider() {
    override val kind = WidgetKind.POST_MEAL_TIMER
}

@AndroidEntryPoint
class WidgetPrivacyReceiver : BroadcastReceiver() {
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE_PRIVACY) return
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (appWidgetId < 0) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext
                val memberId = settingsRepository.getActiveMemberId()
                WidgetDisclosureStore.toggle(app, appWidgetId, memberId)
                WidgetUpdateEngine.updateSuspending(app, intArrayOf(appWidgetId), WidgetKind.SUMMARY)
            } catch (error: Exception) {
                Log.e(TAG, "Widget privacy update failed", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_PRIVACY = "com.blodyblood.app.widget.TOGGLE_PRIVACY"
        private const val TAG = "WidgetPrivacyReceiver"
    }
}

class WidgetTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext
                val manager = AppWidgetManager.getInstance(app)
                listOf(
                    WidgetKind.QUICK_RECORD to QuickRecordWidgetProvider::class.java,
                    WidgetKind.SUMMARY to GlucoseSummaryWidgetProvider::class.java,
                    WidgetKind.POST_MEAL_TIMER to PostMealTimerWidgetProvider::class.java,
                ).forEach { (kind, provider) ->
                    val ids = manager.getAppWidgetIds(ComponentName(app, provider))
                    if (ids.isNotEmpty()) WidgetUpdateEngine.updateSuspending(app, ids, kind)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

private object WidgetUpdateEngine {
    private const val TAG = "GlucoseWidgets"
    private val updateMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshInProcess(context: Context, appWidgetIds: IntArray, kind: WidgetKind) {
        val app = context.applicationContext
        val copy = appWidgetIds.copyOf()
        scope.launch {
            updateSuspending(app, copy, kind)
        }
    }

    fun updateFromReceiver(
        context: Context,
        appWidgetIds: IntArray,
        kind: WidgetKind,
        pendingResult: BroadcastReceiver.PendingResult,
    ) {
        val app = context.applicationContext
        val copy = appWidgetIds.copyOf()
        scope.launch {
            try {
                updateSuspending(app, copy, kind)
            } finally {
                pendingResult.finish()
            }
        }
    }

    suspend fun updateSuspending(context: Context, appWidgetIds: IntArray, kind: WidgetKind) {
        updateMutex.withLock {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val dependencies = EntryPointAccessors.fromApplication(
                app,
                WidgetDependencies::class.java,
            )
            appWidgetIds.forEach { id ->
                val views = try {
                    when (kind) {
                        WidgetKind.QUICK_RECORD -> quickRecord(app, id)
                        WidgetKind.SUMMARY -> summary(app, id, dependencies)
                        WidgetKind.POST_MEAL_TIMER -> postMealTimer(app, id, dependencies)
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "Widget render failed: $kind", error)
                    failureViews(app, id, kind)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }

    private fun quickRecord(context: Context, id: Int) = RemoteViews(
        context.packageName,
        R.layout.widget_quick_record,
    ).apply {
        setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.activityPendingIntent(context, id, WidgetNavAction.QUICK_RECORD),
        )
        setContentDescription(R.id.widget_root, context.getString(R.string.widget_quick_accessibility))
    }

    private suspend fun summary(
        context: Context,
        id: Int,
        dependencies: WidgetDependencies,
    ): RemoteViews {
        val member = dependencies.familyMemberRepository().getActiveMember()
        val settings = dependencies.settingsRepository().getSettingsForMember(member.id)
        val records = dependencies.glucoseRepository().getSnapshotByMember(member.id)
        val revealed = WidgetDisclosureStore.isRevealed(context, id, member.id)
        val state = WidgetSummaryFormatter.build(
            records = records,
            unit = settings.unit,
            revealed = revealed,
            today = LocalDate.now(),
            zone = ZoneId.systemDefault(),
        )
        val views = RemoteViews(context.packageName, R.layout.widget_glucose_summary)

        views.setTextViewText(R.id.widget_value, state.valueText)
        views.setTextViewTextSize(
            R.id.widget_value,
            TypedValue.COMPLEX_UNIT_SP,
            if (state.revealed && state.isEmpty) 18f else 28f,
        )
        views.setTextViewText(R.id.widget_unit, state.unitText)
        views.setTextViewText(R.id.widget_measurement, state.measurementText)

        if (state.revealed) {
            views.setTextViewText(
                R.id.widget_today_count,
                context.getString(R.string.widget_summary_count, state.todayCount),
            )
            views.setImageViewResource(R.id.widget_reveal, R.drawable.widget_eye_on)
            views.setContentDescription(
                R.id.widget_reveal,
                context.getString(R.string.widget_summary_hide_desc),
            )
            views.setContentDescription(
                R.id.widget_root,
                context.getString(R.string.widget_summary_accessibility_visible),
            )
        } else {
            views.setTextViewText(
                R.id.widget_today_count,
                context.getString(R.string.widget_summary_masked_count),
            )
            views.setImageViewResource(R.id.widget_reveal, R.drawable.widget_eye_off)
            views.setContentDescription(
                R.id.widget_reveal,
                context.getString(R.string.widget_summary_show_desc),
            )
            views.setContentDescription(
                R.id.widget_root,
                context.getString(R.string.widget_summary_accessibility_hidden),
            )
        }

        WidgetNavigation.bindSummaryActions(context, views, id)
        return views
    }

    private suspend fun postMealTimer(
        context: Context,
        id: Int,
        dependencies: WidgetDependencies,
    ): RemoteViews {
        val activeMember = dependencies.familyMemberRepository().getActiveMember()
        val timerRepository = dependencies.postMealTimerRepository()
        val timer = timerRepository.currentState()
        val display = WidgetTimerFormatter.build(
            timer = timer,
            activeMemberId = activeMember.id,
            nowWallMillis = System.currentTimeMillis(),
            nowElapsedRealtime = SystemClock.elapsedRealtime(),
            currentBootCount = timerRepository.currentBootCount(),
            zone = ZoneId.systemDefault(),
        )
        return RemoteViews(context.packageName, R.layout.widget_post_meal_timer).apply {
            setTextViewText(R.id.widget_timer_title, display.titleText)
            setTextViewText(R.id.widget_timer_status, display.statusText)
            setTextViewTextSize(
                R.id.widget_timer_status,
                TypedValue.COMPLEX_UNIT_SP,
                if (display.kind == WidgetTimerKind.RUNNING) 16f else 13f,
            )
            setTextViewText(R.id.widget_timer_detail, display.detailText)
            setOnClickPendingIntent(
                R.id.widget_root,
                WidgetNavigation.activityPendingIntent(context, id, WidgetNavAction.POST_MEAL_TIMER),
            )
        }
    }

    private fun failureViews(context: Context, id: Int, kind: WidgetKind) = when (kind) {
        WidgetKind.QUICK_RECORD -> quickRecord(context, id)
        WidgetKind.SUMMARY -> RemoteViews(context.packageName, R.layout.widget_glucose_summary).apply {
            setTextViewText(R.id.widget_value, context.getString(R.string.widget_summary_unavailable))
            setTextViewTextSize(R.id.widget_value, TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextViewText(R.id.widget_unit, "")
            setTextViewText(R.id.widget_measurement, context.getString(R.string.widget_summary_masked_measurement))
            setTextViewText(R.id.widget_today_count, context.getString(R.string.widget_summary_masked_count))
            setImageViewResource(R.id.widget_reveal, R.drawable.widget_eye_off)
            setContentDescription(R.id.widget_reveal, context.getString(R.string.widget_summary_show_desc))
            WidgetNavigation.bindSummaryActions(context, this, id)
        }
        WidgetKind.POST_MEAL_TIMER -> RemoteViews(context.packageName, R.layout.widget_post_meal_timer).apply {
            setTextViewText(R.id.widget_timer_title, context.getString(R.string.widget_timer_title))
            setTextViewText(R.id.widget_timer_status, context.getString(R.string.widget_timer_unavailable))
            setTextViewTextSize(R.id.widget_timer_status, TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextViewText(R.id.widget_timer_detail, context.getString(R.string.widget_timer_open_settings))
            setOnClickPendingIntent(
                R.id.widget_root,
                WidgetNavigation.activityPendingIntent(context, id, WidgetNavAction.POST_MEAL_TIMER),
            )
        }
    }
}
