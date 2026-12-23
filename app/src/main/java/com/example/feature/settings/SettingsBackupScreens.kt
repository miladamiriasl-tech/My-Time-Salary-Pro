package com.example.feature.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.entity.SalaryBasis
import com.example.core.design.*
import com.example.ui.MainUiState
import java.io.File

// ======================== SCREENS 13 & 14: SETTINGS & SCHEDULE ========================
@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onUpdateSettings: ((com.example.core.database.entity.ApplicationSettingsEntity) -> com.example.core.database.entity.ApplicationSettingsEntity) -> Unit,
    onUpdateProfile: (String, String, String, String, String?, String?, String?, String?) -> Unit,
    onSaveSchedule: (com.example.core.database.entity.WorkScheduleEntity) -> Unit,
    onSavePayrollConfig: (com.example.core.database.entity.PayrollConfigurationEntity) -> Unit,
    onOpenWorkSchedule: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    val st = state.settings
    val isFa = st.languageCode == "fa"
    var tab by remember { mutableIntStateOf(0) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onUpdateSettings { it.copy(notificationsEnabled = true) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "تنظیمات برنامه" else "Settings Center", onBack = onBack)
            Spacer(Modifier.height(8.dp))
            ClayTabBar(
                tabs = listOf(if (isFa) "عمومی" else "General", if (isFa) "پروفایل" else "Profile", if (isFa) "حقوق و برنامه" else "Payroll"),
                selectedIndex = tab,
                onTabSelected = { tab = it }
            )
        }

        when (tab) {
            0 -> {
                item {
                    ClayCard(cornerRadius = 22.dp) {
                        ClayDropdown(
                            label = if (isFa) "زبان برنامه" else "Language",
                            options = listOf("fa", "en"),
                            selected = st.languageCode,
                            optionLabel = { if (it == "fa") "فارسی (RTL)" else "English (LTR)" },
                            onSelected = { code -> onUpdateSettings { it.copy(languageCode = code) } }
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (isFa) "حالت نمایش (تاریک / روشن)" else "Appearance (Dark / Light)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = clay.textPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        val themeOptions = listOf(
                            Triple("DARK", if (isFa) "تاریک" else "Dark", Icons.Rounded.DarkMode),
                            Triple("LIGHT", if (isFa) "روشن" else "Light", Icons.Rounded.LightMode),
                            Triple("SYSTEM", if (isFa) "سیستم" else "System", Icons.Rounded.BrightnessAuto)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            themeOptions.forEach { (mode, label, icon) ->
                                val selected = st.themeMode == mode
                                val accentColor = when (mode) {
                                    "LIGHT" -> clay.orange
                                    "DARK" -> clay.cyan
                                    else -> clay.primary
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 68.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (selected) accentColor.copy(alpha = if (clay.isDark) 0.22f else 0.14f)
                                            else clay.secondarySurface
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) accentColor else clay.glassBorder,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                                        .testTag("theme_option_${mode.lowercase()}")
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (selected) accentColor else clay.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) clay.textPrimary else clay.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        ClayDropdown(
                            label = if (isFa) "واحد پول" else "Currency",
                            options = listOf("IRR", "IRT"),
                            selected = st.currencyCode,
                            optionLabel = { if (it == "IRT") "تومان (IRT)" else "ریال (IRR)" },
                            onSelected = { cur -> onUpdateSettings { it.copy(currencyCode = cur) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "ارقام فارسی" else "Persian Digits", color = clay.textPrimary)
                            Switch(st.usePersianDigits, { v -> onUpdateSettings { it.copy(usePersianDigits = v) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "ساعت ۲۴ ساعته" else "24-Hour Time", color = clay.textPrimary)
                            Switch(st.use24HourTime, { v -> onUpdateSettings { it.copy(use24HourTime = v) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isFa) "یادآوری و اعلان‌ها" else "Reminders & Notifications", color = clay.textPrimary)
                            Switch(st.notificationsEnabled, { v ->
                                if (v && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onUpdateSettings { it.copy(notificationsEnabled = v) }
                                }
                            })
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("${if (isFa) "مقیاس فونت:" else "Font Scale:"} %.2fx".format(st.fontScaleMultiplier), style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                        Slider(
                            value = st.fontScaleMultiplier,
                            onValueChange = { scale -> onUpdateSettings { it.copy(fontScaleMultiplier = scale) } },
                            valueRange = 0.85f..1.3f
                        )
                    }
                }
            }
            1 -> {
                item {
                    var empName by remember(state.employee) { mutableStateOf(state.employee?.fullName.orEmpty()) }
                    var empNum by remember(state.employee) { mutableStateOf(state.employee?.employeeNumber.orEmpty()) }
                    var pos by remember(state.employee) { mutableStateOf(state.employee?.position.orEmpty()) }
                    var compName by remember(state.company) { mutableStateOf(state.company?.name.orEmpty()) }
                    var nationalId by remember(state.employee) { mutableStateOf(state.employee?.nationalId.orEmpty()) }
                    var insuranceNo by remember(state.employee) { mutableStateOf(state.employee?.insuranceNumber.orEmpty()) }
                    var birthJalali by remember(state.employee) { mutableStateOf(state.employee?.birthDateJalali.orEmpty()) }
                    var bankAccount by remember(state.employee) { mutableStateOf(state.employee?.bankAccountNumber.orEmpty()) }
                    ClayCard(cornerRadius = 22.dp) {
                        ClayInput(compName, { compName = it }, if (isFa) "نام شرکت / کارفرما" else "Company Name")
                        Spacer(Modifier.height(8.dp))
                        ClayInput(empName, { empName = it }, if (isFa) "نام و نام خانوادگی" else "Employee Name")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClayInput(empNum, { empNum = it }, if (isFa) "کد پرسنلی" else "Employee Code", modifier = Modifier.weight(1f))
                            ClayInput(pos, { pos = it }, if (isFa) "سمت کارمند" else "Position", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClayInput(nationalId, { nationalId = it }, if (isFa) "کدملی کارمند" else "National ID", modifier = Modifier.weight(1f))
                            ClayInput(insuranceNo, { insuranceNo = it }, if (isFa) "شماره بیمه" else "Insurance No.", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClayInput(birthJalali, { birthJalali = it }, if (isFa) "تاریخ تولد (شمسی)" else "Birth Date (Jalali)", modifier = Modifier.weight(1f))
                            ClayInput(bankAccount, { bankAccount = it }, if (isFa) "شماره حساب" else "Bank Account", modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        ClayButton(
                            text = if (isFa) "ذخیره مشخصات" else "Save Profile",
                            onClick = {
                                onUpdateProfile(
                                    empName, empNum, pos, compName,
                                    nationalId.trim().takeIf { it.isNotEmpty() },
                                    insuranceNo.trim().takeIf { it.isNotEmpty() },
                                    birthJalali.trim().takeIf { it.isNotEmpty() },
                                    bankAccount.trim().takeIf { it.isNotEmpty() }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            2 -> {
                item {
                    val cfg = state.payrollConfigs.firstOrNull()
                    val sched = state.schedules.firstOrNull()
                    if (cfg != null) {
                        var basis by remember(cfg) { mutableStateOf(cfg.salaryBasis) }
                        var baseSal by remember(cfg) { mutableStateOf(cfg.baseSalaryMinorUnits.toString()) }
                        var housing by remember(cfg) { mutableStateOf(cfg.housingAllowanceMinorUnits.toString()) }
                        var food by remember(cfg) { mutableStateOf(cfg.foodAllowanceMinorUnits.toString()) }
                        var marriage by remember(cfg) { mutableStateOf(cfg.marriageAllowanceMinorUnits.toString()) }
                        var childPer by remember(cfg) { mutableStateOf(cfg.childAllowancePerChildMinorUnits.toString()) }
                        var childCount by remember(cfg) { mutableStateOf(cfg.childrenCount.toString()) }
                        var seniority by remember(cfg) { mutableStateOf(cfg.seniorityAllowanceMonthlyMinorUnits.toString()) }
                        var responsibility by remember(cfg) { mutableStateOf(cfg.responsibilityAllowanceMinorUnits.toString()) }
                        var otBps by remember(cfg) { mutableStateOf((cfg.overtimeMultiplierBps / 100.0).toString()) }
                        var nightBps by remember(cfg) { mutableStateOf((cfg.nightMultiplierBps / 100.0).toString()) }
                        var insBps by remember(cfg) { mutableStateOf((cfg.employeeInsuranceRateBps / 100.0).toString()) }
                        var taxExRatio by remember(cfg) { mutableStateOf("${cfg.insuranceTaxExemptionNumerator}/${cfg.insuranceTaxExemptionDenominator}") }

                        ClayCard(cornerRadius = 22.dp) {
                            Text(if (isFa) "قوانین محاسبه حقوق و حکم (قابل ویرایش)" else "Editable Payroll & Decree Rules", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                            Text(
                                if (isFa) "توجه: مقادیر پیش‌فرض هیچ ادعای قانونی ندارند و باید توسط کاربر تنظیم شوند."
                                else "Note: Default values are configurable and not legally verified.",
                                style = MaterialTheme.typography.labelSmall,
                                color = clay.orange
                            )
                            Spacer(Modifier.height(8.dp))
                            ClayDropdown(
                                label = if (isFa) "مبنای حقوق" else "Salary Basis",
                                options = SalaryBasis.entries,
                                selected = basis,
                                optionLabel = { it.name },
                                onSelected = { basis = it }
                            )
                            Spacer(Modifier.height(8.dp))
                            ClayInput(baseSal, { baseSal = it }, if (isFa) "حقوق پایه ماهانه (ریال)" else "Monthly Base Salary (IRR)")
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClayInput(housing, { housing = it }, if (isFa) "حق مسکن" else "Housing", modifier = Modifier.weight(1f))
                                ClayInput(food, { food = it }, if (isFa) "بن خواربار" else "Food", modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClayInput(marriage, { marriage = it }, if (isFa) "حق تاهل" else "Marriage", modifier = Modifier.weight(1f))
                                ClayInput(seniority, { seniority = it }, if (isFa) "پایه سنوات ماهانه" else "Seniority", modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClayInput(childPer, { childPer = it }, if (isFa) "حق فرزند (هر نفر)" else "Child Allow.", modifier = Modifier.weight(1f))
                                ClayInput(childCount, { childCount = it }, if (isFa) "تعداد فرزند" else "Children", modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            ClayInput(responsibility, { responsibility = it }, if (isFa) "فوق‌العاده مسئولیت (ریال)" else "Responsibility Allowance (IRR)")
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClayInput(otBps, { otBps = it }, if (isFa) "ضریب اضافه‌کار (٪)" else "Overtime (%)", modifier = Modifier.weight(1f))
                                ClayInput(nightBps, { nightBps = it }, if (isFa) "ضریب شب‌کاری (٪)" else "Night (%)", modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClayInput(insBps, { insBps = it }, if (isFa) "بیمه کارمند (٪)" else "Insurance (%)", modifier = Modifier.weight(1f))
                                ClayDropdown(
                                    label = if (isFa) "معافیت مالیاتی بیمه" else "Ins. Tax Exempt",
                                    options = listOf("7/7", "2/7", "0/7"),
                                    selected = if (taxExRatio in listOf("7/7", "2/7", "0/7")) taxExRatio else "7/7",
                                    optionLabel = {
                                        when (it) {
                                            "7/7" -> if (isFa) "هفت هفتم (7/7)" else "7/7"
                                            "2/7" -> if (isFa) "دو هفتم (2/7)" else "2/7"
                                            else -> if (isFa) "بدون معافیت (0/7)" else "0/7"
                                        }
                                    },
                                    onSelected = { taxExRatio = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            ClayButton(
                                text = if (isFa) "ذخیره قوانین حقوق" else "Save Payroll Rules",
                                onClick = {
                                    val ratioParts = taxExRatio.split("/")
                                    val num = ratioParts.getOrNull(0)?.toIntOrNull() ?: 7
                                    val den = ratioParts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 7
                                    onSavePayrollConfig(
                                        cfg.copy(
                                            salaryBasis = basis,
                                            baseSalaryMinorUnits = JalaliCalendarEngine.toEnglishDigits(baseSal).toLongOrNull() ?: 0L,
                                            housingAllowanceMinorUnits = JalaliCalendarEngine.toEnglishDigits(housing).toLongOrNull() ?: 0L,
                                            foodAllowanceMinorUnits = JalaliCalendarEngine.toEnglishDigits(food).toLongOrNull() ?: 0L,
                                            marriageAllowanceMinorUnits = JalaliCalendarEngine.toEnglishDigits(marriage).toLongOrNull() ?: 0L,
                                            childAllowancePerChildMinorUnits = JalaliCalendarEngine.toEnglishDigits(childPer).toLongOrNull() ?: 0L,
                                            childrenCount = (JalaliCalendarEngine.toEnglishDigits(childCount).toIntOrNull() ?: 0).coerceAtLeast(0),
                                            seniorityAllowanceMonthlyMinorUnits = JalaliCalendarEngine.toEnglishDigits(seniority).toLongOrNull() ?: 0L,
                                            responsibilityAllowanceMinorUnits = JalaliCalendarEngine.toEnglishDigits(responsibility).toLongOrNull() ?: 0L,
                                            overtimeMultiplierBps = ((JalaliCalendarEngine.toEnglishDigits(otBps).toDoubleOrNull() ?: 140.0) * 100).toInt(),
                                            nightMultiplierBps = ((JalaliCalendarEngine.toEnglishDigits(nightBps).toDoubleOrNull() ?: 35.0) * 100).toInt(),
                                            employeeInsuranceRateBps = ((JalaliCalendarEngine.toEnglishDigits(insBps).toDoubleOrNull() ?: 7.0) * 100).toInt(),
                                            insuranceTaxExemptionNumerator = num,
                                            insuranceTaxExemptionDenominator = den,
                                            updatedAtEpochMillis = System.currentTimeMillis()
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (sched != null) {
                        Spacer(Modifier.height(12.dp))
                        ClayCard(
                            cornerRadius = 22.dp,
                            borderColor = clay.teal.copy(alpha = 0.4f),
                            onClick = onOpenWorkSchedule
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isFa) "برنامه کاری و شیفت‌ها" else "Work Schedule & Shifts", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                                    Text(
                                        if (isFa) "مدیریت روزهای کاری، استراحت خودکار، فرجه تأخیر و شیفت‌ها"
                                        else "Configure working days, auto break, grace period & shifts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = clay.textSecondary
                                    )
                                }
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = clay.teal)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ======================== SCREEN 13: WORK SCHEDULE & SHIFTS ========================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkScheduleScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveSchedule: (com.example.core.database.entity.WorkScheduleEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val sched = state.schedules.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(
                title = if (isFa) "برنامه کاری و شیفت‌ها" else "Work Schedule & Shifts",
                subtitle = if (isFa) "تاریخ اجرا، روزهای کاری، استراحت خودکار و فرجه تأخیر" else "Effective date, working days & rules",
                onBack = onBack
            )
        }
        if (sched == null) {
            item {
                ClayEmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = if (isFa) "برنامه‌ای یافت نشد" else "No schedule found",
                    message = if (isFa) "ابتدا پروفایل شرکت را در تنظیمات تکمیل کنید." else "Set up your company profile first."
                )
            }
        } else {
            item {
                var effectiveFrom by remember(sched) { mutableStateOf(sched.effectiveFromIso) }
                var bitmask by remember(sched) { mutableIntStateOf(sched.workingDaysBitmask) }
                var fridayWork by remember(sched) { mutableStateOf(sched.fridayIsWorkingDay) }
                var startText by remember(sched) { mutableStateOf(Formatters.formatMinuteOfDay(sched.defaultStartMinuteOfDay, true, false)) }
                var endText by remember(sched) { mutableStateOf(Formatters.formatMinuteOfDay(sched.defaultEndMinuteOfDay, true, false)) }
                var thuEndText by remember(sched) { mutableStateOf(sched.thursdayEndMinuteOfDay?.let { Formatters.formatMinuteOfDay(it, true, false) }.orEmpty()) }
                var reqMin by remember(sched) { mutableStateOf(sched.defaultRequiredDailyMinutes.toString()) }
                var autoBrk by remember(sched) { mutableStateOf(sched.autoBreakMinutes.toString()) }
                var autoBrkThresh by remember(sched) { mutableStateOf(sched.autoBreakThresholdMinutes.toString()) }
                var lateGrace by remember(sched) { mutableStateOf(sched.lateGraceMinutes.toString()) }
                var earlyGrace by remember(sched) { mutableStateOf(sched.earlyDepartureGraceMinutes.toString()) }
                var isRotating by remember(sched) { mutableStateOf(sched.isRotatingShift) }

                val dayLabels = if (isFa) JalaliCalendarEngine.PERSIAN_WEEKDAY_NAMES else JalaliCalendarEngine.ENGLISH_WEEKDAY_NAMES

                ClayCard(cornerRadius = 22.dp, borderColor = clay.cyan.copy(alpha = 0.35f)) {
                    ClayInput(effectiveFrom, { effectiveFrom = it }, if (isFa) "تاریخ اجرا (YYYY-MM-DD)" else "Effective From (YYYY-MM-DD)")
                    Spacer(Modifier.height(10.dp))
                    Text(if (isFa) "روزهای کاری هفته" else "Working Days", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dayLabels.forEachIndexed { idx, label ->
                            val isOn = if (idx == 6) fridayWork else (bitmask and (1 shl idx)) != 0
                            val accent = if (idx == 6) clay.red else clay.cyan
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isOn) accent.copy(alpha = 0.22f) else clay.secondarySurface.copy(alpha = 0.5f))
                                    .border(1.dp, if (isOn) accent else clay.glassBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (idx == 6) fridayWork = !fridayWork
                                        else bitmask = bitmask xor (1 shl idx)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(label, color = if (isOn) clay.textPrimary else clay.textSecondary, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                ClayCard(cornerRadius = 22.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayInput(startText, { startText = it }, if (isFa) "شروع کار (HH:mm)" else "Start", modifier = Modifier.weight(1f))
                        ClayInput(endText, { endText = it }, if (isFa) "پایان کار (HH:mm)" else "End", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayInput(thuEndText, { thuEndText = it }, if (isFa) "پایان پنجشنبه" else "Thu End", placeholder = "12:00", modifier = Modifier.weight(1f))
                        ClayInput(reqMin, { reqMin = it }, if (isFa) "موظفی روزانه (دقیقه)" else "Required (min)", modifier = Modifier.weight(1f))
                    }
                }

                Spacer(Modifier.height(12.dp))
                ClayCard(cornerRadius = 22.dp, borderColor = clay.teal.copy(alpha = 0.35f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayInput(autoBrk, { autoBrk = it }, if (isFa) "استراحت خودکار (دقیقه)" else "Auto Break (min)", modifier = Modifier.weight(1f))
                        ClayInput(autoBrkThresh, { autoBrkThresh = it }, if (isFa) "آستانه اعمال (دقیقه)" else "Threshold (min)", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClayInput(lateGrace, { lateGrace = it }, if (isFa) "فرجه تأخیر (دقیقه)" else "Late Grace (min)", modifier = Modifier.weight(1f))
                        ClayInput(earlyGrace, { earlyGrace = it }, if (isFa) "فرجه تعجیل (دقیقه)" else "Early Grace (min)", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isFa) "شیفت چرخشی / شبانه" else "Rotating / Night Shift", color = clay.textPrimary)
                        Switch(isRotating, { isRotating = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    ClayButton(
                        text = if (isFa) "ذخیره برنامه کاری" else "Save Work Schedule",
                        icon = Icons.Rounded.Save,
                        containerColor = clay.primary,
                        onClick = {
                            val startM = Formatters.parseTimeToMinutes(startText) ?: sched.defaultStartMinuteOfDay
                            val endM = Formatters.parseTimeToMinutes(endText) ?: sched.defaultEndMinuteOfDay
                            val thuM = thuEndText.takeIf { it.isNotBlank() }?.let { Formatters.parseTimeToMinutes(it) }
                            onSaveSchedule(
                                sched.copy(
                                    effectiveFromIso = effectiveFrom.ifBlank { sched.effectiveFromIso },
                                    workingDaysBitmask = bitmask,
                                    fridayIsWorkingDay = fridayWork,
                                    defaultStartMinuteOfDay = startM,
                                    defaultEndMinuteOfDay = endM,
                                    thursdayEndMinuteOfDay = thuM,
                                    defaultRequiredDailyMinutes = JalaliCalendarEngine.toEnglishDigits(reqMin).toIntOrNull()?.coerceAtLeast(60) ?: 440,
                                    autoBreakMinutes = JalaliCalendarEngine.toEnglishDigits(autoBrk).toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                    autoBreakThresholdMinutes = JalaliCalendarEngine.toEnglishDigits(autoBrkThresh).toIntOrNull()?.coerceAtLeast(0) ?: 360,
                                    lateGraceMinutes = JalaliCalendarEngine.toEnglishDigits(lateGrace).toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                    earlyDepartureGraceMinutes = JalaliCalendarEngine.toEnglishDigits(earlyGrace).toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                    isRotatingShift = isRotating,
                                    updatedAtEpochMillis = System.currentTimeMillis()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

// ======================== SCREEN 12: BACKUP & SECURITY ========================
@Composable
fun BackupScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onCreateBackup: (String?) -> Unit,
    onPreviewLocalBackup: (String, String?) -> Unit,
    onPreviewExternalBackup: (Uri, String?) -> Unit,
    onConfirmRestore: () -> Unit,
    onDismissPreview: () -> Unit,
    onUpdateSettings: ((com.example.core.database.entity.ApplicationSettingsEntity) -> com.example.core.database.entity.ApplicationSettingsEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    var password by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }

    val shareBackupFile: (String) -> Unit = { path ->
        runCatching {
            val file = File(path)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, if (isFa) "اشتراک‌گذاری فایل پشتیبان" else "Share Backup"))
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPreviewExternalBackup(uri, restorePassword.takeIf { it.isNotBlank() })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "پشتیبان‌گیری و امنیت" else "Backup & Restore", onBack = onBack)
        }
        // Shield AES-256-GCM Hero Card (Screen 12)
        item {
            ClayCard(cornerRadius = 24.dp, borderColor = clay.cyan.copy(alpha = 0.45f)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(clay.primary.copy(alpha = 0.25f), clay.cyan.copy(alpha = 0.2f))))
                            .border(1.dp, clay.cyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = clay.cyan, modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("AES-256-GCM", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isFa) "فایل‌های پشتیبان رمزگذاری‌شده با AES-256-GCM و PBKDF2WithHmacSHA256 ایمن می‌شوند. پایگاه داده محلی Room روی دستگاه بدون رمزنگاری SQLite است."
                        else "Encrypted backups use AES-256-GCM with PBKDF2WithHmacSHA256. The local on-device Room SQLite database itself is unencrypted.",
                        style = MaterialTheme.typography.labelSmall,
                        color = clay.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (isFa) "پشتیبان‌گیری خودکار دوره‌ای" else "Auto Backup Interval", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = clay.textPrimary)
                        Text(
                            if (isFa) "بازه‌ی پیشنهادی برای یادآوری/پشتیبان‌گیری محلی" else "Preferred local backup cadence",
                            style = MaterialTheme.typography.labelSmall,
                            color = clay.textSecondary
                        )
                    }
                    Switch(
                        checked = state.settings.autoBackupIntervalDays > 0,
                        onCheckedChange = { on -> onUpdateSettings { it.copy(autoBackupIntervalDays = if (on) 7 else 0) } }
                    )
                }
                if (state.settings.autoBackupIntervalDays > 0) {
                    Spacer(Modifier.height(8.dp))
                    ClayDropdown(
                        label = if (isFa) "بازه زمانی" else "Interval",
                        options = listOf(1, 7, 30),
                        selected = if (state.settings.autoBackupIntervalDays in listOf(1, 7, 30)) state.settings.autoBackupIntervalDays else 7,
                        optionLabel = {
                            when (it) {
                                1 -> if (isFa) "روزانه" else "Daily"
                                7 -> if (isFa) "هفتگی" else "Weekly"
                                else -> if (isFa) "ماهانه" else "Monthly"
                            }
                        },
                        onSelected = { days -> onUpdateSettings { it.copy(autoBackupIntervalDays = days) } }
                    )
                }
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(if (isFa) "ایجاد نسخه پشتیبان جدید" else "Create Backup", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                Spacer(Modifier.height(8.dp))
                ClayInput(password, { password = it }, if (isFa) "رمز عبور (خالی = بدون رمزنگاری)" else "Password (blank = unencrypted)")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ClayButton(
                        text = if (isFa) "پشتیبان رمزنگاری‌شده" else "Encrypted",
                        icon = Icons.Rounded.Lock,
                        onClick = { if (password.isNotBlank()) onCreateBackup(password) },
                        enabled = password.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    )
                    ClayButton(
                        text = if (isFa) "پشتیبان ساده" else "Plain JSON",
                        icon = Icons.Rounded.Save,
                        containerColor = clay.teal,
                        outlined = true,
                        onClick = { onCreateBackup(null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(if (isFa) "بازیابی از فایل خارجی" else "Restore from File", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
                Spacer(Modifier.height(8.dp))
                ClayInput(restorePassword, { restorePassword = it }, if (isFa) "رمز فایل (در صورت رمزنگاری)" else "Backup Password (if encrypted)")
                Spacer(Modifier.height(8.dp))
                ClayButton(
                    text = if (isFa) "انتخاب فایل پشتیبان" else "Pick Backup File",
                    icon = Icons.Rounded.Restore,
                    containerColor = clay.purple,
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            Text(if (isFa) "تاریخچه نسخه‌های محلی" else "Local Backup History", style = MaterialTheme.typography.titleMedium, color = clay.textPrimary)
        }
        items(state.backupHistory, key = { it.filePath }) { item ->
            ClayCard(cornerRadius = 16.dp, onClick = { onPreviewLocalBackup(item.filePath, restorePassword.takeIf { it.isNotBlank() }) }) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.fileName, fontWeight = FontWeight.SemiBold, color = clay.textPrimary)
                        Text("${item.sizeBytes} bytes", style = MaterialTheme.typography.labelSmall, color = clay.textSecondary)
                    }
                    ClayStatusBadge(if (item.isEncrypted) "AES-256" else "JSON", if (item.isEncrypted) clay.green else clay.orange)
                    Spacer(Modifier.width(6.dp))
                    ClayIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = if (isFa) "اشتراک‌گذاری" else "Share",
                        onClick = { shareBackupFile(item.filePath) },
                        tint = clay.cyan
                    )
                }
            }
        }
    }

    state.backupPreview?.let { prev ->
        ClayDialog(
            title = if (isFa) "پیش‌نمایش بازیابی" else "Restore Preview",
            onDismiss = onDismissPreview,
            confirmText = if (isFa) "تأیید بازیابی" else "Confirm Restore",
            dismissText = if (isFa) "لغو" else "Cancel",
            onConfirm = onConfirmRestore
        ) {
            Text(
                text = "Checksum SHA-256: ${if (prev.checksumValid) "✓ Valid" else "✕ Invalid"}\n" +
                    "Companies: ${prev.companiesCount} | Employees: ${prev.employeesCount}\n" +
                    "Days: ${prev.attendanceDaysCount} | Sessions: ${prev.workSessionsCount}\n" +
                    "Leaves: ${prev.leavesCount} | Missions: ${prev.missionsCount}\n" +
                    "Snapshots: ${prev.payrollSnapshotsCount} | Loans: ${prev.loansCount}\n" +
                    (if (isFa) "قبل از بازیابی، یک پشتیبان ایمنی خودکار ذخیره می‌شود." else "An automatic pre-restore safety backup will be created."),
                style = MaterialTheme.typography.bodyMedium,
                color = clay.textPrimary
            )
        }
    }
}

// ======================== SCREEN 16: ABOUT & SECURITY ========================
@Composable
fun AboutScreen(
    isFa: Boolean,
    auditLogs: List<com.example.core.database.entity.AuditLogEntity> = emptyList(),
    usePersianDigits: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val clay = LocalClayColors.current
    var showAuditLog by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SpatialSectionHeader(title = if (isFa) "درباره برنامه و امنیت" else "About & Security", onBack = onBack)
        }
        item {
            ClayCard(cornerRadius = 26.dp, borderColor = clay.cyan.copy(alpha = 0.45f)) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    SpatialBrandLogo(size = 84.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("وقت و حقوق پرو", style = MaterialTheme.typography.headlineMedium, color = clay.textPrimary)
                    Text("MY TIME & SALARY PRO • v1.0.0", style = MaterialTheme.typography.labelSmall, color = clay.cyan)
                    Spacer(Modifier.height(8.dp))
                    ClayStatusBadge(if (isFa) "عملکرد کاملاً آفلاین" else "100% Offline", clay.green)
                }
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp) {
                Text(if (isFa) "امنیت و شفافیت ذخیره‌سازی" else "Storage & Security", style = MaterialTheme.typography.titleMedium, color = clay.cyan)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isFa) "• تمام اطلاعات به‌صورت محلی و بدون ارسال به اینترنت روی دستگاه شما نگهداری می‌شوند.\n• فایل‌های پشتیبان رمزنگاری‌شده از AES-256-GCM و PBKDF2WithHmacSHA256 استفاده می‌کنند.\n• پایگاه داده محلی Room به صورت استاندارد بدون رمزنگاری SQLite است."
                    else "• All records stay strictly offline on your device.\n• Encrypted backups use AES-256-GCM with PBKDF2WithHmacSHA256.\n• Local Room SQLite storage itself is unencrypted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = clay.textSecondary
                )
            }
        }
        item {
            ClayCard(cornerRadius = 22.dp, borderColor = clay.orange.copy(alpha = 0.35f)) {
                Text(if (isFa) "محدودیت‌های مستند" else "Known Limitations", style = MaterialTheme.typography.titleMedium, color = clay.orange)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isFa) "• فرمت قدیمی باینری اکسل (.xls) پشتیبانی نمی‌شود؛ فقط .xlsx و .csv.\n• هیچ نرخ مالیاتی یا بیمه پیش‌فرضی ادعای تأیید قانونی ندارد و همگی قابل ویرایش هستند.\n• تاریخ‌های قمری تعطیلات رسمی ممکن است با رؤیت هلال ماه ±۱ روز جابه‌جا شوند."
                    else "• Legacy binary .xls Excel files are not supported (use .xlsx or .csv).\n• Default tax/insurance values are editable starting templates and not legally certified.\n• Lunar holiday dates may shift by ±1 day based on official moon sightings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = clay.textSecondary
                )
            }
        }
        item {
            ClayButton(
                text = if (isFa) "مشاهده تاریخچه تغییرات (Audit Log)" else "View Audit Log",
                icon = Icons.Rounded.History,
                containerColor = clay.primary,
                outlined = true,
                onClick = { showAuditLog = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showAuditLog) {
        ClayDialog(
            title = if (isFa) "تاریخچه تغییرات و لاگ ممیزی" else "Audit Log",
            onDismiss = { showAuditLog = false },
            confirmText = if (isFa) "بستن" else "Close",
            onConfirm = { showAuditLog = false }
        ) {
            if (auditLogs.isEmpty()) {
                Text(
                    if (isFa) "هنوز رویدادی ثبت نشده است." else "No audit entries recorded yet.",
                    color = clay.textSecondary
                )
            } else {
                auditLogs.take(15).forEach { log ->
                    val d = SimpleDate.fromEpochMillis(log.timestampEpochMillis)
                    val jDate = JalaliCalendarEngine.fromGregorian(d).formatSlash(usePersianDigits)
                    val tStr = Formatters.formatMinuteOfDay(SimpleDate.minuteOfDayFromEpoch(log.timestampEpochMillis), true, usePersianDigits)
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text("${log.action} • ${log.entityType}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = clay.cyan)
                        Text(
                            "$jDate $tStr" + (if (!log.reason.isNullOrBlank()) " — ${log.reason}" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = clay.textSecondary
                        )
                    }
                    HorizontalDivider(color = clay.glassBorder.copy(alpha = 0.35f))
                }
            }
        }
    }
}
