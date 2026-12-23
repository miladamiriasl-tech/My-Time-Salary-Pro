package com.example.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.DayStatus
import com.example.core.database.entity.PayrollStatus
import com.example.core.design.*
import com.example.domain.engine.AttendanceCalculator
import com.example.ui.MainUiState

@Composable
fun DashboardScreen(
    state: MainUiState,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onStartBreak: () -> Unit,
    onEndBreak: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayroll: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenDrawer: () -> Unit,
    onToggleTheme: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val cur = state.settings.currencyCode

    var showNotifications by remember { mutableStateOf(false) }

    val todayGreg = SimpleDate.fromEpochMillis(state.nowEpochMillis)
    val todayJalali = JalaliCalendarEngine.fromGregorian(todayGreg)
    val nowMinOfDay = SimpleDate.minuteOfDayFromEpoch(state.nowEpochMillis)
    val todayIso = todayGreg.toIsoString()

    val calc = state.latestPayrollResult?.entity
    val schedule = state.schedules.firstOrNull()
    val requiredToday = AttendanceCalculator.requiredMinutesForDate(todayGreg, schedule)

    val todayDay = state.recentDays.firstOrNull { it.day.dateIso == todayIso }
        ?: state.monthDays.firstOrNull { it.day.dateIso == todayIso }
    val todayBreakdown = remember(todayDay, state.nowEpochMillis, state.openSession, state.openBreak) {
        if (todayDay != null) {
            AttendanceCalculator.calculateDay(
                sessions = todayDay.sessions,
                breaks = todayDay.breaks,
                schedule = schedule,
                nowEpochMillis = state.nowEpochMillis
            )
        } else null
    }
    val todayWorkedMin = todayBreakdown?.netWorkMinutes ?: 0
    val progressToday = if (requiredToday > 0) (todayWorkedMin.toFloat() / requiredToday.toFloat()) else 0f

    val activeSession = state.openSession
    val activeBreak = state.openBreak
    val liveSeconds = remember(activeSession, activeBreak, todayDay, state.nowEpochMillis) {
        if (activeSession == null) 0L
        else {
            val grossSec = ((state.nowEpochMillis - activeSession.startEpochMillis) / 1000L).coerceAtLeast(0L)
            val breakSec = (todayDay?.breaks ?: emptyList())
                .filter { !it.isArchived && !it.isPaidBreak && it.workSessionId == activeSession.id }
                .sumOf { b ->
                    val bEnd = if (b.isOpen || b.endEpochMillis == null) {
                        state.nowEpochMillis.coerceAtLeast(b.startEpochMillis)
                    } else b.endEpochMillis
                    ((bEnd - b.startEpochMillis) / 1000L).coerceAtLeast(0L)
                }
            (grossSec - breakSec).coerceAtLeast(0L)
        }
    }

    val presentDaysCount = state.monthDays.count {
        it.day.status == DayStatus.PRESENT || it.day.status == DayStatus.INCOMPLETE
    }
    val bounds = JalaliCalendarEngine.monthBounds(state.selectedJalaliYear, state.selectedJalaliMonth)
    val workingDaysCount = remember(state.selectedJalaliYear, state.selectedJalaliMonth, schedule, state.holidays) {
        val holidaySet = state.holidays.filter { !it.isArchived && it.countsAsPaidDayOff }.map { it.dateIso }.toSet()
        var c = bounds.startGregorian
        var count = 0
        repeat(bounds.lengthDays) {
            if (!holidaySet.contains(c.toIsoString()) && AttendanceCalculator.requiredMinutesForDate(c, schedule) > 0) count++
            c = c.plusDays(1)
        }
        count
    }

    val warnings = state.latestPayrollResult?.warnings ?: emptyList()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Glass Header matching Screen 1
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    ClayIconButton(
                        icon = Icons.Rounded.Menu,
                        contentDescription = if (isFa) "منو" else "Menu",
                        onClick = onOpenDrawer,
                        tint = clay.cyan
                    )
                    Spacer(Modifier.width(8.dp))
                    SpatialBrandLogo(size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isFa) "وقت و حقوق پرو" else "MY TIME & SALARY",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = clay.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${JalaliCalendarEngine.weekdayName(todayGreg, isFa)} ${todayJalali.formatDisplay(isFa, p)} • ${
                                Formatters.formatMinuteOfDay(nowMinOfDay, state.settings.use24HourTime, p)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = clay.cyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ClayIconButton(
                        icon = if (clay.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (clay.isDark) {
                            if (isFa) "حالت روشن" else "Light Mode"
                        } else {
                            if (isFa) "حالت تاریک" else "Dark Mode"
                        },
                        onClick = onToggleTheme,
                        tint = if (clay.isDark) clay.orange else clay.primary,
                        testTag = "btn_toggle_theme"
                    )
                    Box {
                        ClayIconButton(
                            icon = Icons.Rounded.Notifications,
                            contentDescription = if (isFa) "اعلان‌ها" else "Notifications",
                            onClick = { showNotifications = true },
                            tint = if (warnings.isNotEmpty()) clay.orange else clay.textPrimary
                        )
                        if (warnings.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(9.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(clay.red)
                            )
                        }
                    }
                    ClayIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = if (isFa) "تنظیمات" else "Settings",
                        onClick = onOpenSettings
                    )
                }
            }
        }

        // Spatial Centerpiece Glowing Live Timer Ring (Screen 1)
        item {
            ClayCard(
                cornerRadius = 28.dp,
                borderColor = clay.cyan.copy(alpha = 0.45f),
                contentPadding = PaddingValues(18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val statusLabel = when {
                        activeBreak != null -> if (isFa) "در حال استراحت" else "On Break"
                        activeSession != null -> if (isFa) "در حال کار" else "Working"
                        else -> if (isFa) "آماده شروع کار" else "Ready"
                    }
                    val ringColor = when {
                        activeBreak != null -> clay.orange
                        activeSession != null -> clay.cyan
                        else -> clay.primary
                    }
                    SpatialGlowingRingProgress(
                        progress = if (activeSession != null) progressToday.coerceAtLeast(0.12f) else progressToday,
                        ringColor = ringColor,
                        secondaryColor = clay.primary,
                        strokeWidth = 10.dp,
                        size = 192.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ClayStatusBadge(statusLabel, ringColor)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = Formatters.formatSecondsAsHms(liveSeconds, p),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = clay.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = (if (isFa) "امروز: " else "Today: ") + Formatters.formatMinutesAsHm(todayWorkedMin, p),
                                style = MaterialTheme.typography.labelSmall,
                                color = clay.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Primary dual glass pill buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeSession == null) {
                            ClayButton(
                                text = if (isFa) "شروع کار" else "Start Work",
                                onClick = onClockIn,
                                containerColor = clay.teal,
                                icon = Icons.Rounded.PlayArrow,
                                modifier = Modifier.weight(1f),
                                testTag = "btn_clock_in"
                            )
                        } else {
                            ClayButton(
                                text = if (activeBreak == null) {
                                    if (isFa) "شروع استراحت" else "Start Break"
                                } else {
                                    if (isFa) "پایان استراحت" else "End Break"
                                },
                                onClick = if (activeBreak == null) onStartBreak else onEndBreak,
                                containerColor = if (activeBreak == null) clay.orange else clay.teal,
                                icon = if (activeBreak == null) Icons.Rounded.Coffee else Icons.Rounded.CheckCircle,
                                outlined = activeBreak == null,
                                modifier = Modifier.weight(1f),
                                testTag = if (activeBreak == null) "btn_start_break" else "btn_end_break"
                            )
                            ClayButton(
                                text = if (isFa) "پایان کار" else "End Work",
                                onClick = onClockOut,
                                containerColor = clay.red,
                                icon = Icons.Rounded.Stop,
                                modifier = Modifier.weight(1f),
                                testTag = "btn_clock_out"
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Signature Glass Stat Grid (روزهای کاری، اضافه‌کاری، حقوق تخمینی، کارکرد ماه)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = clay.textPrimary
                )
                ClayStatusBadge(
                    label = if (calc?.status == PayrollStatus.FINALIZED) {
                        if (isFa) "قطعی" else "Finalized"
                    } else {
                        if (isFa) "تخمینی / موقت" else "Estimated"
                    },
                    color = if (calc?.status == PayrollStatus.FINALIZED) clay.green else clay.orange
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayStatCard(
                        title = if (isFa) "روزهای کاری" else "Work Days",
                        value = "${Formatters.formatNumber(presentDaysCount.toLong(), p)} / ${Formatters.formatNumber(workingDaysCount.toLong(), p)}",
                        accentColor = clay.cyan,
                        icon = Icons.Rounded.CalendarMonth,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatCard(
                        title = if (isFa) "اضافه‌کاری" else "Overtime",
                        value = Formatters.formatMinutesAsHm(calc?.overtimeMinutes ?: 0, p),
                        accentColor = clay.orange,
                        icon = Icons.Rounded.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayStatCard(
                        title = if (isFa) "حقوق تخمینی" else "Estimated Pay",
                        value = Formatters.formatMoney(calc?.netSalaryMinorUnits ?: 0L, cur, isFa, p),
                        accentColor = clay.green,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenPayroll
                    )
                    ClayStatCard(
                        title = if (isFa) "کارکرد ماه" else "Month Work",
                        value = Formatters.formatMinutesAsHm(calc?.actualWorkMinutes ?: 0, p),
                        accentColor = clay.primary,
                        icon = Icons.Rounded.Schedule,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenAttendance
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayStatCard(
                        title = if (isFa) "شب‌کاری" else "Night",
                        value = Formatters.formatMinutesAsHm(calc?.nightWorkMinutes ?: 0, p),
                        accentColor = clay.purple,
                        icon = Icons.Rounded.DarkMode,
                        modifier = Modifier.weight(1f)
                    )
                    ClayStatCard(
                        title = if (isFa) "مرخصی / غیبت" else "Leave / Absence",
                        value = Formatters.formatMinutesAsHm((calc?.paidLeaveMinutes ?: 0) + (calc?.unpaidLeaveMinutes ?: 0), p),
                        subtitle = if (isFa) "غیبت: ${Formatters.formatMinutesAsHm(calc?.absenceMinutes ?: 0, p)}"
                        else "Abs: ${Formatters.formatMinutesAsHm(calc?.absenceMinutes ?: 0, p)}",
                        accentColor = clay.red,
                        icon = Icons.Rounded.BeachAccess,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Glowing Vertical Bar Chart Card (Screen 1 bottom preview)
        item {
            ClayChartCard(
                title = if (isFa) "ساعات کاری ماهانه" else "Monthly Working Hours",
                subtitle = if (isFa) "مقایسه کارکرد روزهای ثبت‌شده" else "Daily recorded work hours"
            ) {
                if (state.monthDays.isEmpty()) {
                    Text(
                        text = if (isFa) "هنوز کارکردی در این ماه ثبت نشده است." else "No attendance recorded for this month yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = clay.textSecondary
                    )
                } else {
                    val dailyTotals = remember(state.monthDays, schedule) {
                        state.monthDays.map { d ->
                            AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule).netWorkMinutes
                        }
                    }
                    val maxVal = (dailyTotals.maxOrNull() ?: 480).coerceAtLeast(1)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        val barCount = dailyTotals.size.coerceAtLeast(1)
                        val gap = 5.dp.toPx()
                        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(4f)
                        dailyTotals.forEachIndexed { idx, mins ->
                            val frac = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                            val bh = size.height * frac
                            val x = idx * (barW + gap)
                            drawRoundRect(
                                color = clay.cyan.copy(alpha = 0.08f),
                                topLeft = Offset(x, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    if (mins > 480) listOf(clay.orange, clay.red)
                                    else listOf(clay.cyan, clay.primary)
                                ),
                                topLeft = Offset(x, size.height - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                }
            }
        }

        // Recent Activity
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "فعالیت‌های اخیر" else "Recent Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = clay.textPrimary
                )
                TextButton(onClick = onOpenAttendance) {
                    Text(if (isFa) "مشاهده همه" else "View All", color = clay.cyan)
                }
            }
        }

        if (state.recentDays.isEmpty()) {
            item {
                ClayEmptyState(
                    icon = Icons.Rounded.HistoryToggleOff,
                    title = if (isFa) "هنوز رکوردی ثبت نشده" else "No records yet",
                    message = if (isFa) "با دکمه شروع کار یا ثبت دستی در بخش حضور و غیاب شروع کنید." else "Start by tapping Start Work or adding a manual session.",
                    actionLabel = if (isFa) "ثبت حضور" else "Record Attendance",
                    onAction = onOpenAttendance
                )
            }
        } else {
            items(state.recentDays.take(4), key = { it.day.id }) { item ->
                val bd = AttendanceCalculator.calculateDay(item.sessions, item.breaks, schedule, nowEpochMillis = state.nowEpochMillis)
                ClayCard(
                    cornerRadius = 18.dp,
                    borderColor = if (bd.hasOpenSession) clay.orange.copy(alpha = 0.4f) else clay.green.copy(alpha = 0.3f),
                    contentPadding = PaddingValues(13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Formatters.formatDigits(item.day.jalaliDateText, p),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = clay.textPrimary
                            )
                            Text(
                                text = (if (isFa) "کارکرد: " else "Worked: ") + Formatters.formatMinutesAsHm(bd.netWorkMinutes, p) +
                                    " • " + (if (isFa) "شیفت: " else "Sessions: ") + Formatters.formatNumber(item.sessions.count { !it.isArchived }.toLong(), p),
                                style = MaterialTheme.typography.labelSmall,
                                color = clay.textSecondary
                            )
                        }
                        ClayStatusBadge(
                            label = if (bd.hasOpenSession) {
                                if (isFa) "ناقص / باز" else "Open"
                            } else {
                                if (isFa) "ثبت شده" else item.day.status.name
                            },
                            color = if (bd.hasOpenSession) clay.orange else clay.green
                        )
                    }
                }
            }
        }
    }

    if (showNotifications) {
        ClayDialog(
            title = if (isFa) "مرکز اعلان‌ها و هشدارها" else "Notifications & Warnings",
            onDismiss = { showNotifications = false },
            confirmText = if (isFa) "بستن" else "Close",
            onConfirm = { showNotifications = false }
        ) {
            if (warnings.isEmpty()) {
                Text(
                    if (isFa) "هیچ هشدار یا ناهماهنگی فعالی وجود ندارد." else "No active warnings or inconsistencies.",
                    color = clay.textSecondary
                )
            } else {
                warnings.forEach { w ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = clay.orange, modifier = Modifier.size(18.dp))
                        Text(w, style = MaterialTheme.typography.bodyMedium, color = clay.textPrimary)
                    }
                }
            }
        }
    }
}
