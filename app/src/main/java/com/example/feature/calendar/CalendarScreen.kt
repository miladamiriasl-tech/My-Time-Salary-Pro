package com.example.feature.calendar

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.DayStatus
import com.example.core.design.*
import com.example.domain.engine.AttendanceCalculator
import com.example.ui.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    state: MainUiState,
    onSelectMonth: (Int, Int) -> Unit,
    onSelectDate: (SimpleDate) -> Unit,
    onQuickAddSession: (SimpleDate, String, String, String, String) -> Unit,
    onQuickAddLeave: (SimpleDate, Boolean, Int, String) -> Unit,
    onQuickAddAbsence: (SimpleDate, Boolean, Int, String) -> Unit,
    onQuickAddMission: (SimpleDate, String, String, String, Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val year = state.selectedJalaliYear
    val month = state.selectedJalaliMonth
    val todayGreg = SimpleDate.today()
    val bounds = remember(year, month) { JalaliCalendarEngine.monthBounds(year, month) }
    val firstWeekdayOffset = remember(bounds) { JalaliCalendarEngine.persianDayOfWeekIndex(bounds.startGregorian) }

    var showMonthPicker by remember { mutableStateOf(false) }
    var showAddDialogType by remember { mutableStateOf<String?>(null) }

    val dayMap = remember(state.monthDays) { state.monthDays.associateBy { it.day.dateIso } }
    val leaveMap = remember(state.leaves) { state.leaves.filter { !it.isArchived }.groupBy { it.dateIso } }
    val absenceMap = remember(state.absences) { state.absences.filter { !it.isArchived }.groupBy { it.dateIso } }
    val missionMap = remember(state.missions) { state.missions.filter { !it.isArchived }.groupBy { it.dateIso } }
    val holidayMap = remember(state.holidays) { state.holidays.filter { !it.isArchived }.associateBy { it.dateIso } }
    val schedule = state.schedules.firstOrNull()

    val selectedIso = state.selectedDate.toIsoString()
    val selectedDay = dayMap[selectedIso]
    val selectedJalali = JalaliCalendarEngine.fromGregorian(state.selectedDate)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "تقویم جلالی" else "Jalali Calendar",
                subtitle = if (JalaliCalendarEngine.isLeapYear(year)) {
                    if (isFa) "سال کبیسه (اسفند ۳۰ روز)" else "Leap Year (30 Esfand)"
                } else {
                    "${bounds.startGregorian.toIsoString()} .. ${bounds.endGregorian.toIsoString()}"
                }
            )
        }

        // Month & Year Glass Header
        item {
            ClayCard(cornerRadius = 22.dp, borderColor = clay.cyan.copy(alpha = 0.35f), contentPadding = PaddingValues(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ClayIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = if (isFa) "ماه قبل" else "Prev Month",
                        onClick = { onSelectMonth(year, month - 1) },
                        tint = clay.cyan
                    )
                    TextButton(onClick = { showMonthPicker = true }) {
                        Text(
                            text = "${JalaliCalendarEngine.persianMonthName(month)} ${Formatters.formatDigits(year.toString(), p)}",
                            style = MaterialTheme.typography.titleLarge,
                            color = clay.textPrimary
                        )
                    }
                    ClayIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = if (isFa) "ماه بعد" else "Next Month",
                        onClick = { onSelectMonth(year, month + 1) },
                        tint = clay.cyan
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = { onSelectMonth(year - 1, month) }) {
                        Text(if (isFa) "سال قبل" else "Prev Year", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                    }
                    TextButton(onClick = {
                        val t = JalaliCalendarEngine.todayJalali()
                        onSelectMonth(t.year, t.month)
                        onSelectDate(SimpleDate.today())
                    }) {
                        Text(if (isFa) "امروز" else "Today", style = MaterialTheme.typography.labelSmall, color = clay.cyan)
                    }
                    TextButton(onClick = { onSelectMonth(year + 1, month) }) {
                        Text(if (isFa) "سال بعد" else "Next Year", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                    }
                }
            }
        }

        // Sleek Spatial Jalali Month Grid
        item {
            ClayCard(cornerRadius = 24.dp, contentPadding = PaddingValues(12.dp)) {
                val weekdays = if (isFa) JalaliCalendarEngine.PERSIAN_WEEKDAY_SHORT else JalaliCalendarEngine.ENGLISH_WEEKDAY_SHORT
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdays.forEachIndexed { idx, w ->
                        Text(
                            text = w,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (idx == 6) clay.red else clay.textSecondary
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                val totalSlots = firstWeekdayOffset + bounds.lengthDays
                val rows = (totalSlots + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val slot = r * 7 + c
                                val dayNum = slot - firstWeekdayOffset + 1
                                if (dayNum in 1..bounds.lengthDays) {
                                    val greg = JalaliCalendarEngine.toGregorian(JalaliDate(year, month, dayNum))
                                    val iso = greg.toIsoString()
                                    val attDay = dayMap[iso]
                                    val isWeekend = c == 6 && !(schedule?.fridayIsWorkingDay ?: false)
                                    val color = when {
                                        holidayMap.containsKey(iso) -> clay.red
                                        attDay?.sessions?.any { it.isOpen && !it.isArchived } == true -> clay.orange
                                        attDay?.day?.status == DayStatus.PRESENT -> clay.green
                                        absenceMap.containsKey(iso) -> clay.red
                                        leaveMap[iso]?.any { it.isPaid } == true -> clay.cyan
                                        leaveMap[iso]?.any { !it.isPaid } == true -> clay.orange
                                        missionMap.containsKey(iso) -> clay.purple
                                        else -> null
                                    }
                                    ClayCalendarCell(
                                        dayLabel = Formatters.formatDigits(dayNum.toString(), p),
                                        isToday = greg == todayGreg,
                                        isSelected = greg == state.selectedDate,
                                        statusColor = color,
                                        isWeekend = isWeekend,
                                        onClick = { onSelectDate(greg) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Color Legend Pills (wrapping cleanly on narrow screens)
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClayStatusBadge(if (isFa) "حاضر" else "Present", clay.green)
                ClayStatusBadge(if (isFa) "تعطیل/غیبت" else "Holiday/Absent", clay.red)
                ClayStatusBadge(if (isFa) "مرخصی باحقوق" else "Paid Leave", clay.cyan)
                ClayStatusBadge(if (isFa) "بی‌حقوق / باز" else "Unpaid/Open", clay.orange)
                ClayStatusBadge(if (isFa) "مأموریت" else "Mission", clay.purple)
            }
        }

        // Selected Day Summary Glass Card (Screen 2 bottom card)
        item {
            val bd = selectedDay?.let {
                AttendanceCalculator.calculateDay(it.sessions, it.breaks, schedule, nowEpochMillis = state.nowEpochMillis)
            }
            val reqMin = AttendanceCalculator.requiredMinutesForDate(state.selectedDate, schedule)
            val hol = holidayMap[selectedIso]
            val dayLeaves = leaveMap[selectedIso] ?: emptyList()
            val dayAbs = absenceMap[selectedIso] ?: emptyList()
            val dayMissions = missionMap[selectedIso] ?: emptyList()

            ClayCard(cornerRadius = 24.dp, borderColor = clay.cyan.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${JalaliCalendarEngine.weekdayName(state.selectedDate, isFa)} ${selectedJalali.formatDisplay(isFa, p)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = clay.textPrimary
                        )
                        Text(
                            text = state.selectedDate.toIsoString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = clay.textSecondary
                        )
                    }
                    if (hol != null) {
                        ClayStatusBadge(hol.title, clay.red)
                    } else if (state.selectedDate > todayGreg) {
                        ClayStatusBadge(if (isFa) "روز آینده" else "Future Day", clay.cyan)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${if (isFa) "کارکرد خالص: " else "Net Work: "}${Formatters.formatMinutesAsHm(bd?.netWorkMinutes ?: 0, p)}  |  ${if (isFa) "موظفی: " else "Required: "}${Formatters.formatMinutesAsHm(reqMin, p)}  |  ${if (isFa) "شب‌کاری: " else "Night: "}${Formatters.formatMinutesAsHm(bd?.nightWorkMinutes ?: 0, p)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = clay.textPrimary
                )
                if (dayLeaves.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("${if (isFa) "مرخصی: " else "Leave: "}${dayLeaves.sumOf { it.durationMinutes }} min", style = MaterialTheme.typography.labelSmall, color = clay.cyan)
                }
                if (dayAbs.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("${if (isFa) "غیبت: " else "Absence: "}${dayAbs.sumOf { it.durationMinutes }} min", style = MaterialTheme.typography.labelSmall, color = clay.red)
                }
                if (dayMissions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("${if (isFa) "مأموریت: " else "Mission: "}${dayMissions.joinToString { it.location }}", style = MaterialTheme.typography.labelSmall, color = clay.purple)
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(
                        text = if (isFa) "ثبت حضور" else "Attendance",
                        onClick = { showAddDialogType = "ATTENDANCE" },
                        containerColor = clay.teal,
                        modifier = Modifier.weight(1f)
                    )
                    ClayButton(
                        text = if (isFa) "مرخصی" else "Leave",
                        onClick = { showAddDialogType = "LEAVE" },
                        containerColor = clay.primary,
                        outlined = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(
                        text = if (isFa) "غیبت" else "Absence",
                        onClick = { showAddDialogType = "ABSENCE" },
                        containerColor = clay.red,
                        outlined = true,
                        modifier = Modifier.weight(1f)
                    )
                    ClayButton(
                        text = if (isFa) "مأموریت" else "Mission",
                        onClick = { showAddDialogType = "MISSION" },
                        containerColor = clay.purple,
                        outlined = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showMonthPicker) {
        var yearText by remember { mutableStateOf(year.toString()) }
        var monthIdx by remember { mutableIntStateOf(month) }
        ClayDialog(
            title = if (isFa) "انتخاب مستقیم ماه و سال" else "Select Year & Month",
            onDismiss = { showMonthPicker = false },
            confirmText = if (isFa) "تأیید" else "Apply",
            dismissText = if (isFa) "انصراف" else "Cancel",
            onConfirm = {
                val y = JalaliCalendarEngine.toEnglishDigits(yearText).toIntOrNull() ?: year
                onSelectMonth(y.coerceIn(1, 3000), monthIdx.coerceIn(1, 12))
                showMonthPicker = false
            }
        ) {
            ClayInput(value = yearText, onValueChange = { yearText = it }, label = if (isFa) "سال شمسی" else "Jalali Year")
            ClayDropdown(
                label = if (isFa) "ماه" else "Month",
                options = (1..12).toList(),
                selected = monthIdx,
                optionLabel = { if (isFa) JalaliCalendarEngine.persianMonthName(it) else JalaliCalendarEngine.englishMonthName(it) },
                onSelected = { monthIdx = it }
            )
        }
    }

    when (showAddDialogType) {
        "ATTENDANCE" -> {
            var entry by remember { mutableStateOf("") }
            var exit by remember { mutableStateOf("") }
            var brk by remember { mutableStateOf("") }
            var notes by remember { mutableStateOf("") }
            ClayDialog(
                title = if (isFa) "ثبت شیفت جدید (خالی)" else "Add Work Session",
                onDismiss = { showAddDialogType = null },
                confirmText = if (isFa) "ذخیره" else "Save",
                dismissText = if (isFa) "انصراف" else "Cancel",
                onConfirm = {
                    onQuickAddSession(state.selectedDate, entry, exit, brk, notes)
                    showAddDialogType = null
                }
            ) {
                ClayInput(entry, { entry = it }, if (isFa) "ساعت ورود (مثال 07:30)" else "Entry (HH:mm)")
                ClayInput(exit, { exit = it }, if (isFa) "ساعت خروج (مثال 16:00 یا شب‌کاری 05:30)" else "Exit (HH:mm)")
                ClayInput(brk, { brk = it }, if (isFa) "استراحت (دقیقه)" else "Break (min)")
                ClayInput(notes, { notes = it }, if (isFa) "یادداشت" else "Notes")
            }
        }
        "LEAVE" -> {
            var isPaid by remember { mutableStateOf(true) }
            var mins by remember { mutableStateOf("") }
            var reason by remember { mutableStateOf("") }
            ClayDialog(
                title = if (isFa) "ثبت مرخصی" else "Add Leave",
                onDismiss = { showAddDialogType = null },
                confirmText = if (isFa) "ذخیره" else "Save",
                dismissText = if (isFa) "انصراف" else "Cancel",
                onConfirm = {
                    val m = JalaliCalendarEngine.toEnglishDigits(mins).toIntOrNull() ?: 440
                    onQuickAddLeave(state.selectedDate, isPaid, m, reason)
                    showAddDialogType = null
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = isPaid, onCheckedChange = { isPaid = it })
                    Text(if (isFa) "مرخصی باحقوق (استحقاقی)" else "Paid Leave", color = clay.textPrimary)
                }
                ClayInput(mins, { mins = it }, if (isFa) "مدت (دقیقه)" else "Duration (min)")
                ClayInput(reason, { reason = it }, if (isFa) "دلیل" else "Reason")
            }
        }
        "ABSENCE" -> {
            var mins by remember { mutableStateOf("") }
            var reason by remember { mutableStateOf("") }
            ClayDialog(
                title = if (isFa) "ثبت غیبت" else "Add Absence",
                onDismiss = { showAddDialogType = null },
                confirmText = if (isFa) "ذخیره" else "Save",
                dismissText = if (isFa) "انصراف" else "Cancel",
                onConfirm = {
                    val m = JalaliCalendarEngine.toEnglishDigits(mins).toIntOrNull() ?: 440
                    onQuickAddAbsence(state.selectedDate, m >= 400, m, reason)
                    showAddDialogType = null
                }
            ) {
                ClayInput(mins, { mins = it }, if (isFa) "مدت (دقیقه)" else "Duration (min)")
                ClayInput(reason, { reason = it }, if (isFa) "دلیل" else "Reason")
            }
        }
        "MISSION" -> {
            var start by remember { mutableStateOf("") }
            var end by remember { mutableStateOf("") }
            var loc by remember { mutableStateOf("") }
            var allow by remember { mutableStateOf("") }
            var desc by remember { mutableStateOf("") }
            ClayDialog(
                title = if (isFa) "ثبت مأموریت" else "Add Mission",
                onDismiss = { showAddDialogType = null },
                confirmText = if (isFa) "ذخیره" else "Save",
                dismissText = if (isFa) "انصراف" else "Cancel",
                onConfirm = {
                    val al = JalaliCalendarEngine.toEnglishDigits(allow).toLongOrNull() ?: 0L
                    onQuickAddMission(state.selectedDate, start, end, loc, al, desc)
                    showAddDialogType = null
                }
            ) {
                ClayInput(start, { start = it }, if (isFa) "شروع (HH:mm)" else "Start (HH:mm)")
                ClayInput(end, { end = it }, if (isFa) "پایان (HH:mm)" else "End (HH:mm)")
                ClayInput(loc, { loc = it }, if (isFa) "محل مأموریت" else "Location")
                ClayInput(allow, { allow = it }, if (isFa) "فوق‌العاده مأموریت (ریال)" else "Allowance (IRR)")
                ClayInput(desc, { desc = it }, if (isFa) "شرح" else "Description")
            }
        }
    }
}
