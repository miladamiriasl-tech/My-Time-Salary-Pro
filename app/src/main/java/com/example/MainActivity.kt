package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.design.*
import com.example.feature.attendance.AttendanceScreen
import com.example.feature.calendar.CalendarScreen
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.drawer.*
import com.example.feature.payroll.PayrollScreen
import com.example.feature.reports.PdfPreviewScreen
import com.example.feature.reports.ReportsScreen
import com.example.feature.settings.AboutScreen
import com.example.feature.settings.BackupScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.WorkScheduleScreen
import com.example.ui.MainViewModel
import kotlinx.coroutines.launch

private data class NavItem(
    val route: String,
    val labelFa: String,
    val labelEn: String,
    val icon: ImageVector
)

private val bottomItems = listOf(
    NavItem("dashboard", "داشبورد", "Dashboard", Icons.Rounded.Dashboard),
    NavItem("calendar", "تقویم", "Calendar", Icons.Rounded.CalendarMonth),
    NavItem("attendance", "حضور و غیاب", "Attendance", Icons.Rounded.Fingerprint),
    NavItem("payroll", "حقوق", "Payroll", Icons.Rounded.AccountBalanceWallet),
    NavItem("reports", "گزارش‌ها", "Reports", Icons.Rounded.Assessment)
)

