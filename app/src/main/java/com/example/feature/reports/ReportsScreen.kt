package com.example.feature.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.common.Formatters
import com.example.core.design.*
import com.example.core.export.PdfPageFormat
import com.example.core.export.PdfReportEngine
import com.example.domain.engine.AttendanceCalculator
import com.example.ui.MainUiState

@Composable
fun ReportsScreen(
    state: MainUiState,
    onBuildExcelBytes: () -> ByteArray,
    onBuildTimesheetPdf: (PdfPageFormat) -> ByteArray,
    onBuildSalaryPdf: (PdfPageFormat) -> ByteArray,
    onNavigateToRoute: (String) -> Unit,
    onNotify: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val cur = state.settings.currencyCode

    var pdfFormat by remember { mutableStateOf(PdfPageFormat.A4_PORTRAIT) }
    var pendingPdfType by remember { mutableStateOf("TIMESHEET") }

    val xlsxSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(onBuildExcelBytes()) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل اکسل ذخیره شد." else "Excel exported successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در خروجی اکسل" else "Excel export failed", true)
            }
        }
    }

    val pdfSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = if (pendingPdfType == "SALARY") onBuildSalaryPdf(pdfFormat) else onBuildTimesheetPdf(pdfFormat)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل PDF ذخیره شد." else "PDF saved successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره PDF" else "PDF save failed", true)
            }
        }
    }

    val schedule = state.schedules.firstOrNull()
    val totalRecordedMinutes = state.latestPayrollResult?.entity?.actualWorkMinutes ?: 0
    val totalOvertimeMinutes = state.latestPayrollResult?.entity?.overtimeMinutes ?: 0
    val netSalary = state.latestPayrollResult?.entity?.netSalaryMinorUnits ?: 0L

    val dailyHoursSeries = remember(state.monthDays, schedule) {
        if (state.monthDays.isEmpty()) emptyList()
        else state.monthDays.sortedBy { it.day.dateIso }.map { d ->
            AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule).netWorkMinutes / 60f
        }
    }
    val overtimeSeries = remember(state.monthDays, schedule) {
        if (state.monthDays.isEmpty()) emptyList()
        else state.monthDays.sortedBy { it.day.dateIso }.map { d ->
            val mins = AttendanceCalculator.calculateDay(d.sessions, d.breaks, schedule).netWorkMinutes
            ((mins - (schedule?.defaultRequiredDailyMinutes ?: 440)).coerceAtLeast(0)) / 60f
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "گزارش‌ها و نمودارها" else "Reports & Charts",
                subtitle = "${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}"
            )
        }

        // Glowing Vertical Bar Chart Card (Screen 5 top)
        item {
            ClayChartCard(
                title = if (isFa) "ساعات کاری ماهانه" else "Monthly Work Hours",
                subtitle = if (isFa) "نمودار ستونی کارکرد روزانه (ساعت)" else "Daily work hours bar chart"
            ) {
                if (dailyHoursSeries.isEmpty()) {
                    Text(
                        if (isFa) "هنوز کارکردی در این ماه ثبت نشده است." else "No attendance data yet for this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = clay.textSecondary
                    )
                } else {
                    SpatialMiniBar(
                        values = dailyHoursSeries.takeLast(14),
                        activeColor = clay.cyan,
                        secondaryColor = clay.primary,
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    )
                }
            }
        }

        // Smooth Glowing Cyan Line/Area Chart (Screen 5 middle)
        item {
            ClayChartCard(
                title = if (isFa) "روند اضافه‌کاری" else "Overtime Trend",
                subtitle = if (isFa) "تغییرات اضافه‌کاری روزانه (ساعت)" else "Daily overtime trend"
            ) {
                if (overtimeSeries.isEmpty()) {
                    Text(
                        if (isFa) "داده‌ای برای نمایش روند وجود ندارد." else "No trend data yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = clay.textSecondary
                    )
                } else {
                    val pts = overtimeSeries.takeLast(14)
                    val maxY = (pts.maxOrNull() ?: 1f).coerceAtLeast(1f)
                    Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        val stepX = if (pts.size > 1) size.width / (pts.size - 1) else size.width
                        val linePath = Path()
                        val fillPath = Path()
                        pts.forEachIndexed { idx, v ->
                            val x = idx * stepX
                            val y = size.height - ((v / maxY).coerceIn(0f, 1f) * (size.height - 16.dp.toPx())) - 8.dp.toPx()
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, size.height)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(size.width, size.height)
                        fillPath.close()
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(listOf(clay.cyan.copy(alpha = 0.35f), Color.Transparent))
                        )
                        drawPath(
                            path = linePath,
                            color = clay.cyan,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        pts.forEachIndexed { idx, v ->
                            val x = idx * stepX
                            val y = size.height - ((v / maxY).coerceIn(0f, 1f) * (size.height - 16.dp.toPx())) - 8.dp.toPx()
                            drawCircle(color = clay.cyan, radius = 3.5.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
            }
        }

        // KPI Pair (Screen 5 bottom cards)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ClayStatCard(
                    title = if (isFa) "حقوق تخمینی" else "Estimated Net",
                    value = Formatters.formatMoney(netSalary, cur, isFa, p),
                    accentColor = clay.green,
                    icon = Icons.Rounded.AccountBalanceWallet,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateToRoute("payroll") }
                )
                ClayStatCard(
                    title = if (isFa) "کارکرد ماه" else "Month Work",
                    value = Formatters.formatMinutesAsHm(totalRecordedMinutes, p),
                    subtitle = "${if (isFa) "اضافه‌کاری: " else "OT: "}${Formatters.formatMinutesAsHm(totalOvertimeMinutes, p)}",
                    accentColor = clay.cyan,
                    icon = Icons.Rounded.Schedule,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dual Action Buttons: Excel & PDF Preview
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ClayButton(
                    text = if (isFa) "خروجی اکسل" else "Export Excel",
                    icon = Icons.Rounded.TableChart,
                    containerColor = clay.teal,
                    onClick = { xlsxSaver.launch("time_salary_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.xlsx") },
                    modifier = Modifier.weight(1f)
                )
                ClayButton(
                    text = if (isFa) "پیش‌نمایش PDF" else "PDF Preview",
                    icon = Icons.Rounded.PictureAsPdf,
                    containerColor = clay.primary,
                    onClick = { onNavigateToRoute("pdf_preview/SALARY") },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            ClayCard(cornerRadius = 22.dp) {
                ClayDropdown(
                    label = if (isFa) "اندازه صفحه PDF" else "PDF Page Size",
                    options = PdfPageFormat.entries,
                    selected = pdfFormat,
                    optionLabel = { if (isFa) it.labelFa else it.labelEn },
                    onSelected = { pdfFormat = it }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(
                        text = if (isFa) "PDF تایم‌شیت" else "Timesheet PDF",
                        icon = Icons.Rounded.Description,
                        outlined = true,
                        containerColor = clay.cyan,
                        onClick = {
                            pendingPdfType = "TIMESHEET"
                            pdfSaver.launch("timesheet_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.pdf")
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ClayButton(
                        text = if (isFa) "چاپ تایم‌شیت" else "Print Sheet",
                        icon = Icons.Rounded.Print,
                        outlined = true,
                        containerColor = clay.purple,
                        onClick = {
                            val bytes = onBuildTimesheetPdf(pdfFormat)
                            PdfReportEngine.printPdfBytes(context, "Timesheet_${state.selectedJalaliYear}_${state.selectedJalaliMonth}", bytes)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Module Links
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(if (isFa) "ماژول‌های تفصیلی" else "Detailed Modules", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(if (isFa) "تایم‌شیت" else "Timesheet", { onNavigateToRoute("timesheet") }, containerColor = clay.primary, outlined = true, modifier = Modifier.weight(1f))
                    ClayButton(if (isFa) "مرخصی و غیبت" else "Leave", { onNavigateToRoute("leave") }, containerColor = clay.cyan, outlined = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(if (isFa) "مأموریت‌ها" else "Missions", { onNavigateToRoute("mission") }, containerColor = clay.purple, outlined = true, modifier = Modifier.weight(1f))
                    ClayButton(if (isFa) "وام و مساعده" else "Loans", { onNavigateToRoute("loans") }, containerColor = clay.orange, outlined = true, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
