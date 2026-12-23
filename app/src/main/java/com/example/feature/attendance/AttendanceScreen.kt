package com.example.feature.attendance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.WorkSessionEntity
import com.example.core.design.*
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.AttendanceIssueSeverity
import com.example.ui.MainUiState

@Composable
fun AttendanceScreen(
    state: MainUiState,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onStartBreak: () -> Unit,
    onEndBreak: () -> Unit,
    onAddManualSession: (SimpleDate, String, String, String, String) -> Unit,
    onArchiveSession: (WorkSessionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val schedule = state.schedules.firstOrNull()

    // Empty initial form fields per spec
    var dateText by remember { mutableStateOf(JalaliCalendarEngine.todayJalali().formatSlash(false)) }
    var entryText by remember { mutableStateOf("") }
    var exitText by remember { mutableStateOf("") }
    var breakMinText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    val activeSession = state.openSession
    val activeBreak = state.openBreak
    val todayIso = SimpleDate.fromEpochMillis(state.nowEpochMillis).toIsoString()
    val todayDay = state.recentDays.firstOrNull { it.day.dateIso == todayIso }
        ?: state.monthDays.firstOrNull { it.day.dateIso == todayIso }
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "ثبت حضور و غیاب" else "Attendance",
                subtitle = if (isFa) "ثبت خودکار، چندشیفته و شب‌کاری" else "Auto punch, multi-session & overnight"
            )
        }

        // Spatial Biometric Fingerprint Ring Hero (Screen 3)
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
        if (todayDay != null && todayDay.sessions.any { !it.isArchived }) {
            item {
                Text(
                    if (isFa) "تایم‌لاین امروز" else "Today's Timeline",
                    style = MaterialTheme.typography.titleMedium,
                    color = clay.textPrimary
                )
            }
            items(todayDay.sessions.filter { !it.isArchived }, key = { "today_${it.id}" }) { s ->
                val startStr = Formatters.formatMinuteOfDay(
                    SimpleDate.minuteOfDayFromEpoch(s.startEpochMillis), state.settings.use24HourTime, p
                )
                val endStr = s.endEpochMillis?.let {
                    Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it), state.settings.use24HourTime, p)
                } ?: if (isFa) "باز" else "Open"
                val accent = if (s.crossesMidnight) clay.purple else if (s.isOpen) clay.orange else clay.cyan
                ClayCard(cornerRadius = 18.dp, borderColor = accent.copy(alpha = 0.4f), contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (s.crossesMidnight) Icons.Rounded.NightsStay else Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("$startStr – $endStr", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary)
                                if (s.notes.isNotBlank()) {
                                    Text(s.notes, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                                }
                            }
                        }
                        ClayIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = if (isFa) "بایگانی" else "Archive",
                            onClick = { onArchiveSession(s) },
                            tint = clay.red
                        )
                    }
                }
            }
        }

        // Manual Multi-Session Entry (always empty by default)
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(
                    text = if (isFa) "ثبت دستی شیفت (چندشیفته و شب‌کاری)" else "Manual Session Entry",
                    style = MaterialTheme.typography.titleMedium,
                    color = clay.textPrimary
                )
                Text(
                    text = if (isFa) "برای شیفت شب (مثال 20:00 تا 05:30) عبور از نیمه‌شب خودکار تشخیص داده می‌شود."
                    else "Overnight shifts (e.g. 20:00 to 05:30) auto-detect next day.",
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
                        value = breakMinText,
                        onValueChange = { breakMinText = it },
                        label = if (isFa) "استراحت (دقیقه)" else "Break (min)",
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
                ClayButton(
                    text = if (isFa) "ذخیره شیفت کاری" else "Save Work Session",
                    icon = Icons.Rounded.Add,
                    containerColor = clay.primary,
                    onClick = {
                        val jDate = JalaliDate.parseSlash(dateText)
                        if (jDate == null) {
                            formError = if (isFa) "تاریخ شمسی نامعتبر است." else "Invalid Jalali date."
                        } else if (entryText.isBlank() || exitText.isBlank()) {
                            formError = if (isFa) "ورود و خروج باید تکمیل شوند." else "Entry and exit are required."
                        } else {
                            onAddManualSession(JalaliCalendarEngine.toGregorian(jDate), entryText, exitText, breakMinText, notesText)
                            entryText = ""
                            exitText = ""
                            breakMinText = ""
                            notesText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "btn_save_manual_session"
                )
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
                    Spacer(Modifier.height(6.dp))
                    dayWith.sessions.filter { !it.isArchived }.forEach { s ->
                        val startStr = Formatters.formatMinuteOfDay(
                            SimpleDate.minuteOfDayFromEpoch(s.startEpochMillis), state.settings.use24HourTime, p
                        )
                        val endStr = s.endEpochMillis?.let {
                            Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(it), state.settings.use24HourTime, p)
                        } ?: if (isFa) "باز" else "Open"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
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
                            }
                            ClayIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = if (isFa) "بایگانی" else "Archive",
                                onClick = { onArchiveSession(s) },
                                tint = clay.red
                            )
                        }
                    }
                }
            }
        }
    }
}