private val drawerItems = listOf(
    NavItem("timesheet", "تایم‌شیت ماهانه", "Timesheet", Icons.Rounded.TableRows),
    NavItem("leave", "مرخصی و غیبت", "Leave & Absence", Icons.Rounded.BeachAccess),
    NavItem("mission", "مأموریت‌های کاری", "Missions", Icons.Rounded.FlightTakeoff),
    NavItem("loans", "مدیریت وام و مساعده", "Loans", Icons.Rounded.RequestQuote),
    NavItem("data_mgmt", "مدیریت اطلاعات (اکسل)", "Excel & Data", Icons.Rounded.TableChart),
    NavItem("work_schedule", "برنامه کاری و شیفت‌ها", "Work Schedule", Icons.Rounded.Schedule),
    NavItem("settings", "تنظیمات برنامه", "Settings", Icons.Rounded.Settings),
    NavItem("backup", "پشتیبان‌گیری رمزگذاری‌شده", "Backup", Icons.Rounded.CloudDone),
    NavItem("about", "درباره برنامه", "About", Icons.Rounded.Info)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MyTimeSalaryApp
        setContent {
            val vm: MainViewModel = viewModel(
                factory = MainViewModel.Factory(app.container.repository, app.container.backupRepository)
            )
            val state by vm.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.themeMode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> systemDark
            }
            val isFa = state.settings.languageCode == "fa"

            MyTimeSalaryTheme(
                darkTheme = isDark,
                isPersian = isFa,
                accentHex = state.settings.accentColorHex,
                fontScaleMultiplier = state.settings.fontScaleMultiplier
            ) {
                val context = LocalContext.current
                val view = LocalView.current
                if (!view.isInEditMode) {
                    SideEffect {
                        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !isDark
                        controller.isAppearanceLightNavigationBars = !isDark
                    }
                }
                val toggleTheme: () -> Unit = {
                    vm.updateSettings(context) { it.copy(themeMode = if (isDark) "LIGHT" else "DARK") }
                }
                val navController = rememberNavController()
                val backEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backEntry?.destination?.route ?: "dashboard"
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }
                val clay = LocalClayColors.current

                LaunchedEffect(state.message, state.errorMessage) {
                    val msg = state.errorMessage ?: state.message
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        vm.clearMessage()
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    scrimColor = Color.Black.copy(alpha = 0.55f),
                    drawerContent = {
                        // Glassmorphic Drawer matching Screen 6 of the showcase
                        ModalDrawerSheet(
                            drawerContainerColor = if (clay.isDark) Color(0xE60B1829) else Color(0xF0F4F9FF),
                            drawerContentColor = clay.textPrimary,
                            modifier = Modifier
                                .widthIn(max = 285.dp)
                                .border(
                                    width = 1.dp,
                                    color = clay.glassBorder,
                                    shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                                )
                        ) {
                            Spacer(Modifier.height(26.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                SpatialBrandLogo(size = 64.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = if (isFa) "وقت و حقوق پرو" else "MY TIME & SALARY PRO",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = clay.textPrimary
                                )
                                Text(
                                    text = state.employee?.fullName?.takeIf { it.isNotBlank() } ?: "MY TIME & SALARY PRO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = clay.cyan
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                color = clay.glassBorder
                            )
                            drawerItems.forEach { item ->
                                val selected = currentRoute == item.route
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 3.dp)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) Brush.horizontalGradient(
                                                listOf(clay.primary.copy(alpha = 0.28f), clay.cyan.copy(alpha = 0.14f))
                                            ) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        )
                                        .then(
                                            if (selected) Modifier.border(1.dp, clay.cyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                            else Modifier
                                        )
                                        .clickable {
                                            scope.launch { drawerState.close() }
                                            navController.navigate(item.route) { launchSingleTop = true }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = if (selected) clay.cyan else clay.textSecondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (isFa) item.labelFa else item.labelEn,
                                        color = if (selected) clay.textPrimary else clay.textSecondary,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                color = clay.glassBorder
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(clay.secondarySurface)
                                    .border(1.dp, clay.glassBorder, RoundedCornerShape(16.dp))
                                    .clickable(onClick = toggleTheme)
                                    .testTag("drawer_theme_toggle")
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                        contentDescription = null,
                                        tint = if (isDark) clay.cyan else clay.orange,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (isDark) {
                                            if (isFa) "حالت تاریک" else "Dark Mode"
                                        } else {
                                            if (isFa) "حالت روشن" else "Light Mode"
                                        },
                                        color = clay.textPrimary,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                    )
                                }
                                Switch(
                                    checked = isDark,
                                    onCheckedChange = { checked ->
                                        vm.updateSettings(context) { it.copy(themeMode = if (checked) "DARK" else "LIGHT") }
                                    }
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                ) {
                    SpatialBackdrop {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (bottomItems.any { it.route == currentRoute }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        if (clay.isDark) Color(0xD9071321) else Color(0xE6EDF4FC)
                                                    )
                                                )
                                            )
                                            .windowInsetsPadding(WindowInsets.navigationBars)
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(if (clay.isDark) Color(0xCC0F2238) else Color(0xE6FFFFFF))
                                                .border(1.dp, clay.glassBorder, RoundedCornerShape(22.dp))
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            bottomItems.forEach { item ->
                                                val selected = currentRoute == item.route
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 52.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(
                                                            if (selected) clay.cyan.copy(alpha = 0.16f)
                                                            else Color.Transparent
                                                        )
                                                        .then(
                                                            if (selected) Modifier.border(
                                                                0.8.dp,
                                                                clay.cyan.copy(alpha = 0.45f),
                                                                RoundedCornerShape(16.dp)
                                                            ) else Modifier
                                                        )
                                                        .clickable {
                                                            navController.navigate(item.route) {
                                                                popUpTo("dashboard") { saveState = true }
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        }
                                                        .padding(vertical = 6.dp, horizontal = 2.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(
                                                        imageVector = item.icon,
                                                        contentDescription = if (isFa) item.labelFa else item.labelEn,
                                                        tint = if (selected) clay.cyan else clay.textSecondary,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = if (isFa) item.labelFa else item.labelEn,
                                                        maxLines = 1,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                                        ),
                                                        color = if (selected) clay.cyan else clay.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = "dashboard",
                                modifier = Modifier.padding(innerPadding)
                            ) {
                                composable("dashboard") {
                                    DashboardScreen(
                                        state = state,
                                        onClockIn = vm::clockIn,
                                        onClockOut = vm::clockOut,
                                        onStartBreak = vm::startBreak,
                                        onEndBreak = vm::endBreak,
                                        onOpenSettings = { navController.navigate("settings") },
                                        onOpenPayroll = { navController.navigate("payroll") },
                                        onOpenAttendance = { navController.navigate("attendance") },
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onToggleTheme = toggleTheme
                                    )
                                }
                                composable("calendar") {
                                    CalendarScreen(
                                        state = state,
                                        onSelectMonth = vm::selectMonth,
                                        onSelectDate = vm::selectDate,
                                        onQuickAddSession = vm::addManualSession,
                                        onQuickAddLeave = { d, paid, mins, r ->
                                            vm.addLeave(
                                                d,
                                                if (paid) com.example.core.database.entity.LeaveType.PAID_DAILY else com.example.core.database.entity.LeaveType.UNPAID_DAILY,
                                                paid, mins, r
                                            )
                                        },
                                        onQuickAddAbsence = { d, full, mins, r -> vm.addAbsence(d, full, mins, r, false) },
                                        onQuickAddMission = vm::addMission
                                    )
                                }
                                composable("attendance") {
                                    AttendanceScreen(
                                        state = state,
                                        onClockIn = vm::clockIn,
                                        onClockOut = vm::clockOut,
                                        onStartBreak = vm::startBreak,
                                        onEndBreak = vm::endBreak,
                                        onAddManualSession = vm::saveNewManualSession,
                                        onUpdateManualSession = vm::updateManualSession,
                                        onArchiveSession = vm::archiveSession
                                    )
                                }
                                composable("payroll") {
                                    PayrollScreen(
                                        state = state,
                                        onRecalculate = vm::recalculatePayroll,
                                        onUpdateTaxTable = vm::updateTaxTableConfig,
                                        onBuildSalaryPdf = { fmt -> vm.buildSalarySlipPdf(context, fmt) },
                                        onOpenSettings = { navController.navigate("settings") },
                                        onOpenPdfPreview = { navController.navigate("pdf_preview/SALARY") },
                                        onNotify = { msg, isErr -> if (isErr) vm.notifyError(msg) else vm.notifySuccess(msg) }
                                    )
                                }
                                composable("reports") {
                                    ReportsScreen(
                                        state = state,
                                        onBuildExcelBytes = vm::buildMonthlyTimesheetExcelBytes,
                                        onBuildTimesheetPdf = { fmt -> vm.buildMonthlyTimesheetPdf(context, fmt) },
                                        onBuildSalaryPdf = { fmt -> vm.buildSalarySlipPdf(context, fmt) },
                                        onNavigateToRoute = { route -> navController.navigate(route) },
                                        onNotify = { msg, isErr -> if (isErr) vm.notifyError(msg) else vm.notifySuccess(msg) }
                                    )
                                }
                                composable("pdf_preview/{type}") { entry ->
                                    val type = entry.arguments?.getString("type") ?: "SALARY"
                                    PdfPreviewScreen(
                                        state = state,
                                        previewType = type,
                                        onBuildSalaryPdf = { fmt -> vm.buildSalarySlipPdf(context, fmt) },
                                        onBuildTimesheetPdf = { fmt -> vm.buildMonthlyTimesheetPdf(context, fmt) },
                                        onBack = { navController.popBackStack() },
                                        onNotify = { msg, isErr -> if (isErr) vm.notifyError(msg) else vm.notifySuccess(msg) }
                                    )
                                }
                                composable("timesheet") {
                                    TimesheetScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onSelectMonth = vm::selectMonth,
                                        onOpenPdfPreview = { navController.navigate("pdf_preview/TIMESHEET") },
                                        onBuildExcelBytes = vm::buildMonthlyTimesheetExcelBytes,
                                        onNotify = { msg, isErr -> if (isErr) vm.notifyError(msg) else vm.notifySuccess(msg) }
                                    )
                                }
                                composable("leave") {
                                    LeaveAndHolidayScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onAddLeave = vm::addLeave,
                                        onAddAbsence = vm::addAbsence,
                                        onAddHoliday = vm::addHoliday
                                    )
                                }
                                composable("mission") {
                                    MissionsScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onAddMission = vm::addMission
                                    )
                                }
                                composable("loans") {
                                    LoansAndAdvancesScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onAddLoan = vm::addLoan,
                                        onAddAdvance = vm::addAdvance,
                                        onRecordLoanPayment = vm::recordLoanPayment
                                    )
                                }
                                composable("data_mgmt") {
                                    DataManagementExcelScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onBuildExcelBytes = vm::buildMonthlyTimesheetExcelBytes,
                                        onBuildCsvBytes = vm::buildMonthlyTimesheetCsvBytes,
                                        onPreviewImport = { uri, name -> vm.previewExcelImport(context, uri, name) },
                                        onConfirmImport = vm::confirmExcelImport,
                                        onDismissPreview = vm::dismissExcelPreview,
                                        onNotify = { msg, isErr -> if (isErr) vm.notifyError(msg) else vm.notifySuccess(msg) }
                                    )
                                }
                                composable("work_schedule") {
                                    WorkScheduleScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onSaveSchedule = vm::saveSchedule
                                    )
                                }
                                composable("settings") {
                                    SettingsScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onUpdateSettings = { tf -> vm.updateSettings(context, tf) },
                                        onUpdateProfile = { name, num, pos, comp, nid, ins, birth, bank ->
                                            vm.updateProfile(name, num, pos, comp, nid, ins, birth, bank)
                                        },
                                        onSaveSchedule = vm::saveSchedule,
                                        onSavePayrollConfig = vm::savePayrollConfig,
                                        onOpenWorkSchedule = { navController.navigate("work_schedule") }
                                    )
                                }
                                composable("backup") {
                                    BackupScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onCreateBackup = vm::createBackup,
                                        onPreviewLocalBackup = vm::previewLocalBackup,
                                        onPreviewExternalBackup = { uri, pwd -> vm.previewBackupFile(context, uri, pwd) },
                                        onConfirmRestore = vm::confirmRestoreBackup,
                                        onDismissPreview = vm::dismissBackupPreview,
                                        onUpdateSettings = { tf -> vm.updateSettings(context, tf) }
                                    )
                                }
                                composable("about") {
                                    AboutScreen(
                                        isFa = isFa,
                                        auditLogs = state.auditLogs,
                                        usePersianDigits = state.settings.usePersianDigits,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
