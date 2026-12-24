package com.example.feature.attendance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.BreakEntity
import com.example.core.database.entity.SessionSource
import com.example.core.database.entity.WorkSessionEntity
import com.example.core.design.*
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.AttendanceIssueSeverity
import com.example.ui.MainUiState
import kotlinx.coroutines.launch

@Composable
fun AttendanceScreen(
    state: MainUiState,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onStartBreak: () -> Unit,
    onEndBreak: () -> Unit,
    onAddManualSession: (SimpleDate, String, String, String, String, String, String) -> Unit,
    onUpdateManualSession: (String, SimpleDate, String, String, String, String, String, String) -> Unit,
    onArchiveSession: (WorkSessionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val schedule = state.schedules.firstOrNull()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Form fields (kept intact on validation errors; cleared only after a successful DB save)
    var dateText by remember { mutableStateOf(JalaliCalendarEngine.todayJalali().formatSlash(false)) }
    var entryText by remember { mutableStateOf("") }
    var exitText by remember { mutableStateOf("") }
    var breakStartText by remember { mutableStateOf("") }
    var breakEndText by remember { mutableStateOf("") }
    var breakMinText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var editingSessionId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<WorkSessionEntity?>(null) }
    var handledSaveVersion by remember { mutableStateOf(state.attendanceSaveVersion) }

    val resetForm: () -> Unit = {
        dateText = JalaliCalendarEngine.todayJalali().formatSlash(false)
        entryText = ""
        exitText = ""
        breakStartText = ""
        breakEndText = ""
        breakMinText = ""
        notesText = ""
        editingSessionId = null
        formError = null
    }

    // Clear the form ONLY when the ViewModel confirms the save succeeded.
    LaunchedEffect(state.attendanceSaveVersion) {
        if (state.attendanceSaveVersion != handledSaveVersion) {
            handledSaveVersion = state.attendanceSaveVersion
            resetForm()
        }
    }

    val activeSession = state.openSession
    val activeBreak = state.openBreak
    val todayIso = SimpleDate.fromEpochMillis(state.nowEpochMillis).toIsoString()
    val todayDay = state.recentDays.firstOrNull { it.day.dateIso == todayIso }
        ?: state.monthDays.firstOrNull { it.day.dateIso == todayIso }
    val todayActiveSessions = todayDay?.sessions?.filter { !it.isArchived }.orEmpty()

    val loadSessionIntoForm: (WorkSessionEntity, Boolean) -> Unit = { session, asCopy ->
        val sessionDate = SimpleDate.fromEpochMillis(session.startEpochMillis)
        val breaks = findSessionBreaks(state, session)
        val singleBreak = breaks.singleOrNull()
        dateText = JalaliCalendarEngine.fromGregorian(sessionDate).formatSlash(false)
        entryText = minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(session.startEpochMillis))
        exitText = session.endEpochMillis?.let { minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(it)) } ?: ""
        // Only preload an exact break window when the session has a single break. For multiple
        // breaks, preserve the total unpaid duration as break minutes so editing never changes
        // total break time silently.
        breakStartText = singleBreak?.let { minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(it.startEpochMillis)) } ?: ""
        breakEndText = singleBreak?.endEpochMillis?.let { minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(it)) } ?: ""
        breakMinText = if (breaks.isEmpty()) "" else {
            breaks.sumOf { b ->
                val bEnd = b.endEpochMillis ?: state.nowEpochMillis.coerceAtLeast(b.startEpochMillis)
                ((bEnd - b.startEpochMillis) / 60_000L).toInt().coerceAtLeast(0)
            }.toString()
        }
        notesText = session.notes
        editingSessionId = if (asCopy) null else session.id
        formError = null
        // Form item index: header + hero + (today title + N cards when present) then form.
        val formIndex = if (todayActiveSessions.isEmpty()) 2 else 3 + todayActiveSessions.size
        scope.launch { listState.animateScrollToItem(formIndex) }
    }

    val todayNetMin = todayDay?.let {
        AttendanceCalculator.calculateDay(it.sessions, it.breaks, schedule, nowEpochMillis = state.nowEpochMillis).netWorkMinutes
    } ?: 0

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "ثبت حضور و غیاب" else "Attendance",
                subtitle = if (isFa) "ثبت خودکار، چندشیفته، ویرایش و شب‌کاری" else "Auto punch, multi-session, editing & overnight"
            )
        }

        // Spatial Biometric Fingerprint Ring Hero
        item {
            ClayCard(
                cornerRadius = 28.dp,
                borderColor = (if (activeSession != null) clay.red else clay.cyan).copy(alpha = 0.45f),
                contentPadding = PaddingValues(vertical = 22.dp, horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val accent = when {
                        activeBreak != null -> clay.orange
                        activeSession != null -> clay.cyan
                        else -> clay.teal
                    }
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = accent.copy(alpha = 0.35f)),
                                onClick = { if (activeSession == null) onClockIn() else onClockOut() }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(accent.copy(alpha = 0.25f), Color.Transparent),
                                    radius = r
                                ),
                                radius = r
                            )
                            listOf(0.95f, 0.80f, 0.66f).forEachIndexed { idx, f ->
                                drawCircle(
                                    color = accent.copy(alpha = 0.14f + idx * 0.14f),
                                    radius = r * f,
                                    style = Stroke(width = if (idx == 2) 3.dp.toPx() else 1.5.dp.toPx())
                                )
                            }
                            drawCircle(
                                brush = Brush.radialGradient(
                                    if (clay.isDark) {
                                        listOf(Color(0xFF10314D), Color(0xFF0A1B2E))
                                    } else {
                                        listOf(Color.White, Color(0xFFE5F2FB))
                                    }
                                ),
                                radius = r * 0.62f
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = if (activeSession == null) "Clock In" else "Clock Out",
                                tint = accent,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (activeSession == null) {
                                    if (isFa) "شروع کار" else "Clock In"
                                } else {
                                    if (isFa) "پایان کار" else "Clock Out"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = clay.textPrimary
                            )
                            Text(
                                text = Formatters.formatSecondsAsHms(liveSeconds, p),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ClayButton(
                            text = if (isFa) "شروع استراحت" else "Start Break",
                            onClick = onStartBreak,
                            enabled = activeSession != null && activeBreak == null,
                            containerColor = clay.orange,
                            outlined = true,
                            icon = Icons.Rounded.Coffee,
                            modifier = Modifier.weight(1f)
                        )
                        ClayButton(
                            text = if (isFa) "پایان استراحت" else "End Break",
                            onClick = onEndBreak,
                            enabled = activeBreak != null,
                            containerColor = clay.teal,
                            icon = Icons.Rounded.CheckCircle,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    ClayStatusBadge(
                        label = "${if (isFa) "حضور امروز: " else "Today: "}${Formatters.formatMinutesAsHm(todayNetMin, p)}",
                        color = clay.cyan
                    )
                }
            }
        }

        // Today's Timeline Session Cards
        if (todayActiveSessions.isNotEmpty()) {
            item {
                Text(
                    if (isFa) "تایم‌لاین امروز" else "Today's Timeline",
                    style = MaterialTheme.typography.titleMedium,
                    color = clay.textPrimary
                )
            }
            items(todayActiveSessions, key = { "today_${it.id}" }) { s ->
                SessionTimelineCard(
                    session = s,
                    breaks = todayDay?.breaks.orEmpty().filter { !it.isArchived && it.workSessionId == s.id },
                    isFa = isFa,
                    p = p,
                    use24Hour = state.settings.use24HourTime,
                    onEdit = { loadSessionIntoForm(s, false) },
                    onCopy = { loadSessionIntoForm(s, true) },
                    onDelete = { pendingDelete = s }
                )
            }
        }

        // Manual Multi-Session Entry / Edit Form
        item {
            ClayCard(
                cornerRadius = 24.dp,
                borderColor = if (editingSessionId != null) clay.orange.copy(alpha = 0.55f) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (editingSessionId != null) {
                            if (isFa) "ویرایش شیفت کاری" else "Edit Work Session"
                        } else {
                            if (isFa) "ثبت دستی شیفت (چندشیفته و شب‌کاری)" else "Manual Session Entry"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = clay.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (editingSessionId != null) {
                        ClayStatusBadge(
                            label = if (isFa) "حالت ویرایش" else "Editing",
                            color = clay.orange
                        )
                    }
                }
                Text(
                    text = if (isFa) {
                        "برای شیفت شب (مثال 20:00 تا 05:30) عبور از نیمه‌شب خودکار تشخیص داده می‌شود."
                    } else {
                        "Overnight shifts (e.g. 20:00 to 05:30) auto-detect next day."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = clay.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                ClayInput(
                    value = dateText,
                    onValueChange = { dateText = it; formError = null },
                    label = if (isFa) "تاریخ شمسی (YYYY/MM/DD)" else "Jalali Date (YYYY/MM/DD)",
                    placeholder = "1405/01/01"
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayInput(
                        value = entryText,
                        onValueChange = { entryText = it; formError = null },
                        label = if (isFa) "ساعت ورود" else "Entry Time",
                        placeholder = "07:30",
                        modifier = Modifier.weight(1f)
                    )
                    ClayInput(
                        value = exitText,
                        onValueChange = { exitText = it; formError = null },
                        label = if (isFa) "ساعت خروج" else "Exit Time",
                        placeholder = "16:00",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayInput(
                        value = breakStartText,
                        onValueChange = { breakStartText = it; formError = null },
                        label = if (isFa) "شروع استراحت (اختیاری)" else "Break Start (optional)",
                        placeholder = "12:00",
                        modifier = Modifier.weight(1f)
                    )
                    ClayInput(
                        value = breakEndText,
                        onValueChange = { breakEndText = it; formError = null },
                        label = if (isFa) "پایان استراحت (اختیاری)" else "Break End (optional)",
                        placeholder = "12:30",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isFa) {
                        "اگر ساعت شروع و پایان استراحت را وارد کنید، همان بازه واقعی ثبت و کسر می‌شود. در غیر این صورت «مدت استراحت» در وسط شیفت قرار می‌گیرد."
                    } else {
                        "If break start/end are entered, that exact window is stored and deducted. Otherwise break minutes are placed around the shift midpoint."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = clay.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayInput(
                        value = breakMinText,
                        onValueChange = { breakMinText = it; formError = null },
                        label = if (isFa) "یا مدت استراحت (دقیقه)" else "Or Break (min)",
                        placeholder = "0",
                        modifier = Modifier.weight(1f)
                    )
                    ClayInput(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = if (isFa) "یادداشت" else "Notes",
                        modifier = Modifier.weight(1.4f)
                    )
                }
                if (formError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(formError!!, color = clay.red, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClayButton(
                        text = if (editingSessionId != null) {
                            if (isFa) "ذخیره تغییرات" else "Save Changes"
                        } else {
                            if (isFa) "ذخیره شیفت کاری" else "Save Work Session"
                        },
                        icon = if (editingSessionId != null) Icons.Rounded.Check else Icons.Rounded.Add,
                        containerColor = if (editingSessionId != null) clay.orange else clay.primary,
                        onClick = {
                            val jDate = JalaliDate.parseSlash(dateText)
                            formError = when {
                                jDate == null -> if (isFa) "تاریخ شمسی نامعتبر است." else "Invalid Jalali date."
                                entryText.isBlank() || exitText.isBlank() ->
                                    if (isFa) "ورود و خروج باید تکمیل شوند." else "Entry and exit are required."
                                (breakStartText.isBlank()) != (breakEndText.isBlank()) ->
                                    if (isFa) "زمان شروع و پایان استراحت را هر دو وارد کنید." else "Enter both break start and end times."
                                else -> null
                            }
                            if (formError == null && jDate != null) {
                                val date = JalaliCalendarEngine.toGregorian(jDate)
                                val editingId = editingSessionId
                                if (editingId == null) {
                                    onAddManualSession(
                                        date,
                                        entryText.trim(),
                                        exitText.trim(),
                                        breakMinText.trim(),
                                        notesText.trim(),
                                        breakStartText.trim(),
                                        breakEndText.trim()
                                    )
                                } else {
                                    onUpdateManualSession(
                                        editingId,
                                        date,
                                        entryText.trim(),
                                        exitText.trim(),
                                        breakMinText.trim(),
                                        notesText.trim(),
                                        breakStartText.trim(),
                                        breakEndText.trim()
                                    )
                                }
                            }
                        },
                        modifier = if (editingSessionId != null) Modifier.weight(1.7f) else Modifier.fillMaxWidth(),
                        testTag = "btn_save_manual_session"
                    )
                    if (editingSessionId != null) {
                        ClayButton(
                            text = if (isFa) "انصراف" else "Cancel",
                            icon = Icons.Rounded.Close,
                            containerColor = clay.red,
                            outlined = true,
                            onClick = resetForm,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Recorded Monthly History
        item {
            Text(
                text = if (isFa) "سوابق حضور این ماه" else "Monthly Attendance Records",
                style = MaterialTheme.typography.titleMedium,
                color = clay.textPrimary
            )
        }

        if (state.monthDays.isEmpty()) {
            item {
                ClayEmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = if (isFa) "رکوردی ثبت نشده است" else "No sessions yet",
                    message = if (isFa) "می‌توانید از دکمه اثر انگشت یا فرم ثبت دستی بالا استفاده کنید." else "Use the fingerprint ring or manual form above."
                )
            }
        } else {
            items(state.monthDays.sortedByDescending { it.day.dateIso }, key = { it.day.id }) { dayWith ->
                val bd = AttendanceCalculator.calculateDay(dayWith.sessions, dayWith.breaks, schedule, nowEpochMillis = state.nowEpochMillis)
                ClayCard(cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Formatters.formatDigits(dayWith.day.jalaliDateText, p),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = clay.textPrimary
                        )
                        ClayStatusBadge(
                            label = (if (isFa) "خالص: " else "Net: ") + Formatters.formatMinutesAsHm(bd.netWorkMinutes, p),
                            color = clay.cyan
                        )
                    }
                    if (bd.issues.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        bd.issues.forEach { issue ->
                            Text(
                                text = "• ${if (isFa) issue.messageFa else issue.messageEn}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (issue.severity == AttendanceIssueSeverity.ERROR) clay.red else clay.orange
                            )
                        }
                    }
                    val activeSessions = dayWith.sessions.filter { !it.isArchived }.sortedBy { it.startEpochMillis }
                    if (activeSessions.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                    }
                    activeSessions.forEach { s ->
                        val startStr = Formatters.formatMinuteOfDay(
                            SimpleDate.minuteOfDayFromEpoch(s.startEpochMillis), state.settings.use24HourTime, p
                        )
                        val endStr = s.endEpochMillis?.let {
                            Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it), state.settings.use24HourTime, p)
                        } ?: if (isFa) "باز" else "Open"
                        val sessionBreaks = dayWith.breaks.filter { !it.isArchived && it.workSessionId == s.id }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (s.crossesMidnight) Icons.Rounded.NightsStay else Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        tint = if (s.crossesMidnight) clay.purple else clay.cyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "$startStr – $endStr" + (if (s.crossesMidnight) if (isFa) " (+۱ روز)" else " (+1d)" else ""),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = clay.textPrimary
                                    )
                                    if (s.source == SessionSource.EXCEL_IMPORT) {
                                        Spacer(Modifier.width(6.dp))
                                        ClayStatusBadge(
                                            label = if (isFa) "اکسل" else "Excel",
                                            color = clay.orange
                                        )
                                    }
                                }
                                if (sessionBreaks.isNotEmpty()) {
                                    val totalBreak = sessionBreaks.sumOf { b ->
                                        val bEnd = b.endEpochMillis ?: state.nowEpochMillis.coerceAtLeast(b.startEpochMillis)
                                        ((bEnd - b.startEpochMillis) / 60_000L).toInt().coerceAtLeast(0)
                                    }
                                    val firstBreak = sessionBreaks.minByOrNull { it.startEpochMillis }
                                    val firstBreakEnd = firstBreak?.endEpochMillis
                                    val breakText = if (firstBreak != null && firstBreakEnd != null && sessionBreaks.size == 1) {
                                        val bs = Formatters.formatMinuteOfDay(
                                            SimpleDate.minuteOfDayFromEpoch(firstBreak.startEpochMillis), state.settings.use24HourTime, p
                                        )
                                        val be = Formatters.formatMinuteOfDay(
                                            SimpleDate.minuteOfDayFromEpoch(firstBreakEnd), state.settings.use24HourTime, p
                                        )
                                        "$bs–$be"
                                    } else {
                                        Formatters.formatMinutesAsHm(totalBreak, p)
                                    }
                                    Text(
                                        text = (if (isFa) "استراحت: " else "Break: ") + breakText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = clay.textSecondary
                                    )
                                }
                                if (s.notes.isNotBlank()) {
                                    Text(
                                        text = s.notes,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = clay.textSecondary
                                    )
                                }
                            }
                            if (!s.isOpen && s.endEpochMillis != null) {
                                ClayIconButton(
                                    icon = Icons.Rounded.Edit,
                                    contentDescription = if (isFa) "ویرایش" else "Edit",
                                    onClick = { loadSessionIntoForm(s, false) },
                                    tint = clay.cyan,
                                    containerColor = clay.cyan.copy(alpha = 0.12f)
                                )
                                ClayIconButton(
                                    icon = Icons.Rounded.ContentCopy,
                                    contentDescription = if (isFa) "کپی شیفت" else "Copy session",
                                    onClick = { loadSessionIntoForm(s, true) },
                                    tint = clay.teal,
                                    containerColor = clay.teal.copy(alpha = 0.12f)
                                )
                            }
                            ClayIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = if (isFa) "حذف" else "Delete",
                                onClick = { pendingDelete = s },
                                tint = clay.red,
                                containerColor = clay.red.copy(alpha = 0.10f)
                            )
                        }
                        if (s.id != activeSessions.last().id) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = clay.glassBorder.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation dialog before archiving/deleting a session
    pendingDelete?.let { target ->
        val targetDate = SimpleDate.fromEpochMillis(target.startEpochMillis)
        val targetDateText = JalaliCalendarEngine.fromGregorian(targetDate).formatSlash(false)
        val startStr = minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(target.startEpochMillis))
        val endStr = target.endEpochMillis?.let { minuteToHhmm(SimpleDate.minuteOfDayFromEpoch(it)) } ?: "--:--"
        ClayDialog(
            title = if (isFa) "حذف شیفت کاری؟" else "Delete work session?",
            onDismiss = { pendingDelete = null },
            confirmText = if (isFa) "بله، حذف شود" else "Yes, delete",
            onConfirm = {
                pendingDelete = null
                if (editingSessionId == target.id) resetForm()
                onArchiveSession(target)
            },
            dismissText = if (isFa) "انصراف" else "Cancel"
        ) {
            Text(
                text = if (isFa) {
                    "شیفت $targetDateText ($startStr تا $endStr) حذف و از محاسبات حقوق کنار گذاشته می‌شود. این عملیات در تاریخچه ثبت می‌شود."
                } else {
                    "Session $targetDateText ($startStr to $endStr) will be deleted and excluded from payroll calculations. This action is recorded in the audit log."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = clay.textSecondary
            )
        }
    }
}

@Composable
private fun SessionTimelineCard(
    session: WorkSessionEntity,
    breaks: List<BreakEntity>,
    isFa: Boolean,
    p: Boolean,
    use24Hour: Boolean,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val clay = LocalClayColors.current
    val startStr = Formatters.formatMinuteOfDay(
        SimpleDate.minuteOfDayFromEpoch(session.startEpochMillis), use24Hour, p
    )
    val endStr = session.endEpochMillis?.let {
        Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it), use24Hour, p)
    } ?: if (isFa) "باز" else "Open"
    val accent = if (session.crossesMidnight) clay.purple else if (session.isOpen) clay.orange else clay.cyan
    ClayCard(cornerRadius = 18.dp, borderColor = accent.copy(alpha = 0.4f), contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (session.crossesMidnight) Icons.Rounded.NightsStay else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "$startStr – $endStr",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = clay.textPrimary
                    )
                    if (breaks.isNotEmpty()) {
                        val first = breaks.minByOrNull { it.startEpochMillis }
                        val bStart = first?.let { Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it.startEpochMillis), use24Hour, p) } ?: ""
                        val bEnd = first?.endEpochMillis?.let { Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it), use24Hour, p) } ?: ""
                        Text(
                            text = (if (isFa) "استراحت: " else "Break: ") + "$bStart–$bEnd",
                            style = MaterialTheme.typography.labelSmall,
                            color = clay.textSecondary
                        )
                    }
                    if (session.notes.isNotBlank()) {
                        Text(session.notes, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                    }
                }
            }
            if (!session.isOpen && session.endEpochMillis != null) {
                ClayIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = if (isFa) "ویرایش" else "Edit",
                    onClick = onEdit,
                    tint = clay.cyan,
                    containerColor = clay.cyan.copy(alpha = 0.12f)
                )
                ClayIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = if (isFa) "کپی شیفت" else "Copy session",
                    onClick = onCopy,
                    tint = clay.teal,
                    containerColor = clay.teal.copy(alpha = 0.12f)
                )
            }
            ClayIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = if (isFa) "حذف" else "Delete",
                onClick = onDelete,
                tint = clay.red,
                containerColor = clay.red.copy(alpha = 0.10f)
            )
        }
    }
}

private fun minuteToHhmm(minuteOfDay: Int): String {
    val norm = ((minuteOfDay % 1440) + 1440) % 1440
    return "%02d:%02d".format(norm / 60, norm % 60)
}

private fun findSessionBreaks(state: MainUiState, session: WorkSessionEntity): List<BreakEntity> {
    val days = (state.monthDays + state.recentDays).distinctBy { it.day.id }
    val matchingDay = days.firstOrNull { dayWith -> dayWith.sessions.any { it.id == session.id } }
    return matchingDay?.breaks
        ?.filter { !it.isArchived && it.workSessionId == session.id }
        .orEmpty()
}
