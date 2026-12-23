package com.example.feature.drawer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.HolidayCategory
import com.example.core.database.entity.LeaveType
import com.example.core.design.*
import com.example.core.export.ImportConflictMode
import com.example.domain.engine.AttendanceCalculator
import com.example.ui.MainUiState

// ======================== SCREEN 8: MONTHLY TIMESHEET ========================
@Composable
fun TimesheetScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSelectMonth: (Int, Int) -> Unit,
    onOpenPdfPreview: () -> Unit = {},
    onBuildExcelBytes: (() -> ByteArray)? = null,
    onNotify: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val schedule = state.schedules.firstOrNull()

    val xlsxSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null && onBuildExcelBytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(onBuildExcelBytes()) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل اکسل تایم‌شیت ذخیره شد." else "Timesheet Excel saved.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره اکسل" else "Excel export failed", true)
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Overtime, 2=Night, 3=Open

    val filtered = remember(state.monthDays, searchQuery, filterTab, schedule) {
        state.monthDays.filter { d ->
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() || d.day.jalaliDateText.contains(q) || d.day.notes.contains(q, ignoreCase = true)
            val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule)
            val matchesFilter = when (filterTab) {
                1 -> bd.netWorkMinutes > (d.day.requiredWorkMinutes.takeIf { it > 0 } ?: 440)
                2 -> bd.nightWorkMinutes > 0
                3 -> bd.hasOpenSession
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val totals = remember(filtered, schedule) {
        var net = 0; var night = 0; var brk = 0; var req = 0
        filtered.forEach { d ->
            val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule)
            net += bd.netWorkMinutes; night += bd.nightWorkMinutes
            brk += bd.unpaidBreakMinutes; req += d.day.requiredWorkMinutes
        }
        listOf(net, night, brk, req)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "تایم‌شیت ماهانه" else "Monthly Timesheet",
                subtitle = "${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}",
                onBack = onBack,
                trailing = {
                    Row {
                        ClayIconButton(Icons.Rounded.ChevronRight, "Prev", { onSelectMonth(state.selectedJalaliYear, state.selectedJalaliMonth - 1) }, tint = clay.cyan)
                        ClayIconButton(Icons.Rounded.ChevronLeft, "Next", { onSelectMonth(state.selectedJalaliYear, state.selectedJalaliMonth + 1) }, tint = clay.cyan)
                    }
                }
            )
        }
        item {
            ClayTabBar(
                tabs = listOf(
                    if (isFa) "همه" else "All",
                    if (isFa) "اضافه‌کار" else "OT",
                    if (isFa) "شب‌کاری" else "Night",
                    if (isFa) "باز" else "Open"
                ),
                selectedIndex = filterTab,
                onTabSelected = { filterTab = it }
            )
            Spacer(Modifier.height(8.dp))
            ClayInput(searchQuery, { searchQuery = it }, if (isFa) "جستجو در تاریخ یا یادداشت" else "Search date or notes")
        }
        if (filtered.isEmpty()) {
            item {
                ClayEmptyState(
                    icon = Icons.Rounded.TableRows,
                    title = if (isFa) "موردی یافت نشد" else "No rows",
                    message = if (isFa) "هیچ سابقه حضوری مطابق فیلتر فعلی ثبت نشده است." else "No attendance matches the filter."
                )
            }
        } else {
            items(filtered, key = { it.day.id }) { d ->
                val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule)
                val date = SimpleDate.parseIso(d.day.dateIso)
                ClayCard(cornerRadius = 18.dp, borderColor = if (bd.hasOpenSession) clay.orange.copy(alpha = 0.45f) else clay.cyan.copy(alpha = 0.25f), contentPadding = PaddingValues(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${Formatters.formatDigits(d.day.jalaliDateText, p)} (${date?.let { JalaliCalendarEngine.weekdayName(it, isFa) } ?: ""})",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = clay.textPrimary
                        )
                        ClayStatusBadge(if (bd.hasOpenSession) if (isFa) "باز" else "Open" else if (isFa) "ثبت شده" else d.day.status.name, if (bd.hasOpenSession) clay.orange else clay.green)
                    }
                    Spacer(Modifier.height(4.dp))
                    val inStr = bd.earliestEntryMinute?.let { Formatters.formatMinuteOfDay(it, state.settings.use24HourTime, p) } ?: "-"
                    val outStr = bd.latestExitMinute?.let { Formatters.formatMinuteOfDay(it, state.settings.use24HourTime, p) } ?: "-"
                    Text(
                        "${if (isFa) "ورود" else "In"}: $inStr  |  ${if (isFa) "خروج" else "Out"}: $outStr  |  ${if (isFa) "خالص" else "Net"}: ${Formatters.formatMinutesAsHm(bd.netWorkMinutes, p)}  |  ${if (isFa) "شب" else "Night"}: ${Formatters.formatMinutesAsHm(bd.nightWorkMinutes, p)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = clay.textSecondary
                    )
                    if (d.day.notes.isNotBlank()) {
                        Text(d.day.notes, style = MaterialTheme.typography.labelSmall, color = clay.textPrimary)
                    }
                }
            }
        }
        // Summary Footer + Print Button (Screen 8 bottom)
        item {
            ClayCard(cornerRadius = 20.dp, borderColor = clay.cyan.copy(alpha = 0.45f)) {
                Text(
                    text = "${if (isFa) "جمع کارکرد: " else "Total Net: "}${Formatters.formatMinutesAsHm(totals[0], p)}  |  ${if (isFa) "موظفی: " else "Req: "}${Formatters.formatMinutesAsHm(totals[3], p)}  |  ${if (isFa) "شب: " else "Night: "}${Formatters.formatMinutesAsHm(totals[1], p)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = clay.cyan
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (onBuildExcelBytes != null) {
                        ClayButton(
                            text = if (isFa) "خروجی اکسل" else "Excel",
                            icon = Icons.Rounded.TableChart,
                            containerColor = clay.teal,
                            outlined = true,
                            onClick = { xlsxSaver.launch("timesheet_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.xlsx") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ClayButton(
                        text = if (isFa) "چاپ PDF" else "Print PDF",
                        icon = Icons.Rounded.Print,
                        containerColor = clay.primary,
                        outlined = true,
                        onClick = onOpenPdfPreview,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

// ======================== SCREEN 7: LEAVE, ABSENCE & HOLIDAYS ========================
@Composable
fun LeaveAndHolidayScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onAddLeave: (SimpleDate, LeaveType, Boolean, Int, String) -> Unit,
    onAddAbsence: (SimpleDate, Boolean, Int, String, Boolean) -> Unit,
    onAddHoliday: (SimpleDate, String, HolidayCategory, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    var tab by remember { mutableIntStateOf(0) }

    var dateText by remember { mutableStateOf(JalaliCalendarEngine.todayJalali().formatSlash(false)) }
    var minsText by remember { mutableStateOf("") }
    var reasonText by remember { mutableStateOf("") }
    var leaveType by remember { mutableStateOf(LeaveType.PAID_DAILY) }
    var isPaid by remember { mutableStateOf(true) }
    var holidayCategory by remember { mutableStateOf(HolidayCategory.COMPANY) }

    val annualMin = state.payrollConfigs.firstOrNull()?.annualPaidLeaveAllowanceMinutes ?: (26 * 440)
    val usedPaidMin = state.leaves.filter { !it.isArchived && it.isPaid && it.deductsFromBalance }.sumOf { it.durationMinutes }
    val remainingDays = ((annualMin - usedPaidMin).coerceAtLeast(0)) / 440f
    val leaveProgress = if (annualMin > 0) (annualMin - usedPaidMin).coerceAtLeast(0).toFloat() / annualMin.toFloat() else 0f

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "مرخصی، غیبت و تعطیلات" else "Leave, Absence & Holidays",
                onBack = onBack
            )
            Spacer(Modifier.height(8.dp))
            ClayTabBar(
                tabs = listOf(if (isFa) "مرخصی" else "Leave", if (isFa) "غیبت" else "Absence", if (isFa) "تعطیلات" else "Holidays"),
                selectedIndex = tab,
                onTabSelected = { tab = it }
            )
        }

        // Remaining Leave Ring Gauge Hero (Screen 7)
        if (tab == 0) {
            item {
                ClayCard(cornerRadius = 24.dp, borderColor = clay.cyan.copy(alpha = 0.4f)) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        SpatialGlowingRingProgress(
                            progress = leaveProgress,
                            ringColor = clay.cyan,
                            secondaryColor = clay.teal,
                            strokeWidth = 9.dp,
                            size = 148.dp
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (isFa) "مانده مرخصی" else "Remaining", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                                Text(
                                    "${Formatters.formatNumber(remainingDays.toLong(), p)} ${if (isFa) "روز" else "d"}",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = clay.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            ClayCard {
                ClayInput(dateText, { dateText = it }, if (isFa) "تاریخ شمسی (YYYY/MM/DD)" else "Jalali Date")
                Spacer(Modifier.height(8.dp))
                when (tab) {
                    0 -> {
                        ClayDropdown(
                            label = if (isFa) "نوع مرخصی" else "Leave Category",
                            options = listOf(LeaveType.PAID_DAILY, LeaveType.PAID_HOURLY, LeaveType.SICK, LeaveType.UNPAID_DAILY, LeaveType.UNPAID_HOURLY),
                            selected = leaveType,
                            optionLabel = {
                                when (it) {
                                    LeaveType.PAID_DAILY -> if (isFa) "استحقاقی روزانه (باحقوق)" else "Paid Daily"
                                    LeaveType.PAID_HOURLY -> if (isFa) "استحقاقی ساعتی (باحقوق)" else "Paid Hourly"
                                    LeaveType.SICK -> if (isFa) "استعلاجی (باحقوق)" else "Sick Leave"
                                    LeaveType.UNPAID_DAILY -> if (isFa) "بدون حقوق روزانه" else "Unpaid Daily"
                                    LeaveType.UNPAID_HOURLY -> if (isFa) "بدون حقوق ساعتی" else "Unpaid Hourly"
                                    else -> it.name
                                }
                            },
                            onSelected = { t ->
                                leaveType = t
                                isPaid = t == LeaveType.PAID_DAILY || t == LeaveType.PAID_HOURLY || t == LeaveType.SICK
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        ClayInput(minsText, { minsText = it }, if (isFa) "مدت به دقیقه (مثلاً 440 روزانه)" else "Duration (minutes)")
                        Spacer(Modifier.height(8.dp))
                        ClayInput(reasonText, { reasonText = it }, if (isFa) "علت مرخصی" else "Reason")
                        Spacer(Modifier.height(10.dp))
                        ClayButton(
                            text = if (isFa) "+ ثبت مرخصی" else "+ Add Leave",
                            containerColor = clay.primary,
                            onClick = {
                                val jd = JalaliDate.parseSlash(dateText) ?: return@ClayButton
                                val m = JalaliCalendarEngine.toEnglishDigits(minsText).toIntOrNull() ?: 440
                                onAddLeave(JalaliCalendarEngine.toGregorian(jd), leaveType, isPaid, m, reasonText)
                                minsText = ""; reasonText = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    1 -> {
                        ClayInput(minsText, { minsText = it }, if (isFa) "مدت غیبت (دقیقه)" else "Absence Duration (min)")
                        Spacer(Modifier.height(8.dp))
                        ClayInput(reasonText, { reasonText = it }, if (isFa) "علت" else "Reason")
                        Spacer(Modifier.height(10.dp))
                        ClayButton(
                            text = if (isFa) "+ ثبت غیبت" else "+ Add Absence",
                            containerColor = clay.red,
                            onClick = {
                                val jd = JalaliDate.parseSlash(dateText) ?: return@ClayButton
                                val m = JalaliCalendarEngine.toEnglishDigits(minsText).toIntOrNull() ?: 440
                                onAddAbsence(JalaliCalendarEngine.toGregorian(jd), m >= 400, m, reasonText, false)
                                minsText = ""; reasonText = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    2 -> {
                        ClayDropdown(
                            label = if (isFa) "دسته‌بندی مستقل تعطیلی" else "Holiday Category",
                            options = HolidayCategory.entries,
                            selected = holidayCategory,
                            optionLabel = { it.name },
                            onSelected = { holidayCategory = it }
                        )
                        Spacer(Modifier.height(8.dp))
                        ClayInput(reasonText, { reasonText = it }, if (isFa) "عنوان تعطیلی" else "Holiday Title")
                        Spacer(Modifier.height(10.dp))
                        ClayButton(
                            text = if (isFa) "+ ثبت تعطیلی" else "+ Add Holiday",
                            containerColor = clay.purple,
                            onClick = {
                                val jd = JalaliDate.parseSlash(dateText) ?: return@ClayButton
                                if (reasonText.isBlank()) return@ClayButton
                                onAddHoliday(JalaliCalendarEngine.toGregorian(jd), reasonText, holidayCategory, true)
                                reasonText = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        when (tab) {
            0 -> items(state.leaves.filter { !it.isArchived }, key = { it.id }) { l ->
                val jalaliDate = SimpleDate.parseIso(l.dateIso)?.let {
                    JalaliCalendarEngine.fromGregorian(it).formatDisplay(isFa, p)
                } ?: Formatters.formatDigits(l.dateIso, p)
                ClayCard(cornerRadius = 18.dp, borderColor = (if (l.isPaid) clay.cyan else clay.orange).copy(alpha = 0.35f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(jalaliDate, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                        ClayStatusBadge(if (l.isPaid) if (isFa) "با حقوق" else "Paid" else if (isFa) "بدون حقوق" else "Unpaid", if (l.isPaid) clay.cyan else clay.orange)
                    }
                    Text("${Formatters.formatMinutesAsHm(l.durationMinutes, p)} • ${l.reason}", style = MaterialTheme.typography.bodyMedium, color = clay.textSecondary)
                }
            }
            1 -> items(state.absences.filter { !it.isArchived }, key = { it.id }) { a ->
                val jalaliDate = SimpleDate.parseIso(a.dateIso)?.let {
                    JalaliCalendarEngine.fromGregorian(it).formatDisplay(isFa, p)
                } ?: Formatters.formatDigits(a.dateIso, p)
                ClayCard(cornerRadius = 18.dp, borderColor = clay.red.copy(alpha = 0.35f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(jalaliDate, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                        ClayStatusBadge(Formatters.formatMinutesAsHm(a.durationMinutes, p), clay.red)
                    }
                    Text(a.reason, style = MaterialTheme.typography.bodyMedium, color = clay.textSecondary)
                }
            }
            2 -> items(state.holidays.filter { !it.isArchived }, key = { it.id }) { h ->
                val jalaliLabel = SimpleDate.parseIso(h.dateIso)?.let {
                    JalaliCalendarEngine.fromGregorian(it).formatDisplay(isFa, p)
                } ?: h.dateIso
                ClayCard(cornerRadius = 18.dp, borderColor = clay.purple.copy(alpha = 0.3f), contentPadding = PaddingValues(13.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(h.title, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                            Text(jalaliLabel, style = MaterialTheme.typography.labelSmall, color = clay.cyan)
                        }
                        ClayStatusBadge(h.category.name, if (h.category == HolidayCategory.OFFICIAL) clay.red else clay.purple)
                    }
                }
            }
        }
    }
}

// ======================== SCREEN 10: BUSINESS MISSIONS ========================
@Composable
fun MissionsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onAddMission: (SimpleDate, String, String, String, Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val cur = state.settings.currencyCode

    var dateText by remember { mutableStateOf(JalaliCalendarEngine.todayJalali().formatSlash(false)) }
    var startText by remember { mutableStateOf("") }
    var endText by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var allowance by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    val activeMissions = state.missions.filter { !it.isArchived }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "مأموریت‌های کاری" else "Business Missions", onBack = onBack)
        }
        // Purple-Glow Hero Card (Screen 10)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            if (clay.isDark) listOf(Color(0xFF341F59), Color(0xFF1D2245))
                            else listOf(Color(0xFFF3E8FF), Color(0xFFE0E7FF))
                        )
                    )
                    .border(1.dp, clay.purple.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(clay.purple.copy(alpha = if (clay.isDark) 0.25f else 0.16f))
                            .border(1.dp, clay.purple.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.FlightTakeoff,
                            contentDescription = null,
                            tint = if (clay.isDark) Color.White else clay.purple,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text(
                            if (isFa) "مأموریت‌های ثبت‌شده" else "Recorded Missions",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clay.isDark) Color(0xFFDDD6FE) else clay.purple
                        )
                        Text(
                            "${Formatters.formatNumber(activeMissions.size.toLong(), p)} ${if (isFa) "مورد" else "items"}",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (clay.isDark) Color.White else clay.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        val totalAllowance = activeMissions.sumOf { it.allowanceMinorUnits }
                        Text(
                            "${if (isFa) "مجموع حق مأموریت: " else "Total Allowance: "}${Formatters.formatMoney(totalAllowance, cur, isFa, p)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clay.isDark) Color(0xFFC4B5FD) else clay.purple
                        )
                    }
                }
            }
        }
        item {
            ClayCard {
                ClayInput(dateText, { dateText = it }, if (isFa) "تاریخ شمسی" else "Jalali Date")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClayInput(startText, { startText = it }, if (isFa) "شروع" else "Start", placeholder = "08:00", modifier = Modifier.weight(1f))
                    ClayInput(endText, { endText = it }, if (isFa) "پایان" else "End", placeholder = "16:00", modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                ClayInput(location, { location = it }, if (isFa) "محل مأموریت" else "Location")
                Spacer(Modifier.height(8.dp))
                ClayInput(allowance, { allowance = it }, if (isFa) "فوق‌العاده مأموریت (ریال)" else "Allowance (IRR)")
                Spacer(Modifier.height(8.dp))
                ClayInput(desc, { desc = it }, if (isFa) "توضیحات" else "Description")
                Spacer(Modifier.height(10.dp))
                ClayButton(
                    text = if (isFa) "+ ثبت مأموریت جدید" else "+ Save Mission",
                    containerColor = clay.purple,
                    onClick = {
                        val jd = JalaliDate.parseSlash(dateText) ?: return@ClayButton
                        val al = JalaliCalendarEngine.toEnglishDigits(allowance).toLongOrNull() ?: 0L
                        onAddMission(JalaliCalendarEngine.toGregorian(jd), startText, endText, location, al, desc)
                        startText = ""; endText = ""; location = ""; allowance = ""; desc = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        items(activeMissions, key = { it.id }) { m ->
            ClayCard(cornerRadius = 18.dp, borderColor = clay.purple.copy(alpha = 0.35f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = clay.purple, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(m.location, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                    }
                    ClayStatusBadge(Formatters.formatMoney(m.allowanceMinorUnits, cur, isFa, p), clay.purple)
                }
                val jalaliDate = SimpleDate.parseIso(m.dateIso)?.let {
                    JalaliCalendarEngine.fromGregorian(it).formatDisplay(isFa, p)
                } ?: Formatters.formatDigits(m.dateIso, p)
                Text("$jalaliDate • ${Formatters.formatMinutesAsHm(m.durationMinutes, p)}", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                if (m.description.isNotBlank()) Text(m.description, style = MaterialTheme.typography.bodyMedium, color = clay.textPrimary)
            }
        }
    }
}

// ======================== SCREEN 9: LOANS & ADVANCES ========================
@Composable
fun LoansAndAdvancesScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onAddLoan: (String, Long, Int, Long) -> Unit,
    onAddAdvance: (String, Long) -> Unit,
    onRecordLoanPayment: (com.example.core.database.entity.LoanEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val cur = state.settings.currencyCode

    var tab by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var installments by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf("") }

    val activeLoans = state.loans.filter { !it.isArchived }
    val totalRemaining = activeLoans.sumOf { it.remainingBalanceMinorUnits }
    val totalPrincipal = activeLoans.sumOf { it.principalMinorUnits }.coerceAtLeast(1L)
    val paidRatio = ((totalPrincipal - totalRemaining).coerceAtLeast(0L).toFloat() / totalPrincipal.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "وام و مساعده" else "Loans & Advances", onBack = onBack)
            Spacer(Modifier.height(8.dp))
            ClayTabBar(listOf(if (isFa) "وام‌ها" else "Loans", if (isFa) "مساعده ماه" else "Advances"), tab, { tab = it })
        }
        // Luminous Teal Loan Balance Hero Card (Screen 9)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            if (clay.isDark) listOf(Color(0xFF0E3E4F), Color(0xFF102A43))
                            else listOf(Color(0xFFE0F2FE), Color(0xFFCCFBF1))
                        )
                    )
                    .border(1.dp, clay.cyan.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "مانده کل وام:" else "Total Loan Balance:", style = MaterialTheme.typography.labelSmall, color = clay.cyan)
                    Text(
                        Formatters.formatMoney(totalRemaining, cur, isFa, p),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                        color = if (clay.isDark) Color.White else clay.textPrimary
                    )
                    ClayProgressBar(progress = paidRatio, color = clay.cyan)
                }
            }
        }
        item {
            ClayCard {
                ClayInput(title, { title = it }, if (isFa) "عنوان" else "Title")
                Spacer(Modifier.height(8.dp))
                ClayInput(amount, { amount = it }, if (isFa) "مبلغ (ریال)" else "Amount (IRR)")
                if (tab == 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayInput(installments, { installments = it }, if (isFa) "تعداد اقساط" else "Installments", modifier = Modifier.weight(1f))
                        ClayInput(monthly, { monthly = it }, if (isFa) "قسط ماهانه (ریال)" else "Monthly (IRR)", modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(10.dp))
                ClayButton(
                    text = if (isFa) "+ ثبت وام یا مساعده" else "+ Save",
                    containerColor = clay.primary,
                    onClick = {
                        val amt = JalaliCalendarEngine.toEnglishDigits(amount).toLongOrNull() ?: return@ClayButton
                        if (tab == 0) {
                            val cnt = JalaliCalendarEngine.toEnglishDigits(installments).toIntOrNull() ?: 1
                            val mo = JalaliCalendarEngine.toEnglishDigits(monthly).toLongOrNull() ?: (amt / cnt.coerceAtLeast(1))
                            onAddLoan(title.ifBlank { "وام" }, amt, cnt, mo)
                        } else {
                            onAddAdvance(title.ifBlank { "مساعده" }, amt)
                        }
                        title = ""; amount = ""; installments = ""; monthly = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (tab == 0) {
            items(activeLoans, key = { it.id }) { loan ->
                val paidCount = loan.paidInstallments
                val totalCount = loan.totalInstallments.coerceAtLeast(1)
                val loanPaidRatio = ((loan.principalMinorUnits - loan.remainingBalanceMinorUnits).coerceAtLeast(0L).toFloat() /
                    loan.principalMinorUnits.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                ClayCard(cornerRadius = 18.dp, borderColor = (if (loan.isSettled) clay.green else clay.orange).copy(alpha = 0.4f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(loan.title, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                        ClayStatusBadge(if (loan.isSettled) if (isFa) "تسویه" else "Settled" else if (isFa) "در حال پرداخت" else "Active", if (loan.isSettled) clay.green else clay.orange)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${if (isFa) "اقساط: " else "Installments: "}${Formatters.formatNumber(paidCount.toLong(), p)} / ${Formatters.formatNumber(totalCount.toLong(), p)} • ${if (isFa) "قسط: " else "Monthly: "}${Formatters.formatMoney(loan.monthlyInstallmentMinorUnits, cur, isFa, p)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = clay.textSecondary
                    )
                    Text(
                        "${if (isFa) "مانده: " else "Balance: "}${Formatters.formatMoney(loan.remainingBalanceMinorUnits, cur, isFa, p)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = clay.cyan
                    )
                    Spacer(Modifier.height(6.dp))
                    ClayProgressBar(progress = loanPaidRatio, color = if (loan.isSettled) clay.green else clay.cyan)
                    if (!loan.isSettled) {
                        Spacer(Modifier.height(8.dp))
                        ClayButton(
                            text = if (isFa) "ثبت پرداخت یک قسط" else "Record Installment Payment",
                            icon = Icons.Rounded.CheckCircle,
                            containerColor = clay.green,
                            outlined = true,
                            onClick = { onRecordLoanPayment(loan) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(state.advances.filter { !it.isArchived }, key = { it.id }) { adv ->
                ClayCard(cornerRadius = 18.dp, borderColor = clay.red.copy(alpha = 0.35f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(adv.title, fontWeight = FontWeight.Bold, color = clay.textPrimary)
                        Text(Formatters.formatMoney(adv.amountMinorUnits, cur, isFa, p), color = clay.red, fontWeight = FontWeight.Bold)
                    }
                    Text("${adv.targetJalaliYear}/${adv.targetJalaliMonth}", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                }
            }
        }
    }
}

// ======================== SCREEN 11: EXCEL DATA MANAGEMENT ========================
@Composable
fun DataManagementExcelScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onBuildExcelBytes: () -> ByteArray,
    onBuildCsvBytes: (() -> ByteArray)? = null,
    onPreviewImport: (Uri, String) -> Unit,
    onConfirmImport: (ImportConflictMode) -> Unit,
    onDismissPreview: () -> Unit,
    onNotify: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPreviewImport(uri, uri.lastPathSegment ?: "import.xlsx")
    }
    val exportSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(onBuildExcelBytes()) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل اکسل ذخیره شد." else "XLSX exported successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره فایل اکسل" else "XLSX export failed", true)
            }
        }
    }
    val csvSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null && onBuildCsvBytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(onBuildCsvBytes()) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل CSV ذخیره شد." else "CSV exported successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره CSV" else "CSV export failed", true)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "مدیریت اکسل" else "Excel Management", onBack = onBack)
        }
        // Dashed Teal Dropzone matching Screen 11
        item {
            SpatialDashedCard(
                borderColor = clay.teal,
                cornerRadius = 24.dp,
                onClick = { importPicker.launch(arrayOf("*/*")) }
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(clay.teal.copy(alpha = 0.16f))
                        .border(1.dp, clay.teal.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = clay.teal, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(if (isFa) "ورود فایل اکسل" else "Import Excel File", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isFa) "پشتیبانی از .xlsx و .csv با تشخیص خودکار ستون‌ها، پیش‌نمایش ردیف‌ها و مدیریت تداخل"
                    else "Supports .xlsx & .csv with auto header mapping, row preview, and conflict resolution",
                    style = MaterialTheme.typography.labelSmall,
                    color = clay.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(if (isFa) "خروجی اکسل چندبرگه (RTL)" else "Multi-Sheet RTL Export", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isFa) "شامل شیت تایم‌شیت ماهانه، خلاصه حقوق و جدول مالیاتی." else "Includes timesheet, payroll summary, and tax table sheets.",
                    style = MaterialTheme.typography.labelSmall,
                    color = clay.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(
                        text = if (isFa) "خروجی XLSX" else "Export XLSX",
                        icon = Icons.Rounded.FileDownload,
                        containerColor = clay.teal,
                        onClick = { exportSaver.launch("attendance_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.xlsx") },
                        modifier = Modifier.weight(1f)
                    )
                    if (onBuildCsvBytes != null) {
                        ClayButton(
                            text = if (isFa) "خروجی CSV" else "Export CSV",
                            icon = Icons.Rounded.Description,
                            containerColor = clay.cyan,
                            outlined = true,
                            onClick = { csvSaver.launch("attendance_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.csv") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    state.excelPreview?.let { preview ->
        var chosenMode by remember { mutableStateOf(ImportConflictMode.SKIP) }
        ClayDialog(
            title = if (isFa) "پیش‌نمایش ورود اطلاعات" else "Import Preview",
            onDismiss = onDismissPreview,
            confirmText = if (isFa) "اعمال ورود" else "Confirm Import",
            dismissText = if (isFa) "لغو" else "Cancel",
            onConfirm = { onConfirmImport(chosenMode) }
        ) {
            Text(
                "${preview.fileName}\n✓ ${preview.validCount} معتبر • ⚠ ${preview.conflictCount} تداخل • ✕ ${preview.errorCount} خطا",
                style = MaterialTheme.typography.bodyMedium,
                color = clay.textPrimary
            )
            // Compact row-level preview of first 8 rows (errors/conflicts highlighted)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                preview.rows.take(8).forEach { r ->
                    val statusColor = when {
                        r.error != null -> clay.red
                        r.hasConflict -> clay.orange
                        else -> clay.green
                    }
                    val detail = r.error ?: "${r.jalaliText} | ${r.entryTime}-${r.exitTime}" + if (r.hasConflict) " (تداخل)" else ""
                    Text(
                        text = "#${r.rowNumber}: $detail",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
                if (preview.rows.size > 8) {
                    Text(
                        text = if (isFa) "... و ${preview.rows.size - 8} ردیف دیگر" else "... and ${preview.rows.size - 8} more rows",
                        style = MaterialTheme.typography.labelSmall,
                        color = clay.textSecondary
                    )
                }
            }
            ClayDropdown(
                label = if (isFa) "رفتار با رکوردهای تکراری" else "Conflict Resolution",
                options = ImportConflictMode.entries,
                selected = chosenMode,
                optionLabel = {
                    when (it) {
                        ImportConflictMode.SKIP -> if (isFa) "رد کردن (Skip)" else "Skip"
                        ImportConflictMode.MERGE -> if (isFa) "ادغام (Merge)" else "Merge"
                        ImportConflictMode.REPLACE -> if (isFa) "جایگزینی (Replace)" else "Replace"
                    }
                },
                onSelected = { chosenMode = it }
            )
        }
    }
}
