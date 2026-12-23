package com.blodyblood.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.blodyblood.app.data.model.Period

object Routes {
    const val HOME = "home"
    const val TRENDS = "trends"
    const val RECORDS = "records"
    const val PROFILE = "profile"
    const val ADD_RECORD_PERIOD_ARG = "period"
    const val ADD_RECORD_MEMBER_ID_ARG = "memberId"
    const val ADD_RECORD_CHEAT_ARG = "cheatMeal"
    const val ADD_RECORD_TIMER_INSTANCE_ARG = "timerInstanceId"
    const val ADD_RECORD =
        "add_record?period={$ADD_RECORD_PERIOD_ARG}&memberId={$ADD_RECORD_MEMBER_ID_ARG}&cheatMeal={$ADD_RECORD_CHEAT_ARG}&timerInstanceId={$ADD_RECORD_TIMER_INSTANCE_ARG}"
    const val CALENDAR = "calendar"
    const val REMINDERS = "reminders"
    const val REMINDER_CREATE = "reminder_create"
    const val REMINDER_EDIT_ARG = "reminderId"
    const val REMINDER_EDIT = "reminder_edit/{$REMINDER_EDIT_ARG}"
    const val EDIT_RECORD_ARG = "recordId"
    const val EDIT_RECORD = "edit_record/{$EDIT_RECORD_ARG}"
    const val SINGLE_DAY_DAYS_ARG = "days"
    const val SINGLE_DAY_EPOCH_ARG = "epochDay"
    const val SINGLE_DAY_RECORD_ID_ARG = "recordId"
    const val SINGLE_DAY =
        "trends_day/{$SINGLE_DAY_DAYS_ARG}/{$SINGLE_DAY_EPOCH_ARG}/{$SINGLE_DAY_RECORD_ID_ARG}"
    const val EXPORT_REPORT_DAYS_ARG = "days"
    const val EXPORT_REPORT = "export_report?$EXPORT_REPORT_DAYS_ARG={$EXPORT_REPORT_DAYS_ARG}"
    const val TARGET_SETTINGS = "target_settings"
    const val BACKUP_PRIVACY = "backup_privacy"
    const val FAMILY_MEMBERS = "family_members"

    fun addRecord(
        period: Period? = null,
        memberId: Long? = null,
        cheatMeal: Boolean = false,
        timerInstanceId: Long? = null,
    ): String {
        val params = buildList {
            if (cheatMeal) add("$ADD_RECORD_CHEAT_ARG=true")
            if (period != null) add("$ADD_RECORD_PERIOD_ARG=${period.name}")
            if (memberId != null && memberId > 0L) add("$ADD_RECORD_MEMBER_ID_ARG=$memberId")
            if (timerInstanceId != null && timerInstanceId > 0L) {
                add("$ADD_RECORD_TIMER_INSTANCE_ARG=$timerInstanceId")
            }
        }
        return if (params.isEmpty()) "add_record" else "add_record?${params.joinToString("&")}"
    }

    fun editRecord(recordId: Long): String = "edit_record/$recordId"

    fun reminderEdit(reminderId: Long): String = "reminder_edit/$reminderId"

    fun singleDay(days: Int, epochDay: Long, recordId: Long): String =
        "trends_day/$days/$epochDay/$recordId"

    fun exportReport(days: Int = 14): String = "export_report?$EXPORT_REPORT_DAYS_ARG=$days"
}

enum class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(Routes.HOME, "首页", Icons.Filled.Home, Icons.Outlined.Home),
    TRENDS(Routes.TRENDS, "趋势", Icons.AutoMirrored.Filled.ShowChart, Icons.AutoMirrored.Outlined.ShowChart),
    RECORDS(Routes.RECORDS, "记录", Icons.AutoMirrored.Filled.Assignment, Icons.AutoMirrored.Outlined.Assignment),
    PROFILE(Routes.PROFILE, "我的", Icons.Filled.Person, Icons.Outlined.Person),
}

val LeftTabs = listOf(BottomTab.HOME, BottomTab.TRENDS)

val RightTabs = listOf(BottomTab.RECORDS, BottomTab.PROFILE)
