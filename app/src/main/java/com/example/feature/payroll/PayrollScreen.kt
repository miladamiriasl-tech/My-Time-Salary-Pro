package com.example.feature.payroll

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.common.Formatters
import com.example.core.common.NumberToPersianWords
import com.example.core.database.entity.PayrollStatus
import com.example.core.design.*
import com.example.core.export.PdfPageFormat
import com.example.core.export.PdfReportEngine
import com.example.domain.engine.PayrollEngine
import com.example.domain.engine.TaxBracket
import com.example.ui.MainUiState

@Composable
fun PayrollScreen(
    state: MainUiState,
    onRecalculate: (Boolean, String?) -> Unit,
    onUpdateTaxTable: (List<TaxBracket>, Int, Int) -> Unit,
    onBuildSalaryPdf: (PdfPageFormat) -> ByteArray,
    onOpenSettings: () -> Unit,
    onOpenPdfPreview: () -> Unit = {},
    onNotify: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val cur = state.settings.currencyCode

    var selectedTab by remember { mutableIntStateOf(0) }
    var showFinalizeDialog by remember { mutableStateOf(false) }
    var showEditTaxDialog by remember { mutableStateOf(false) }
    var overrideReason by remember { mutableStateOf("") }
    val selectedPdfFormat = PdfPageFormat.A4_PORTRAIT

    val pdfSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = onBuildSalaryPdf(selectedPdfFormat)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل PDF با موفقیت ذخیره شد." else "PDF saved successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره PDF" else "Failed to save PDF", true)
            }
        }
    }

    val result = state.latestPayrollResult
    val calc = result?.entity
    val decree = result?.decree
    val taxTable = result?.taxTable
    val emp = state.employee
    val money: (Long) -> String = { Formatters.formatMoney(it, cur, isFa, p) }
    val moneyPlain: (Long) -> String = { amt ->
        if (amt == 0L) "-" else Formatters.formatNumber(if (cur == "IRT") amt / 10L else amt, p)
    }
    val hrs: (Int) -> String = { Formatters.formatSecondsAsHms(it * 60L, p) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (isFa) "فیش حقوقی" else "Payroll"} — ${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = clay.textPrimary
                )
                ClayStatusBadge(
                    label = if (calc?.status == PayrollStatus.FINALIZED) {
                        if (isFa) "قطعی" else "FINALIZED"
                    } else {
                        if (isFa) "موقت" else "PROVISIONAL"
                    },
                    color = if (calc?.status == PayrollStatus.FINALIZED) clay.green else clay.orange
                )
            }
            Spacer(Modifier.height(10.dp))
            ClayTabBar(
                tabs = listOf(
                    if (isFa) "فیش حقوقی" else "Salary Slip",
                    if (isFa) "جدول مالیاتی" else "Tax Table",
                    if (isFa) "ریز محاسبات" else "Trace"
                ),
                selectedIndex = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }

        // Action Bar
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ClayButton(
                    text = if (isFa) "بازمحاسبه" else "Recalc",
                    icon = Icons.Rounded.Refresh,
                    onClick = { onRecalculate(false, null) },
                    containerColor = clay.teal,
                    outlined = true,
                    modifier = Modifier.weight(1f)
                )
                ClayButton(
                    text = if (isFa) "نهایی‌سازی" else "Finalize",
                    icon = Icons.Rounded.Verified,
                    onClick = { showFinalizeDialog = true },
                    containerColor = clay.green,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (selectedTab) {
            // ======================== TAB 0: SPATIAL SALARY SLIP ========================
            0 -> {
                // Luminous Teal-Blue Net Payable Hero Card (Screen 4 centerpiece)
                if (calc != null) {
                    item {
                        val displayAmount = if (cur == "IRT") calc.netSalaryMinorUnits / 10L else calc.netSalaryMinorUnits
                        val unitLabel = if (cur == "IRT") "تومان" else "ریال"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        if (clay.isDark) {
                                            listOf(Color(0xFF0E445A), Color(0xFF103457), Color(0xFF0E2A47))
                                        } else {
                                            listOf(Color(0xFFE0F7FA), Color(0xFFDCEBFF), Color(0xFFD1FAE5))
                                        }
                                    )
                                )
                                .border(
                                    1.2.dp,
                                    Brush.linearGradient(listOf(clay.cyan.copy(alpha = 0.8f), clay.green.copy(alpha = 0.5f))),
                                    RoundedCornerShape(24.dp)
                                )
                                .padding(18.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isFa) "خالص پرداختی" else "Net Payable",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = clay.cyan
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = money(calc.netSalaryMinorUnits),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (clay.isDark) Color.White else clay.textPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                ClayStatusBadge(
                                    label = NumberToPersianWords.convert(displayAmount, unitLabel),
                                    color = clay.green
                                )
                            }
                        }
                    }
                }

                // Header Info Card (2 rows like user Excel)
                item {
                    ClayCard(cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
                        Text(
                            text = if (isFa) "مشخصات پرسنلی فیش حقوقی" else "Employee Slip Header",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = clay.cyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = clay.glassBorder)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoCell(if (isFa) "نام و نام خانوادگی" else "Full Name", emp?.fullName.orEmpty(), Modifier.weight(1.2f))
                            InfoCell(if (isFa) "سمت کارمند" else "Position", emp?.position.orEmpty(), Modifier.weight(1f))
                            InfoCell(
                                if (isFa) "مربوط به ماه" else "Period",
                                "${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} / ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}",
                                Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoCell(if (isFa) "کدملی" else "National ID", emp?.nationalId.orEmpty().ifBlank { "-" }, Modifier.weight(1f))
                            InfoCell(if (isFa) "شماره بیمه" else "Insurance No.", emp?.insuranceNumber.orEmpty().ifBlank { "-" }, Modifier.weight(1f))
                            InfoCell(if (isFa) "تاریخ تولد" else "Birth Date", emp?.birthDateJalali.orEmpty().ifBlank { "-" }, Modifier.weight(1f))
                            InfoCell(if (isFa) "شماره حساب" else "Account No.", emp?.bankAccountNumber.orEmpty().ifBlank { "-" }, Modifier.weight(1.1f))
                        }
                    }
                }

                // 4 Main Sections matching user Excel
                if (decree != null && calc != null) {
                    item {
                        SlipSectionCard(
                            title = if (isFa) "حکم (احکام حقوقی و نرخ‌ها)" else "Contract Decree & Rates",
                            accentColor = clay.primary,
                            rows = listOf(
                                (if (isFa) "پایه حقوق روزانه" else "Daily Base Salary") to moneyPlain(decree.dailyBaseSalaryMinorUnits),
                                (if (isFa) "پایه حقوق ماهانه" else "Monthly Base Salary") to moneyPlain(decree.monthlyBaseSalaryMinorUnits),
                                (if (isFa) "حق بن و مسکن" else "Food & Housing") to moneyPlain(decree.foodAndHousingMinorUnits),
                                (if (isFa) "حق تاهل" else "Marriage Allowance") to moneyPlain(decree.marriageAllowanceMinorUnits),
                                (if (isFa) "حق فرزند" else "Child Allowance") to moneyPlain(decree.childAllowanceMinorUnits),
                                (if (isFa) "پایه سنوات ماهانه" else "Monthly Seniority") to moneyPlain(decree.seniorityMonthlyMinorUnits),
                                (if (isFa) "فوق‌العاده مسئولیت" else "Responsibility") to moneyPlain(decree.responsibilityAllowanceMinorUnits),
                                (if (isFa) "مبلغ اضافه کار (ساعتی)" else "Overtime Rate/hr") to moneyPlain(decree.hourlyOvertimeRateMinorUnits),
                                (if (isFa) "مبلغ تعطیل کاری (ساعتی)" else "Holiday Rate/hr") to moneyPlain(decree.hourlyHolidayRateMinorUnits),
                                (if (isFa) "مبلغ حق ماموریت (ساعتی)" else "Mission Rate/hr") to moneyPlain(decree.hourlyMissionRateMinorUnits)
                            ),
                            footerLabel = if (isFa) "جمع دریافتی حکم" else "Total Decree",
                            footerValue = money(decree.totalDecreeMonthlyMinorUnits)
                        )
                    }

                    item {
                        SlipSectionCard(
                            title = if (isFa) "ساعات کارکرد" else "Working Hours",
                            accentColor = clay.cyan,
                            rows = listOf(
                                (if (isFa) "کار کرد موثر" else "Effective Days") to Formatters.formatNumber(decree.effectiveWorkedDays.toLong(), p),
                                (if (isFa) "ساعت کارکرد" else "Work Hours") to hrs(calc.actualWorkMinutes),
                                (if (isFa) "اضافه کار" else "Overtime") to hrs(calc.overtimeMinutes),
                                (if (isFa) "تعطیل کاری" else "Holiday Work") to hrs(calc.officialHolidayWorkMinutes + calc.companyHolidayWorkMinutes),
                                (if (isFa) "ماموریت" else "Mission") to hrs(calc.missionMinutes),
                                (if (isFa) "کسر کار" else "Undertime") to hrs(calc.undertimeMinutes),
                                (if (isFa) "ساعت مرخصی" else "Leave Hours") to hrs(calc.paidLeaveMinutes + calc.unpaidLeaveMinutes)
                            ),
                            footerLabel = if (isFa) "جمع ساعات کارکرد" else "Total Worked",
                            footerValue = hrs(calc.actualWorkMinutes)
                        )
                    }

                    item {
                        SlipSectionCard(
                            title = if (isFa) "حقوق و مزایا" else "Earnings & Benefits",
                            accentColor = clay.green,
                            rows = listOf(
                                (if (isFa) "حقوق روزانه" else "Daily Pay") to moneyPlain(decree.dailyEffectivePayMinorUnits),
                                (if (isFa) "حقوق ماه" else "Monthly Pay") to moneyPlain(decree.totalDecreeMonthlyMinorUnits),
                                (if (isFa) "اضافه کار" else "Overtime Pay") to moneyPlain(calc.overtimePayMinorUnits),
                                (if (isFa) "شب کاری" else "Night Premium") to moneyPlain(calc.nightPremiumMinorUnits),
                                (if (isFa) "جمعه کاری" else "Friday Premium") to moneyPlain(calc.fridayPremiumMinorUnits),
                                (if (isFa) "تعطیل کاری" else "Holiday Work Pay") to moneyPlain(calc.holidayPremiumMinorUnits),
                                (if (isFa) "ماموریت" else "Mission Allowance") to moneyPlain(calc.missionAllowanceMinorUnits),
                                (if (isFa) "کسر کار / غیبت" else "Undertime / Absence") to
                                    if (calc.absenceUndertimeDeductionMinorUnits == 0L) "-" else "-${moneyPlain(calc.absenceUndertimeDeductionMinorUnits)}"
                            ),
                            footerLabel = if (isFa) "جمع درآمد (ناخالص)" else "Gross Earnings",
                            footerValue = money(calc.grossSalaryMinorUnits)
                        )
                    }

                    item {
                        SlipSectionCard(
                            title = if (isFa) "کسورات" else "Deductions",
                            accentColor = clay.red,
                            rows = listOf(
                                (if (isFa) "بیمه تامین اجتماعی" else "Social Security Ins.") to moneyPlain(calc.employeeInsuranceMinorUnits),
                                (if (isFa) "مالیات" else "Income Tax") to moneyPlain(calc.incomeTaxMinorUnits),
                                (if (isFa) "قسط وام" else "Loan Installment") to moneyPlain(calc.loanDeductionMinorUnits),
                                (if (isFa) "سایر کسورات" else "Other Deductions") to moneyPlain(calc.customDeductionsMinorUnits),
                                (if (isFa) "مساعده" else "Advance") to moneyPlain(calc.advanceDeductionMinorUnits)
                            ),
                            footerLabel = if (isFa) "جمع کسورات" else "Total Deductions",
                            footerValue = money(calc.totalDeductionsMinorUnits)
                        )
                    }

                    // Colorful Donut Distribution Chart (Screen 4)
                    if (calc.grossSalaryMinorUnits > 0L) {
                        item {
                            ClayChartCard(
                                title = if (isFa) "نمودار ترکیب حقوق و کسورات" else "Salary Breakdown",
                                subtitle = if (isFa) "سهم خالص، بیمه، مالیات و وام/کسورات" else "Net vs deductions"
                            ) {
                                val net = calc.netSalaryMinorUnits.coerceAtLeast(0L).toFloat()
                                val ins = calc.employeeInsuranceMinorUnits.toFloat()
                                val tax = calc.incomeTaxMinorUnits.toFloat()
                                val other = (calc.loanDeductionMinorUnits + calc.advanceDeductionMinorUnits + calc.customDeductionsMinorUnits).toFloat()
                                val total = (net + ins + tax + other).coerceAtLeast(1f)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Canvas(modifier = Modifier.size(104.dp)) {
                                        val strokeW = 14.dp.toPx()
                                        var startAngle = -90f
                                        listOf(
                                            net to clay.cyan,
                                            ins to clay.primary,
                                            tax to clay.orange,
                                            other to clay.red
                                        ).forEach { (v, col) ->
                                            if (v > 0f) {
                                                val sweep = (v / total) * 360f
                                                drawArc(
                                                    color = col,
                                                    startAngle = startAngle,
                                                    sweepAngle = sweep,
                                                    useCenter = false,
                                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                                )
                                                startAngle += sweep
                                            }
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        PayrollLegendRow(if (isFa) "خالص" else "Net", money(calc.netSalaryMinorUnits), clay.cyan)
                                        PayrollLegendRow(if (isFa) "بیمه" else "Insurance", money(calc.employeeInsuranceMinorUnits), clay.primary)
                                        PayrollLegendRow(if (isFa) "مالیات" else "Tax", money(calc.incomeTaxMinorUnits), clay.orange)
                                        PayrollLegendRow(if (isFa) "وام / سایر" else "Loans / Other", money(other.toLong()), clay.red)
                                    }
                                }
                            }
                        }
                    }

                    // Bottom PDF actions matching Screen 4
                    item {
                        ClayButton(
                            text = if (isFa) "پیش‌نمایش و دانلود PDF فیش حقوقی" else "Preview & Download PDF Slip",
                            icon = Icons.Rounded.PictureAsPdf,
                            containerColor = clay.primary,
                            onClick = onOpenPdfPreview,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ClayButton(
                                text = if (isFa) "ذخیره مستقیم PDF" else "Save PDF",
                                icon = Icons.Rounded.Download,
                                containerColor = clay.teal,
                                outlined = true,
                                onClick = { pdfSaver.launch("salary_slip_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.pdf") },
                                modifier = Modifier.weight(1f)
                            )
                            ClayButton(
                                text = if (isFa) "چاپ" else "Print",
                                icon = Icons.Rounded.Print,
                                containerColor = clay.purple,
                                outlined = true,
                                onClick = {
                                    val bytes = onBuildSalaryPdf(selectedPdfFormat)
                                    PdfReportEngine.printPdfBytes(context, "SalarySlip_${state.selectedJalaliYear}_${state.selectedJalaliMonth}", bytes)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if ((calc?.basePayMinorUnits ?: 0L) == 0L) {
                    item {
                        ClayCard(borderColor = clay.orange.copy(alpha = 0.4f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isFa) "برای محاسبه فیش، مقادیر حکم را در تنظیمات وارد کنید." else "Enter decree salary values in Settings.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = clay.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onOpenSettings) {
                                    Text(if (isFa) "تنظیمات" else "Settings", color = clay.cyan)
                                }
                            }
                        }
                    }
                }
            }

            // ======================== TAB 1: PROGRESSIVE TAX TABLE ========================
            1 -> {
                item {
                    if (taxTable != null) {
                        val headerTeal = Color(0xFF0E7490)
                        val subHeaderTint = if (clay.isDark) Color(0xFF17314A) else Color(0xFFE0F2FE)
                        val subHeaderText = clay.textPrimary

                        ClayCard(cornerRadius = 22.dp, borderColor = clay.cyan.copy(alpha = 0.4f), contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isFa) "جدول محاسبات مالیات حقوق" else "Progressive Salary Tax Table",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = clay.cyan
                                )
                                TextButton(onClick = { showEditTaxDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = clay.cyan)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isFa) "ویرایش پله‌ها" else "Edit Brackets", color = clay.cyan)
                                }
                            }
                            Spacer(Modifier.height(6.dp))

                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                            .background(Brush.horizontalGradient(listOf(headerTeal, Color(0xFF15803D))))
                                            .padding(vertical = 8.dp, horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = if (isFa) "محاسبات مالیات حقوق — ${JalaliCalendarEngine.persianMonthName(state.selectedJalaliMonth)} ${Formatters.formatDigits(state.selectedJalaliYear.toString(), p)}"
                                            else "Salary Tax Calculation",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .background(subHeaderTint)
                                            .border(0.5.dp, clay.glassBorder)
                                    ) {
                                        TaxCell(if (isFa) "کد" else "Code", 60.dp, subHeaderText, bold = true)
                                        TaxCell(if (isFa) "کارمند" else "Employee", 120.dp, subHeaderText, bold = true)
                                        TaxCell(if (isFa) "حقوق و مزایا" else "Gross Taxable", 115.dp, subHeaderText, bold = true)
                                        TaxCell(
                                            if (isFa) "معافیت ${Formatters.formatDigits("${taxTable.insuranceExemptionNumerator}/${taxTable.insuranceExemptionDenominator}", p)}"
                                            else "Exemption ${taxTable.insuranceExemptionNumerator}/${taxTable.insuranceExemptionDenominator}",
                                            115.dp, subHeaderText, bold = true
                                        )
                                        TaxCell(if (isFa) "مشمول مالیات" else "Net Taxable", 115.dp, subHeaderText, bold = true)
                                        taxTable.brackets.forEach { b ->
                                            val fromStr = Formatters.formatNumber(b.fromMinorUnits, p)
                                            val toStr = b.upToMinorUnits?.let { Formatters.formatNumber(it, p) } ?: "∞"
                                            val rateStr = Formatters.formatBpsAsPercent(b.rateBps, p)
                                            TaxCell(
                                                "${if (isFa) "از" else "From"} $fromStr\n${if (isFa) "تا" else "To"} $toStr\n($rateStr)",
                                                125.dp, subHeaderText, bold = true
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(105.dp)
                                                .background(Color(0xFF15803D))
                                                .border(0.5.dp, Color.White.copy(alpha = 0.25f))
                                                .padding(vertical = 10.dp, horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(if (isFa) "جمع مالیات" else "Total Tax", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .background(clay.surface)
                                            .border(0.5.dp, clay.glassBorder)
                                    ) {
                                        TaxCell(Formatters.formatDigits(taxTable.employeeCode, p), 60.dp, clay.textPrimary)
                                        TaxCell(taxTable.employeeName, 120.dp, clay.textPrimary, bold = true)
                                        TaxCell(Formatters.formatNumber(taxTable.grossTaxableEarningsMinorUnits, p), 115.dp, clay.textPrimary)
                                        TaxCell(Formatters.formatNumber(taxTable.insuranceExemptionMinorUnits, p), 115.dp, clay.teal)
                                        TaxCell(Formatters.formatNumber(taxTable.taxableIncomeAfterExemptionMinorUnits, p), 115.dp, clay.cyan, bold = true)
                                        taxTable.brackets.forEach { b ->
                                            TaxCell(
                                                Formatters.formatNumber(b.taxAmountMinorUnits, p),
                                                125.dp,
                                                if (b.taxAmountMinorUnits > 0L) clay.red else clay.textSecondary
                                            )
                                        }
                                        TaxCell(
                                            Formatters.formatNumber(taxTable.totalTaxMinorUnits, p),
                                            105.dp,
                                            if (taxTable.totalTaxMinorUnits > 0L) clay.red else clay.green,
                                            bold = true
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (isFa) "تمام مبالغ جدول به ریال است. معافیت فعلی (${taxTable.insuranceExemptionNumerator}/${taxTable.insuranceExemptionDenominator} بیمه سهم کارمند) و سقف پله‌ها کاملاً قابل ویرایش هستند."
                                else "All amounts are in IRR. Both insurance exemption ratio and bracket thresholds are editable.",
                                style = MaterialTheme.typography.labelSmall,
                                color = clay.textSecondary
                            )
                        }
                    }
                }
            }

            // ======================== TAB 2: TRACE & SNAPSHOTS ========================
            2 -> {
                if (result != null && result.warnings.isNotEmpty()) {
                    item {
                        ClayCard(borderColor = clay.orange.copy(alpha = 0.5f)) {
                            result.warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.bodyMedium, color = clay.textPrimary)
                            }
                        }
                    }
                }
                if (result != null) {
                    items(result.trace, key = { it.key }) { line ->
                        ClayCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isFa) line.labelFa else line.labelEn,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (line.key == "gross" || line.key == "net") FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = clay.textPrimary
                                    )
                                    Text(line.formula, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                                }
                                Text(
                                    text = money(line.amountMinorUnits),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (line.key == "net") clay.cyan else if (line.amountMinorUnits < 0L) clay.red else clay.textPrimary
                                )
                            }
                        }
                    }
                }
                if (state.snapshots.isNotEmpty()) {
                    item {
                        Text(
                            text = if (isFa) "تاریخچه اسنپ‌شات‌های قطعی" else "Finalized Snapshots",
                            style = MaterialTheme.typography.titleMedium,
                            color = clay.textPrimary
                        )
                    }
                    items(state.snapshots.take(5), key = { it.id }) { snap ->
                        ClayCard(cornerRadius = 16.dp, borderColor = clay.green.copy(alpha = 0.4f), contentPadding = PaddingValues(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${snap.jalaliYear}/${snap.jalaliMonth} • v${snap.versionNumber}", fontWeight = FontWeight.Bold, color = clay.textPrimary)
                                ClayStatusBadge("SHA-256 ✓", clay.green)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFinalizeDialog) {
        ClayDialog(
            title = if (isFa) "نهایی‌سازی فیش حقوقی" else "Finalize Payroll",
            onDismiss = { showFinalizeDialog = false },
            confirmText = if (isFa) "ثبت نهایی" else "Finalize",
            dismissText = if (isFa) "انصراف" else "Cancel",
            onConfirm = {
                onRecalculate(true, overrideReason.takeIf { it.isNotBlank() })
                overrideReason = ""
                showFinalizeDialog = false
            }
        ) {
            Text(
                if (isFa) "یک اسنپ‌شات غیرقابل تغییر همراه با هش SHA-256 و لاگ ممیزی ذخیره می‌شود."
                else "Creates an immutable snapshot with SHA-256 checksum and audit log.",
                style = MaterialTheme.typography.bodyMedium, color = clay.textSecondary
            )
            ClayInput(overrideReason, { overrideReason = it }, if (isFa) "یادداشت (اختیاری)" else "Audit note (optional)")
        }
    }

    if (showEditTaxDialog) {
        val cfg = state.payrollConfigs.firstOrNull()
        val initialBrackets = remember(cfg) {
            val parsed = runCatching { PayrollEngine.parseTaxBrackets(cfg?.taxBracketsJson.orEmpty()) }.getOrDefault(emptyList())
            parsed.ifEmpty {
                runCatching {
                    PayrollEngine.parseTaxBrackets(com.example.core.database.entity.PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON)
                }.getOrDefault(emptyList())
            }
        }
        var exemptionChoice by remember { mutableIntStateOf(cfg?.insuranceTaxExemptionNumerator ?: 7) }
        var exemptCap by remember { mutableStateOf((initialBrackets.getOrNull(0)?.upToMinorUnits ?: 400_000_000L).toString()) }
        var b2Cap by remember { mutableStateOf((initialBrackets.getOrNull(1)?.upToMinorUnits ?: 800_000_000L).toString()) }
        var b3Cap by remember { mutableStateOf((initialBrackets.getOrNull(2)?.upToMinorUnits ?: 1_000_000_000L).toString()) }
        var b4Cap by remember { mutableStateOf((initialBrackets.getOrNull(3)?.upToMinorUnits ?: 1_200_000_000L).toString()) }
        var b5Cap by remember { mutableStateOf((initialBrackets.getOrNull(4)?.upToMinorUnits ?: 1_400_000_000L).toString()) }

        ClayDialog(
            title = if (isFa) "ویرایش جدول مالیاتی و معافیت بیمه" else "Edit Tax Brackets",
            onDismiss = { showEditTaxDialog = false },
            confirmText = if (isFa) "ذخیره" else "Save",
            dismissText = if (isFa) "انصراف" else "Cancel",
            onConfirm = {
                val c1 = JalaliCalendarEngine.toEnglishDigits(exemptCap).toLongOrNull() ?: 400_000_000L
                val c2 = JalaliCalendarEngine.toEnglishDigits(b2Cap).toLongOrNull() ?: 800_000_000L
                val c3 = JalaliCalendarEngine.toEnglishDigits(b3Cap).toLongOrNull() ?: 1_000_000_000L
                val c4 = JalaliCalendarEngine.toEnglishDigits(b4Cap).toLongOrNull() ?: 1_200_000_000L
                val c5 = JalaliCalendarEngine.toEnglishDigits(b5Cap).toLongOrNull() ?: 1_400_000_000L
                val updated = listOf(
                    TaxBracket(0L, c1, 0),
                    TaxBracket(c1 + 1L, c2, 1000),
                    TaxBracket(c2 + 1L, c3, 1500),
                    TaxBracket(c3 + 1L, c4, 2000),
                    TaxBracket(c4 + 1L, c5, 2500),
                    TaxBracket(c5 + 1L, null, 3000)
                )
                onUpdateTaxTable(updated, exemptionChoice, 7)
                showEditTaxDialog = false
            }
        ) {
            ClayDropdown(
                label = if (isFa) "نسبت معافیت مالیاتی بیمه" else "Insurance Tax Exemption Ratio",
                options = listOf(7, 2, 0),
                selected = exemptionChoice,
                optionLabel = {
                    when (it) {
                        7 -> if (isFa) "هفت هفتم (7/7 — مطابق جدول اکسل)" else "7/7 (Full 7%)"
                        2 -> if (isFa) "دو هفتم (2/7)" else "2/7"
                        else -> if (isFa) "بدون معافیت (0/7)" else "0/7"
                    }
                },
                onSelected = { exemptionChoice = it }
            )
            ClayInput(exemptCap, { exemptCap = it }, if (isFa) "سقف پله معاف (۰٪) به ریال" else "0% Exempt Cap (IRR)")
            ClayInput(b2Cap, { b2Cap = it }, if (isFa) "سقف پله ۱۰٪" else "10% Cap (IRR)")
            ClayInput(b3Cap, { b3Cap = it }, if (isFa) "سقف پله ۱۵٪" else "15% Cap (IRR)")
            ClayInput(b4Cap, { b4Cap = it }, if (isFa) "سقف پله ۲۰٪" else "20% Cap (IRR)")
            ClayInput(b5Cap, { b5Cap = it }, if (isFa) "سقف پله ۲۵٪ (بالاتر ۳۰٪)" else "25% Cap (above 30%)")
        }
    }
}

@Composable
private fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    val clay = LocalClayColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(clay.secondarySurface.copy(alpha = 0.5f))
            .border(0.6.dp, clay.glassBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SlipSectionCard(
    title: String,
    accentColor: Color,
    rows: List<Pair<String, String>>,
    footerLabel: String,
    footerValue: String
) {
    val clay = LocalClayColors.current
    ClayCard(cornerRadius = 20.dp, borderColor = accentColor.copy(alpha = 0.42f), contentPadding = PaddingValues(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.16f))
                .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(vertical = 6.dp, horizontal = 10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
        }
        Spacer(Modifier.height(6.dp))
        rows.forEach { (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = clay.textSecondary)
                Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = clay.textPrimary)
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = accentColor.copy(alpha = 0.25f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(footerLabel, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary)
            Text(footerValue, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = accentColor)
        }
    }
}

@Composable
private fun PayrollLegendRow(label: String, value: String, color: Color) {
    val clay = LocalClayColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
        }
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary)
    }
}

@Composable
private fun TaxCell(text: String, width: Dp, color: Color, bold: Boolean = false) {
    Box(
        modifier = Modifier
            .width(width)
            .border(0.5.dp, LocalClayColors.current.glassBorder.copy(alpha = 0.45f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            textAlign = TextAlign.Center
        )
    }
}
