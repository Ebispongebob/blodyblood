package com.blodyblood.app.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.blodyblood.app.ui.addrecord.AddRecordScreen
import com.blodyblood.app.ui.export.ExportReportScreen
import com.blodyblood.app.ui.history.CalendarScreen
import com.blodyblood.app.ui.history.HistoryScreen
import com.blodyblood.app.ui.home.HomeScreen
import com.blodyblood.app.ui.members.FamilyMembersScreen
import com.blodyblood.app.ui.members.MemberAvatarPalette
import com.blodyblood.app.ui.members.MemberEditDialog
import com.blodyblood.app.ui.members.MemberSwitcherBottomSheet
import com.blodyblood.app.ui.members.MemberSwitcherViewModel
import com.blodyblood.app.ui.profile.AppUpdateHost
import com.blodyblood.app.ui.profile.AppUpdateViewModel
import com.blodyblood.app.ui.profile.BackupPrivacyScreen
import com.blodyblood.app.ui.profile.ProfileScreen
import com.blodyblood.app.ui.profile.TargetSettingsScreen
import com.blodyblood.app.ui.reminders.ReminderEditorScreen
import com.blodyblood.app.ui.reminders.RemindersScreen
import com.blodyblood.app.ui.theme.BlodyTheme
import com.blodyblood.app.ui.trends.SingleDayScreen
import com.blodyblood.app.ui.trends.TrendsScreen
import kotlinx.coroutines.launch

private val TopLevelRoutes = setOf(
    Routes.HOME,
    Routes.TRENDS,
    Routes.RECORDS,
    Routes.PROFILE,
)

private val EditorRoutes = setOf(
    Routes.ADD_RECORD,
    Routes.EDIT_RECORD,
    Routes.REMINDER_CREATE,
    Routes.REMINDER_EDIT,
    Routes.TARGET_SETTINGS,
    Routes.BACKUP_PRIVACY,
)

@Composable
fun BlodyApp(
    navController: NavHostController = rememberNavController(),
    pendingNavEvent: ReminderNavEvent? = null,
    onConsumeNavEvent: (String) -> Unit = {},
    updateViewModel: AppUpdateViewModel = hiltViewModel(),
    reminderNavViewModel: ReminderNavViewModel = hiltViewModel(),
    memberSwitcherViewModel: MemberSwitcherViewModel = hiltViewModel(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == null || currentRoute in TopLevelRoutes
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val memberState by memberSwitcherViewModel.uiState.collectAsStateWithLifecycle()

    var showMemberSwitcherSheet by remember { mutableStateOf(false) }
    var showQuickAddMemberDialog by remember { mutableStateOf(false) }

    val navigateToTab: (BottomTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showTip: (String) -> Unit = { message ->
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val openCalendar: () -> Unit = {
        navController.navigate(Routes.CALENDAR) { launchSingleTop = true }
    }

    val openReminders: () -> Unit = {
        navController.navigate(Routes.REMINDERS) { launchSingleTop = true }
    }

    val openEditRecord: (Long) -> Unit = { recordId ->
        navController.navigate(Routes.editRecord(recordId)) { launchSingleTop = true }
    }

    val openFamilyMembers: () -> Unit = {
        navController.navigate(Routes.FAMILY_MEMBERS) { launchSingleTop = true }
    }

    val openMemberSwitcher: () -> Unit = {
        showMemberSwitcherSheet = true
    }

    LaunchedEffect(pendingNavEvent?.token) {
        val event = pendingNavEvent ?: return@LaunchedEffect
        if (reminderNavViewModel.hasConsumed(event.token)) {
            onConsumeNavEvent(event.token)
            return@LaunchedEffect
        }

        val activeRoute = navController.currentBackStackEntry?.destination?.route
        if (activeRoute != null && activeRoute in EditorRoutes) {
            reminderNavViewModel.markConsumed(event.token)
            onConsumeNavEvent(event.token)
            showTip("请先完成或退出当前编辑页面后再查看提醒")
            return@LaunchedEffect
        }

        val destination = reminderNavViewModel.resolve(event)
        when (destination) {
            is ResolvedReminderDestination.AddRecord -> {
                navController.navigate(
                    Routes.addRecord(
                        period = destination.period,
                        memberId = destination.memberId,
                        cheatMeal = destination.cheatMeal,
                        timerInstanceId = destination.timerInstanceId,
                    ),
                ) {
                    launchSingleTop = true
                }
            }
            is ResolvedReminderDestination.EditReminder -> {
                navController.navigate(Routes.reminderEdit(destination.reminderId)) {
                    launchSingleTop = true
                }
            }
            ResolvedReminderDestination.OpenReminders -> {
                navController.navigate(Routes.REMINDERS) { launchSingleTop = true }
            }
            ResolvedReminderDestination.OpenRecords -> {
                navController.navigate(Routes.RECORDS) { launchSingleTop = true }
            }
            is ResolvedReminderDestination.RemindersListWithTip -> {
                navController.navigate(Routes.REMINDERS) { launchSingleTop = true }
                showTip(destination.message)
            }
        }
        reminderNavViewModel.markConsumed(event.token)
        onConsumeNavEvent(event.token)
    }

    AppUpdateHost(updateViewModel)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        bottomBar = {
            if (showBottomBar) {
                BlodyBottomBar(
                    currentRoute = currentRoute,
                    onTabSelected = navigateToTab,
                    onAddClick = {
                        navController.navigate(Routes.addRecord()) { launchSingleTop = true }
                    },
                )
            }
        },
        snackbarHost = {
            if (currentRoute != Routes.REMINDERS) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (showBottomBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onAddRecordClick = {
                        navController.navigate(Routes.addRecord()) { launchSingleTop = true }
                    },
                    onViewAllRecordsClick = { navigateToTab(BottomTab.RECORDS) },
                    onCalendarClick = openCalendar,
                    onReminderClick = openReminders,
                    onEditRecordClick = openEditRecord,
                    onRecordDeleted = { showTip("记录已删除") },
                    onShowMessage = showTip,
                    onOpenMemberSwitcher = openMemberSwitcher,
                )
            }
            composable(Routes.TRENDS) {
                TrendsScreen(
                    onExportClick = { days ->
                        navController.navigate(Routes.exportReport(days)) { launchSingleTop = true }
                    },
                    onAddRecordClick = {
                        navController.navigate(Routes.addRecord()) { launchSingleTop = true }
                    },
                    onOpenSingleDay = { days, date, recordId ->
                        navController.navigate(
                            Routes.singleDay(days, date.toEpochDay(), recordId),
                        ) { launchSingleTop = true }
                    },
                    onOpenMemberSwitcher = openMemberSwitcher,
                )
            }
            composable(
                route = Routes.EXPORT_REPORT,
                arguments = listOf(
                    navArgument(Routes.EXPORT_REPORT_DAYS_ARG) {
                        type = NavType.IntType
                        defaultValue = 14
                    },
                ),
            ) {
                ExportReportScreen(
                    onBack = { navController.popBackStack() },
                    onAddRecordClick = {
                        navController.navigate(Routes.addRecord()) { launchSingleTop = true }
                    },
                    onShowMessage = showTip,
                )
            }
            composable(
                route = Routes.SINGLE_DAY,
                arguments = listOf(
                    navArgument(Routes.SINGLE_DAY_DAYS_ARG) { type = NavType.IntType },
                    navArgument(Routes.SINGLE_DAY_EPOCH_ARG) { type = NavType.LongType },
                    navArgument(Routes.SINGLE_DAY_RECORD_ID_ARG) { type = NavType.LongType },
                ),
            ) {
                SingleDayScreen(
                    onBack = { navController.popBackStack() },
                    onEditRecordClick = openEditRecord,
                    onRecordDeleted = { showTip("记录已删除") },
                    onShowMessage = showTip,
                )
            }
            composable(Routes.RECORDS) {
                HistoryScreen(
                    onCalendarClick = openCalendar,
                    onAddRecordClick = {
                        navController.navigate(Routes.addRecord()) { launchSingleTop = true }
                    },
                    onEditRecordClick = openEditRecord,
                    onRecordDeleted = { showTip("记录已删除") },
                    onShowMessage = showTip,
                    onOpenMemberSwitcher = openMemberSwitcher,
                )
            }
            composable(Routes.PROFILE) {
                ProfileScreen(
                    onCheckUpdate = updateViewModel::startUpdateCheck,
                    onOpenTargets = {
                        navController.navigate(Routes.TARGET_SETTINGS) { launchSingleTop = true }
                    },
                    onOpenExport = {
                        navController.navigate(Routes.exportReport()) { launchSingleTop = true }
                    },
                    onOpenReminders = openReminders,
                    onOpenBackup = {
                        navController.navigate(Routes.BACKUP_PRIVACY) { launchSingleTop = true }
                    },
                    onOpenFamilyMembers = openFamilyMembers,
                    onOpenMemberSwitcher = openMemberSwitcher,
                )
            }
            composable(Routes.FAMILY_MEMBERS) {
                FamilyMembersScreen(
                    onBack = { navController.popBackStack() },
                    onShowMessage = showTip,
                )
            }
            composable(Routes.TARGET_SETTINGS) {
                TargetSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        showTip("控糖目标与单位已保存")
                        navController.popBackStack()
                    },
                )
            }
            composable(Routes.BACKUP_PRIVACY) {
                BackupPrivacyScreen(
                    onBack = { navController.popBackStack() },
                    onShowMessage = showTip,
                )
            }
            composable(Routes.CALENDAR) {
                CalendarScreen(
                    onBack = { navController.popBackStack() },
                    onEditRecordClick = openEditRecord,
                    onRecordDeleted = { showTip("记录已删除") },
                    onShowMessage = showTip,
                )
            }
            composable(Routes.REMINDERS) {
                RemindersScreen(
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() },
                    onCreateReminder = {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        navController.navigate(Routes.REMINDER_CREATE) { launchSingleTop = true }
                    },
                    onEditReminder = { reminderId ->
                        snackbarHostState.currentSnackbarData?.dismiss()
                        navController.navigate(Routes.reminderEdit(reminderId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAddRecord = { period, memberId, cheatMeal ->
                        navController.navigate(Routes.addRecord(period, memberId, cheatMeal)) { launchSingleTop = true }
                    },
                    onShowMessage = showTip,
                )
            }
            composable(Routes.REMINDER_CREATE) {
                ReminderEditorScreen(
                    onBack = { navController.popBackStack() },
                    onCompleted = { message ->
                        showTip(message)
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = Routes.REMINDER_EDIT,
                arguments = listOf(
                    navArgument(Routes.REMINDER_EDIT_ARG) { type = NavType.LongType },
                ),
            ) {
                ReminderEditorScreen(
                    onBack = { navController.popBackStack() },
                    onCompleted = { message ->
                        showTip(message)
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = Routes.ADD_RECORD,
                arguments = listOf(
                    navArgument(Routes.ADD_RECORD_CHEAT_ARG) {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument(Routes.ADD_RECORD_PERIOD_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(Routes.ADD_RECORD_MEMBER_ID_ARG) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument(Routes.ADD_RECORD_TIMER_INSTANCE_ARG) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) {
                AddRecordScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        showTip("记录已保存")
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = Routes.EDIT_RECORD,
                arguments = listOf(
                    navArgument(Routes.EDIT_RECORD_ARG) { type = NavType.LongType },
                ),
            ) {
                AddRecordScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        showTip("修改已保存")
                        navController.popBackStack()
                    },
                )
            }
        }
    }

    if (showMemberSwitcherSheet) {
        MemberSwitcherBottomSheet(
            members = memberState.members,
            activeMemberId = memberState.activeMember.id,
            onSelectMember = { target ->
                showMemberSwitcherSheet = false
                if (target.id != memberState.activeMember.id) {
                    memberSwitcherViewModel.switchMember(target.id) {
                        showTip("已切换到「${target.name}」")
                    }
                }
            },
            onAddMemberClick = {
                memberSwitcherViewModel.clearAddError()
                showQuickAddMemberDialog = true
            },
            onManageMembersClick = {
                showMemberSwitcherSheet = false
                openFamilyMembers()
            },
            onDismiss = { showMemberSwitcherSheet = false },
        )
    }

    if (showQuickAddMemberDialog) {
        val nextColor = memberState.members.size % MemberAvatarPalette.size
        MemberEditDialog(
            title = "添加成员",
            initialName = "",
            initialColorIndex = nextColor,
            saving = memberState.addDialogSaving,
            errorMessage = memberState.addDialogError,
            onClearError = memberSwitcherViewModel::clearAddError,
            onDismiss = { showQuickAddMemberDialog = false },
            onSave = { name, colorIndex ->
                memberSwitcherViewModel.addMember(name, colorIndex) { created ->
                    showQuickAddMemberDialog = false
                    showMemberSwitcherSheet = false
                    showTip("已添加并切换到「${created.name}」")
                }
            },
        )
    }
}

@Composable
fun BlodyThemeApp(
    pendingNavEvent: ReminderNavEvent? = null,
    onConsumeNavEvent: (String) -> Unit = {},
) {
    BlodyTheme {
        BlodyApp(
            pendingNavEvent = pendingNavEvent,
            onConsumeNavEvent = onConsumeNavEvent,
        )
    }
}
