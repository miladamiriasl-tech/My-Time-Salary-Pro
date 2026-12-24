package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.dao.AttendanceDayWithSessions
import com.example.core.database.entity.*
import com.example.core.export.*
import com.example.core.notifications.NotificationHelper
import com.example.data.repository.AppRepository
import com.example.data.repository.BackupHistoryItem
import com.example.data.repository.BackupPreview
import com.example.data.repository.BackupRepository
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.PayrollComputationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val isLoading: Boolean = true,
    val nowEpochMillis: Long = System.currentTimeMillis(),
    val settings: ApplicationSettingsEntity = ApplicationSettingsEntity(),
    val company: CompanyEntity? = null,
    val employee: EmployeeEntity? = null,
    val selectedJalaliYear: Int = JalaliCalendarEngine.todayJalali().year,
    val selectedJalaliMonth: Int = JalaliCalendarEngine.todayJalali().month,
    val selectedDate: SimpleDate = SimpleDate.today(),
    val openSession: WorkSessionEntity? = null,
    val openBreak: BreakEntity? = null,
    val monthDays: List<AttendanceDayWithSessions> = emptyList(),
    val recentDays: List<AttendanceDayWithSessions> = emptyList(),
    val schedules: List<WorkScheduleEntity> = emptyList(),
    val leaves: List<LeaveEntity> = emptyList(),
    val absences: List<AbsenceEntity> = emptyList(),
    val missions: List<MissionEntity> = emptyList(),
    val holidays: List<HolidayEntity> = emptyList(),
    val payrollConfigs: List<PayrollConfigurationEntity> = emptyList(),
    val latestPayrollResult: PayrollComputationResult? = null,
    val allPayrolls: List<PayrollCalculationEntity> = emptyList(),
    val snapshots: List<PayrollSnapshotEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val advances: List<AdvanceEntity> = emptyList(),
    val allowances: List<AllowanceEntity> = emptyList(),
    val deductions: List<DeductionEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val backupHistory: List<BackupHistoryItem> = emptyList(),
    val backupPreview: BackupPreview? = null,
    val excelPreview: ExcelImportPreview? = null,
    val attendanceSaveVersion: Int = 0,
    val message: String? = null,
    val errorMessage: String? = null
)

class MainViewModel(
    private val repository: AppRepository,
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val _state = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                _state.update { it.copy(nowEpochMillis = System.currentTimeMillis()) }
                delay(1000L)
            }
        }
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val profile = withContext(Dispatchers.IO) { repository.ensureInitialized() }
            val empId = profile.employee.id
            val compId = profile.company.id
            _state.update {
                it.copy(
                    isLoading = false,
                    company = profile.company,
                    employee = profile.employee,
                    settings = profile.settings,
                    backupHistory = backupRepository.listBackupHistory()
                )
            }

            // Collect reactive database streams
            launch { repository.observeSettings().filterNotNull().collect { st -> _state.update { it.copy(settings = st) } } }
            launch { repository.observeCompanies().collect { list -> _state.update { it.copy(company = list.firstOrNull() ?: it.company) } } }
            launch { repository.observeEmployees().collect { list -> _state.update { it.copy(employee = list.firstOrNull() ?: it.employee) } } }
            launch { repository.observeOpenSessions(empId).collect { list -> _state.update { it.copy(openSession = list.firstOrNull()) } } }
            launch { repository.observeOpenBreaks().collect { list -> _state.update { it.copy(openBreak = list.firstOrNull()) } } }
            launch { repository.observeRecentDays(empId, 12).collect { list -> _state.update { it.copy(recentDays = list) } } }
            launch { repository.observeSchedules(compId).collect { list -> _state.update { it.copy(schedules = list) } } }
            launch { repository.observeLeaves(empId).collect { list -> _state.update { it.copy(leaves = list) } } }
            launch { repository.observeAbsences(empId).collect { list -> _state.update { it.copy(absences = list) } } }
            launch { repository.observeMissions(empId).collect { list -> _state.update { it.copy(missions = list) } } }
            launch { repository.observeHolidays(compId).collect { list -> _state.update { it.copy(holidays = list) } } }
            launch { repository.observePayrollConfigs(empId).collect { list -> _state.update { it.copy(payrollConfigs = list) } } }
            launch { repository.observeAllPayrolls(empId).collect { list -> _state.update { it.copy(allPayrolls = list) } } }
            launch { repository.observeSnapshots(empId).collect { list -> _state.update { it.copy(snapshots = list) } } }
            launch { repository.observeLoans(empId).collect { list -> _state.update { it.copy(loans = list) } } }
            launch { repository.observeAdvances(empId).collect { list -> _state.update { it.copy(advances = list) } } }
            launch { repository.observeAllowances(empId).collect { list -> _state.update { it.copy(allowances = list) } } }
            launch { repository.observeDeductions(empId).collect { list -> _state.update { it.copy(deductions = list) } } }
            launch { repository.observeAuditLogs().collect { list -> _state.update { it.copy(auditLogs = list) } } }

            observeMonthRange(empId, _state.value.selectedJalaliYear, _state.value.selectedJalaliMonth)
            recalculatePayroll(finalize = false)
        }
    }

    private var monthJob: kotlinx.coroutines.Job? = null
    private fun observeMonthRange(empId: String, year: Int, month: Int) {
        monthJob?.cancel()
        val bounds = JalaliCalendarEngine.monthBounds(year, month)
        monthJob = viewModelScope.launch {
            repository.observeDaysInRange(
                empId,
                bounds.startGregorian.toIsoString(),
                bounds.endGregorian.toIsoString()
            ).collect { days ->
                _state.update { it.copy(monthDays = days) }
                recalculatePayroll(finalize = false)
            }
        }
    }

    fun selectMonth(year: Int, month: Int) {
        val normYear: Int
        val normMonth: Int
        when {
            month < 1 -> { normYear = year - 1; normMonth = 12 }
            month > 12 -> { normYear = year + 1; normMonth = 1 }
            else -> { normYear = year; normMonth = month }
        }
        _state.update { it.copy(selectedJalaliYear = normYear, selectedJalaliMonth = normMonth) }
        val compId = _state.value.company?.id
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.ensureIranHolidaysForYear(compId, normYear) }
        }
        _state.value.employee?.id?.let { observeMonthRange(it, normYear, normMonth) }
    }

    fun selectDate(date: SimpleDate) {
        _state.update { it.copy(selectedDate = date) }
    }

    fun clearMessage() = _state.update { it.copy(message = null, errorMessage = null) }
    fun notifySuccess(msg: String) = showMessage(msg)
    fun notifyError(err: String?) = showError(err)

    fun clockIn() {
        val emp = _state.value.employee ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { repository.clockIn(emp) }
            res.onSuccess { showMessage(isFa("شروع کار ثبت شد.", "Clocked in successfully.")) }
                .onFailure { showError(it.message) }
        }
    }

    fun clockOut() {
        val emp = _state.value.employee ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { repository.clockOut(emp) }
            res.onSuccess { showMessage(isFa("پایان کار ثبت شد.", "Clocked out successfully.")) }
                .onFailure { showError(it.message) }
        }
    }

    fun startBreak() {
        val emp = _state.value.employee ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { repository.startBreak(emp) }
            res.onSuccess { showMessage(isFa("استراحت آغاز شد.", "Break started.")) }
                .onFailure { showError(it.message) }
        }
    }

    fun endBreak() {
        val emp = _state.value.employee ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { repository.endBreak(emp) }
            res.onSuccess { showMessage(isFa("استراحت پایان یافت.", "Break ended.")) }
                .onFailure { showError(it.message) }
        }
    }

    /** Quick-add entry (e.g. from the calendar) with break minutes only. */
    fun addManualSession(
        date: SimpleDate,
        entryText: String,
        exitText: String,
        breakMinutesText: String,
        notes: String
    ) {
        saveManualSessionInternal(
            editingSessionId = null,
            date = date,
            entryText = entryText,
            exitText = exitText,
            breakMinutesText = breakMinutesText,
            notes = notes,
            breakStartText = "",
            breakEndText = ""
        )
    }

    /** Full manual form save with optional real break start/end clock times. */
    fun saveNewManualSession(
        date: SimpleDate,
        entryText: String,
        exitText: String,
        breakMinutesText: String,
        notes: String,
        breakStartText: String,
        breakEndText: String
    ) {
        saveManualSessionInternal(
            editingSessionId = null,
            date = date,
            entryText = entryText,
            exitText = exitText,
            breakMinutesText = breakMinutesText,
            notes = notes,
            breakStartText = breakStartText,
            breakEndText = breakEndText
        )
    }

    /** Updates an existing (manual or Excel-imported) session in place. */
    fun updateManualSession(
        sessionId: String,
        date: SimpleDate,
        entryText: String,
        exitText: String,
        breakMinutesText: String,
        notes: String,
        breakStartText: String,
        breakEndText: String
    ) {
        saveManualSessionInternal(
            editingSessionId = sessionId,
            date = date,
            entryText = entryText,
            exitText = exitText,
            breakMinutesText = breakMinutesText,
            notes = notes,
            breakStartText = breakStartText,
            breakEndText = breakEndText
        )
    }

    private fun saveManualSessionInternal(
        editingSessionId: String?,
        date: SimpleDate,
        entryText: String,
        exitText: String,
        breakMinutesText: String,
        notes: String,
        breakStartText: String,
        breakEndText: String
    ) {
        val emp = _state.value.employee ?: return
        val entryMin = Formatters.parseTimeToMinutes(entryText)
        val exitMin = Formatters.parseTimeToMinutes(exitText)
        if (entryMin == null || exitMin == null) {
            showError(isFa("فرمت ساعت نامعتبر است (مثال: 07:30).", "Invalid time format (e.g. 07:30)."))
            return
        }
        if (entryMin == exitMin) {
            showError(isFa("ساعت خروج نمی‌تواند با ساعت ورود برابر باشد.", "Exit time cannot equal entry time."))
            return
        }
        val breakRaw = JalaliCalendarEngine.toEnglishDigits(breakMinutesText.trim())
        val breakMin = if (breakRaw.isEmpty()) {
            0
        } else {
            val parsed = breakRaw.toIntOrNull()
            if (parsed == null || parsed < 0) {
                showError(isFa("مدت استراحت باید عددی صحیح و نامنفی باشد.", "Break duration must be a non-negative whole number."))
                return
            }
            parsed
        }
        val breakStartClean = breakStartText.trim()
        val breakEndClean = breakEndText.trim()
        if (breakStartClean.isNotEmpty() != breakEndClean.isNotEmpty()) {
            showError(
                isFa(
                    "زمان شروع و پایان استراحت را هر دو وارد کنید یا هر دو را خالی بگذارید.",
                    "Enter both break start and end times, or leave both empty."
                )
            )
            return
        }
        val breakStartMin = if (breakStartClean.isEmpty()) null else Formatters.parseTimeToMinutes(breakStartClean)
        val breakEndMin = if (breakEndClean.isEmpty()) null else Formatters.parseTimeToMinutes(breakEndClean)
        if ((breakStartClean.isNotEmpty() && breakStartMin == null) ||
            (breakEndClean.isNotEmpty() && breakEndMin == null)
        ) {
            showError(isFa("فرمت ساعت استراحت نامعتبر است (مثال: 12:30).", "Invalid break time format (e.g. 12:30)."))
            return
        }
        if (breakStartMin != null && breakEndMin != null && breakStartMin == breakEndMin) {
            showError(isFa("زمان شروع و پایان استراحت نمی‌تواند یکی باشد.", "Break start and end time cannot be equal."))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                if (editingSessionId == null) {
                    repository.addManualSession(
                        employee = emp,
                        date = date,
                        entryMinuteOfDay = entryMin,
                        exitMinuteOfDay = exitMin,
                        breakMinutes = breakMin,
                        notes = notes,
                        breakStartMinuteOfDay = breakStartMin,
                        breakEndMinuteOfDay = breakEndMin
                    )
                } else {
                    repository.updateManualSession(
                        employee = emp,
                        sessionId = editingSessionId,
                        date = date,
                        entryMinuteOfDay = entryMin,
                        exitMinuteOfDay = exitMin,
                        breakMinutes = breakMin,
                        notes = notes,
                        breakStartMinuteOfDay = breakStartMin,
                        breakEndMinuteOfDay = breakEndMin
                    )
                }
            }
            res.onSuccess {
                _state.update { it.copy(attendanceSaveVersion = it.attendanceSaveVersion + 1) }
                if (editingSessionId == null) {
                    showMessage(isFa("شیفت کاری ثبت شد.", "Work session saved."))
                } else {
                    showMessage(isFa("تغییرات شیفت ذخیره شد.", "Work session updated."))
                }
            }.onFailure { showError(it.message) }
        }
    }

    fun archiveSession(session: WorkSessionEntity) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { repository.archiveSession(session) }
            }.onSuccess {
                showMessage(isFa("شیفت بایگانی شد.", "Session archived."))
            }.onFailure { showError(it.message) }
        }
    }

    fun recalculatePayroll(finalize: Boolean = false, overrideReason: String? = null) {
        val emp = _state.value.employee ?: return
        val y = _state.value.selectedJalaliYear
        val m = _state.value.selectedJalaliMonth
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.computeAndSavePayroll(emp, y, m, SimpleDate.today(), finalize, overrideReason)
            }
            res.onSuccess { calc ->
                _state.update { it.copy(latestPayrollResult = calc) }
                if (finalize) {
                    showMessage(isFa("فیش حقوقی نهایی و نسخه اسنپ‌شات ذخیره شد.", "Payroll finalized & snapshot saved."))
                }
            }.onFailure { if (finalize) showError(it.message) }
        }
    }

    fun addLeave(date: SimpleDate, type: LeaveType, isPaid: Boolean, durationMinutes: Int, reason: String) {
        val emp = _state.value.employee ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveLeave(
                    LeaveEntity(
                        id = Formatters.newId(),
                        employeeId = emp.id,
                        dateIso = date.toIsoString(),
                        leaveType = type,
                        isPaid = isPaid,
                        durationMinutes = durationMinutes.coerceAtLeast(0),
                        reason = reason,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("مرخصی ثبت شد.", "Leave recorded."))
        }
    }

    fun addAbsence(date: SimpleDate, isFullDay: Boolean, durationMinutes: Int, reason: String, approved: Boolean) {
        val emp = _state.value.employee ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveAbsence(
                    AbsenceEntity(
                        id = Formatters.newId(),
                        employeeId = emp.id,
                        dateIso = date.toIsoString(),
                        isFullDay = isFullDay,
                        durationMinutes = durationMinutes.coerceAtLeast(0),
                        reason = reason,
                        isApproved = approved,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("غیبت ثبت شد.", "Absence recorded."))
        }
    }

    fun addMission(date: SimpleDate, startText: String, endText: String, location: String, allowance: Long, desc: String) {
        val emp = _state.value.employee ?: return
        val sMin = Formatters.parseTimeToMinutes(startText)
        val eMin = Formatters.parseTimeToMinutes(endText)
        if (sMin == null || eMin == null) {
            showError(isFa("فرمت ساعت نامعتبر است.", "Invalid time format."))
            return
        }
        val crosses = eMin < sMin
        val dur = if (crosses) (1440 - sMin + eMin) else (eMin - sMin)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveMission(
                    MissionEntity(
                        id = Formatters.newId(),
                        employeeId = emp.id,
                        dateIso = date.toIsoString(),
                        startMinuteOfDay = sMin,
                        endMinuteOfDay = eMin,
                        crossesMidnight = crosses,
                        durationMinutes = dur,
                        location = location,
                        description = desc,
                        allowanceMinorUnits = allowance,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("مأموریت ثبت شد.", "Mission saved."))
        }
    }

    fun addHoliday(date: SimpleDate, title: String, category: HolidayCategory, countsAsPaidOff: Boolean) {
        val comp = _state.value.company ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveHoliday(
                    HolidayEntity(
                        id = Formatters.newId(),
                        companyId = comp.id,
                        dateIso = date.toIsoString(),
                        title = title,
                        category = category,
                        countsAsPaidDayOff = countsAsPaidOff
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("تعطیلی ثبت شد.", "Holiday saved."))
        }
    }

    fun addLoan(title: String, principal: Long, installments: Int, monthlyInstallment: Long) {
        val emp = _state.value.employee ?: return
        val now = System.currentTimeMillis()
        val j = JalaliCalendarEngine.todayJalali()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveLoan(
                    LoanEntity(
                        id = Formatters.newId(),
                        employeeId = emp.id,
                        title = title,
                        principalMinorUnits = principal,
                        totalInstallments = installments.coerceAtLeast(1),
                        monthlyInstallmentMinorUnits = monthlyInstallment,
                        remainingBalanceMinorUnits = principal,
                        startJalaliYear = j.year,
                        startJalaliMonth = j.month,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("وام جدید ثبت شد.", "Loan saved."))
        }
    }

    fun recordLoanPayment(loan: LoanEntity) {
        viewModelScope.launch {
            val payAmt = minOf(loan.monthlyInstallmentMinorUnits, loan.remainingBalanceMinorUnits).coerceAtLeast(0L)
            if (payAmt <= 0L) return@launch
            val newRemaining = (loan.remainingBalanceMinorUnits - payAmt).coerceAtLeast(0L)
            val newPaidCount = (loan.paidInstallments + 1).coerceAtMost(loan.totalInstallments)
            val settled = newRemaining == 0L || newPaidCount >= loan.totalInstallments
            val historyArr = runCatching { org.json.JSONArray(loan.paymentHistoryJson) }.getOrElse { org.json.JSONArray() }
            historyArr.put(org.json.JSONObject().apply {
                put("amountMinorUnits", payAmt)
                put("dateIso", SimpleDate.today().toIsoString())
                put("jalaliDate", JalaliCalendarEngine.todayJalali().formatSlash(false))
                put("installmentNumber", newPaidCount)
            })
            val updated = loan.copy(
                paidInstallments = newPaidCount,
                remainingBalanceMinorUnits = newRemaining,
                isSettled = settled,
                paymentHistoryJson = historyArr.toString(),
                updatedAtEpochMillis = System.currentTimeMillis()
            )
            withContext(Dispatchers.IO) { repository.saveLoan(updated) }
            recalculatePayroll()
            showMessage(isFa("قسط وام با موفقیت ثبت شد.", "Loan installment recorded."))
        }
    }

    fun addAdvance(title: String, amount: Long) {
        val emp = _state.value.employee ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveAdvance(
                    AdvanceEntity(
                        id = Formatters.newId(),
                        employeeId = emp.id,
                        title = title,
                        amountMinorUnits = amount,
                        dateIso = SimpleDate.today().toIsoString(),
                        targetJalaliYear = _state.value.selectedJalaliYear,
                        targetJalaliMonth = _state.value.selectedJalaliMonth,
                        createdAtEpochMillis = System.currentTimeMillis()
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("مساعده ثبت شد.", "Advance saved."))
        }
    }

    fun saveSchedule(schedule: WorkScheduleEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.saveSchedule(schedule) }
            recalculatePayroll()
            showMessage(isFa("برنامه کاری ذخیره شد.", "Work schedule saved."))
        }
    }

    fun savePayrollConfig(config: PayrollConfigurationEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.savePayrollConfig(config) }
            recalculatePayroll()
            showMessage(isFa("تنظیمات حقوق ذخیره شد.", "Payroll rules saved."))
        }
    }

    fun updateSettings(context: Context, transform: (ApplicationSettingsEntity) -> ApplicationSettingsEntity) {
        val updated = transform(_state.value.settings)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.saveSettings(updated) }
            if (updated.notificationsEnabled) {
                updated.clockInReminderMinuteOfDay?.let {
                    NotificationHelper.scheduleDailyReminder(
                        context, 101, it,
                        isFa("یادآور شروع کار", "Clock-In Reminder"),
                        isFa("فراموش نکنید شروع کار امروز را ثبت کنید.", "Don't forget to clock in today.")
                    )
                }
                updated.clockOutReminderMinuteOfDay?.let {
                    NotificationHelper.scheduleDailyReminder(
                        context, 102, it,
                        isFa("یادآور پایان کار", "Clock-Out Reminder"),
                        isFa("پایان شیفت کاری خود را بررسی و ثبت کنید.", "Remember to check and clock out.")
                    )
                }
            } else {
                NotificationHelper.cancelReminder(context, 101)
                NotificationHelper.cancelReminder(context, 102)
            }
        }
    }

    fun updateProfile(
        empName: String,
        empNumber: String,
        position: String,
        companyName: String,
        nationalId: String? = null,
        insuranceNumber: String? = null,
        birthDateJalali: String? = null,
        bankAccountNumber: String? = null
    ) {
        val emp = _state.value.employee ?: return
        val comp = _state.value.company ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveCompany(comp.copy(name = companyName))
                repository.saveEmployee(
                    emp.copy(
                        fullName = empName,
                        employeeNumber = empNumber,
                        position = position,
                        nationalId = nationalId?.takeIf { it.isNotBlank() },
                        insuranceNumber = insuranceNumber?.takeIf { it.isNotBlank() },
                        birthDateJalali = birthDateJalali?.takeIf { it.isNotBlank() },
                        bankAccountNumber = bankAccountNumber?.takeIf { it.isNotBlank() }
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("مشخصات ذخیره شد.", "Profile updated."))
        }
    }

    fun updateTaxTableConfig(
        brackets: List<com.example.domain.engine.TaxBracket>,
        exemptionNum: Int,
        exemptionDen: Int
    ) {
        val cfg = _state.value.payrollConfigs.firstOrNull() ?: return
        val errors = com.example.domain.engine.PayrollEngine.validateTaxBrackets(brackets)
        if (errors.isNotEmpty()) {
            showError(errors.first())
            return
        }
        val json = com.example.domain.engine.PayrollEngine.serializeTaxBrackets(brackets)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.savePayrollConfig(
                    cfg.copy(
                        taxBracketsJson = json,
                        insuranceTaxExemptionNumerator = exemptionNum.coerceIn(0, exemptionDen.coerceAtLeast(1)),
                        insuranceTaxExemptionDenominator = exemptionDen.coerceAtLeast(1),
                        updatedAtEpochMillis = System.currentTimeMillis()
                    )
                )
            }
            recalculatePayroll()
            showMessage(isFa("جدول مالیاتی به‌روزرسانی شد.", "Tax table updated."))
        }
    }

    // Excel export & import
    fun buildMonthlyTimesheetExcelBytes(): ByteArray {
        val s = _state.value
        val isFa = s.settings.languageCode == "fa"
        val headers = if (isFa) {
            listOf("تاریخ شمسی", "روز", "وضعیت", "ورود", "خروج", "خالص (دقیقه)", "شب‌کاری (دقیقه)", "یادداشت")
        } else {
            listOf("Jalali Date", "Weekday", "Status", "Entry", "Exit", "Net Min", "Night Min", "Notes")
        }
        val rows = s.monthDays.map { d ->
            val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, s.schedules.firstOrNull())
            val date = SimpleDate.parseIso(d.day.dateIso)
            listOf(
                d.day.jalaliDateText,
                date?.let { JalaliCalendarEngine.weekdayName(it, isFa) } ?: "",
                d.day.status.name,
                bd.earliestEntryMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, false) } ?: "",
                bd.latestExitMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, false) } ?: "",
                bd.netWorkMinutes.toString(),
                bd.nightWorkMinutes.toString(),
                d.day.notes
            )
        }
        val calc = s.latestPayrollResult?.entity
        val payrollSheet = ExcelSheetData(
            name = if (isFa) "خلاصه حقوق" else "Payroll Summary",
            headers = listOf(if (isFa) "آیتم" else "Item", if (isFa) "مبلغ (ریال)" else "Amount (IRR)"),
            rows = if (calc != null) {
                listOf(
                    listOf(if (isFa) "حقوق پایه" else "Base Salary", calc.basePayMinorUnits.toString()),
                    listOf(if (isFa) "مزایا" else "Allowances", calc.allowancesTotalMinorUnits.toString()),
                    listOf(if (isFa) "اضافه‌کاری" else "Overtime", calc.overtimePayMinorUnits.toString()),
                    listOf(if (isFa) "شب‌کاری" else "Night Premium", calc.nightPremiumMinorUnits.toString()),
                    listOf(if (isFa) "ناخالص" else "Gross", calc.grossSalaryMinorUnits.toString()),
                    listOf(if (isFa) "بیمه سهم کارمند" else "Employee Insurance", calc.employeeInsuranceMinorUnits.toString()),
                    listOf(if (isFa) "مالیات" else "Income Tax", calc.incomeTaxMinorUnits.toString()),
                    listOf(if (isFa) "خالص پرداختی" else "Net Payable", calc.netSalaryMinorUnits.toString())
                )
            } else emptyList()
        )
        val taxSheet = s.latestPayrollResult?.taxTable?.let { tt ->
            val headersTax = listOf("کد", "کارمند", "حقوق و مزایا", "معافیت ${tt.insuranceExemptionNumerator}/${tt.insuranceExemptionDenominator}", "مشمول مالیات") +
                tt.brackets.map { b ->
                    val capStr = b.upToMinorUnits?.toString() ?: "∞"
                    "${b.fromMinorUnits}..$capStr (${b.rateBps / 100}%)"
                } + listOf("جمع مالیات")
            val rowTax = listOf(
                tt.employeeCode,
                tt.employeeName,
                tt.grossTaxableEarningsMinorUnits.toString(),
                tt.insuranceExemptionMinorUnits.toString(),
                tt.taxableIncomeAfterExemptionMinorUnits.toString()
            ) + tt.brackets.map { it.taxAmountMinorUnits.toString() } + listOf(tt.totalTaxMinorUnits.toString())
            ExcelSheetData(name = if (isFa) "جدول مالیاتی" else "Tax Table", headers = headersTax, rows = listOf(rowTax))
        }
        val allSheets = mutableListOf(
            ExcelSheetData(name = if (isFa) "تایم‌شیت ماهانه" else "Monthly Timesheet", headers = headers, rows = rows),
            payrollSheet
        )
        if (taxSheet != null) allSheets.add(taxSheet)
        return ExcelEngine.writeXlsx(sheets = allSheets, rtl = isFa)
    }

    fun buildMonthlyTimesheetCsvBytes(): ByteArray {
        val s = _state.value
        val isFa = s.settings.languageCode == "fa"
        val headers = if (isFa) {
            listOf("تاریخ شمسی", "روز", "وضعیت", "ورود", "خروج", "خالص (دقیقه)", "شب‌کاری (دقیقه)", "یادداشت")
        } else {
            listOf("Jalali Date", "Weekday", "Status", "Entry", "Exit", "Net Min", "Night Min", "Notes")
        }
        val rows = s.monthDays.map { d ->
            val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, s.schedules.firstOrNull())
            val date = SimpleDate.parseIso(d.day.dateIso)
            listOf(
                d.day.jalaliDateText,
                date?.let { JalaliCalendarEngine.weekdayName(it, isFa) } ?: "",
                d.day.status.name,
                bd.earliestEntryMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, false) } ?: "",
                bd.latestExitMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, false) } ?: "",
                bd.netWorkMinutes.toString(),
                bd.nightWorkMinutes.toString(),
                d.day.notes
            )
        }
        return ExcelEngine.writeCsvUtf8Bom(
            ExcelSheetData(
                name = if (isFa) "تایم‌شیت ماهانه" else "Monthly Timesheet",
                headers = headers,
                rows = rows
            )
        )
    }

    fun previewExcelImport(context: Context, uri: Uri, fallbackName: String) {
        viewModelScope.launch {
            runCatching {
                val empId = _state.value.employee?.id
                val displayName = resolveSafDisplayName(context, uri) ?: fallbackName
                withContext(Dispatchers.IO) {
                    val existing = if (empId != null) {
                        repository.getExistingAttendanceDatesIso(empId)
                    } else {
                        _state.value.monthDays.map { it.day.dateIso }.toSet()
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ExcelEngine.parseImportFile(displayName, stream, existing)
                    } ?: throw IllegalStateException("Unable to open file.")
                }
            }.onSuccess { preview ->
                _state.update { it.copy(excelPreview = preview) }
            }.onFailure { showError(it.message) }
        }
    }

    private fun resolveSafDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun dismissExcelPreview() = _state.update { it.copy(excelPreview = null) }

    fun confirmExcelImport(mode: ImportConflictMode) {
        val emp = _state.value.employee ?: return
        val preview = _state.value.excelPreview ?: return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                repository.applyExcelImport(emp, preview.rows, mode)
            }
            _state.update { it.copy(excelPreview = null) }
            recalculatePayroll()
            showMessage(isFa("$count رکورد با موفقیت وارد شد.", "$count rows imported successfully."))
        }
    }

    // PDF generation matching user's Salary Slip layout
    fun buildSalarySlipPdf(context: Context, format: PdfPageFormat): ByteArray {
        val s = _state.value
        val isFa = s.settings.languageCode == "fa"
        val p = s.settings.usePersianDigits
        val cur = s.settings.currencyCode
        val res = s.latestPayrollResult
        val calc = res?.entity
        val dec = res?.decree
        val emp = s.employee
        val statusLabel = when (calc?.status) {
            PayrollStatus.FINALIZED -> if (isFa) "قطعی" else "Finalized"
            else -> if (isFa) "موقت / تخمینی" else "Provisional"
        }
        val money: (Long) -> String = { Formatters.formatMoney(it, cur, isFa, p) }
        val hrs: (Int) -> String = { Formatters.formatSecondsAsHms(it * 60L, p) }

        val decreeRows = if (dec != null) listOf(
            listOf("پایه حقوق روزانه", money(dec.dailyBaseSalaryMinorUnits)),
            listOf("پایه حقوق ماهانه", money(dec.monthlyBaseSalaryMinorUnits)),
            listOf("حق بن و مسکن", money(dec.foodAndHousingMinorUnits)),
            listOf("حق تاهل", money(dec.marriageAllowanceMinorUnits)),
            listOf("حق فرزند", money(dec.childAllowanceMinorUnits)),
            listOf("پایه سنوات ماهانه", money(dec.seniorityMonthlyMinorUnits)),
            listOf("فوق‌العاده مسئولیت", money(dec.responsibilityAllowanceMinorUnits)),
            listOf("مبلغ اضافه کار (ساعتی)", money(dec.hourlyOvertimeRateMinorUnits)),
            listOf("مبلغ تعطیل کاری (ساعتی)", money(dec.hourlyHolidayRateMinorUnits)),
            listOf("مبلغ حق ماموریت (ساعتی)", money(dec.hourlyMissionRateMinorUnits)),
            listOf("جمع دریافتی حکم", money(dec.totalDecreeMonthlyMinorUnits))
        ) else emptyList()

        val hoursRows = if (calc != null && dec != null) listOf(
            listOf("کار کرد موثر", Formatters.formatNumber(dec.effectiveWorkedDays.toLong(), p) + " روز"),
            listOf("ساعت کارکرد", hrs(calc.actualWorkMinutes)),
            listOf("اضافه کار", hrs(calc.overtimeMinutes)),
            listOf("تعطیل کاری", hrs(calc.officialHolidayWorkMinutes + calc.companyHolidayWorkMinutes)),
            listOf("ماموریت", hrs(calc.missionMinutes)),
            listOf("کسر کار", hrs(calc.undertimeMinutes)),
            listOf("ساعت مرخصی", hrs(calc.paidLeaveMinutes + calc.unpaidLeaveMinutes)),
            listOf("جمع ساعات کارکرد", hrs(calc.actualWorkMinutes))
        ) else emptyList()

        val earningsRows = if (calc != null && dec != null) listOf(
            listOf("حقوق روزانه", money(dec.dailyEffectivePayMinorUnits)),
            listOf("حقوق ماه", money(dec.totalDecreeMonthlyMinorUnits)),
            listOf("اضافه کار", money(calc.overtimePayMinorUnits)),
            listOf("شب کاری", money(calc.nightPremiumMinorUnits)),
            listOf("جمعه کاری", money(calc.fridayPremiumMinorUnits)),
            listOf("تعطیل کاری", money(calc.holidayPremiumMinorUnits)),
            listOf("ماموریت", money(calc.missionAllowanceMinorUnits)),
            listOf("کسر کار", money(-calc.absenceUndertimeDeductionMinorUnits)),
            listOf("جمع درآمد", money(calc.grossSalaryMinorUnits))
        ) else emptyList()

        val dedRows = if (calc != null) listOf(
            listOf("بیمه تامین اجتماعی", money(calc.employeeInsuranceMinorUnits)),
            listOf("مالیات", money(calc.incomeTaxMinorUnits)),
            listOf("قسط وام", money(calc.loanDeductionMinorUnits)),
            listOf("سایر کسورات", money(calc.customDeductionsMinorUnits)),
            listOf("مساعده", money(calc.advanceDeductionMinorUnits)),
            listOf("جمع کسورات", money(calc.totalDeductionsMinorUnits))
        ) else emptyList()

        val net = calc?.netSalaryMinorUnits ?: 0L
        val netWords = com.example.core.common.NumberToPersianWords.convert(
            if (cur == "IRT") net / 10L else net,
            if (cur == "IRT") "تومان" else "ریال"
        )

        val empHeader = buildString {
            append("نام و نام خانوادگی: ${emp?.fullName.orEmpty()}  |  سمت: ${emp?.position.orEmpty()}")
            if (!emp?.nationalId.isNullOrBlank()) append("  |  کدملی: ${emp?.nationalId}")
            if (!emp?.insuranceNumber.isNullOrBlank()) append("  |  شماره بیمه: ${emp?.insuranceNumber}")
            if (!emp?.birthDateJalali.isNullOrBlank()) append("  |  تولد: ${emp?.birthDateJalali}")
            if (!emp?.bankAccountNumber.isNullOrBlank()) append("  |  حساب: ${emp?.bankAccountNumber}")
        }

        return PdfReportEngine.generateReportPdf(
            context = context,
            reportTitle = if (isFa) "فیش حقوقی — وقت و حقوق من پرو" else "Salary Slip — My Time & Salary Pro",
            companyName = s.company?.name.orEmpty(),
            employeeInfo = empHeader,
            periodLabel = "${JalaliCalendarEngine.persianMonthName(s.selectedJalaliMonth)} ${Formatters.formatDigits(s.selectedJalaliYear.toString(), p)}",
            statusBadge = statusLabel,
            sections = listOf(
                PdfTableSection("حکم", listOf("آیتم", "مبلغ"), decreeRows, listOf(1.4f, 1.2f)),
                PdfTableSection("ساعات کارکرد", listOf("آیتم", "مقدار"), hoursRows, listOf(1.4f, 1.2f)),
                PdfTableSection("حقوق و مزایا", listOf("آیتم", "مبلغ"), earningsRows, listOf(1.4f, 1.2f)),
                PdfTableSection("کسورات", listOf("آیتم", "مبلغ"), dedRows, listOf(1.4f, 1.2f)),
                PdfTableSection(
                    "خالص پرداختی",
                    listOf("مبلغ عددی", "به حروف"),
                    listOf(listOf(money(net), netWords)),
                    listOf(1f, 2f)
                )
            ),
            format = format,
            rtl = isFa
        )
    }

    fun buildMonthlyTimesheetPdf(context: Context, format: PdfPageFormat): ByteArray {
        val s = _state.value
        val isFa = s.settings.languageCode == "fa"
        val p = s.settings.usePersianDigits
        val rows = s.monthDays.map { d ->
            val bd = AttendanceCalculator.calculateDay(d.sessions, d.breaks, s.schedules.firstOrNull())
            val date = SimpleDate.parseIso(d.day.dateIso)
            listOf(
                Formatters.formatDigits(d.day.jalaliDateText, p),
                date?.let { JalaliCalendarEngine.weekdayName(it, isFa) } ?: "",
                bd.earliestEntryMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, p) } ?: "-",
                bd.latestExitMinute?.let { Formatters.formatMinuteOfDay(it, s.settings.use24HourTime, p) } ?: "-",
                Formatters.formatMinutesAsHm(bd.netWorkMinutes, p),
                Formatters.formatMinutesAsHm(bd.nightWorkMinutes, p),
                d.day.notes
            )
        }
        return PdfReportEngine.generateReportPdf(
            context = context,
            reportTitle = if (isFa) "گزارش تایم‌شیت ماهانه" else "Monthly Timesheet Report",
            companyName = s.company?.name.orEmpty(),
            employeeInfo = "${s.employee?.fullName.orEmpty()} (${s.employee?.employeeNumber.orEmpty()})",
            periodLabel = "${JalaliCalendarEngine.persianMonthName(s.selectedJalaliMonth)} ${Formatters.formatDigits(s.selectedJalaliYear.toString(), p)}",
            statusBadge = null,
            sections = listOf(
                PdfTableSection(
                    title = if (isFa) "کارکرد روزانه" else "Daily Attendance Log",
                    headers = if (isFa) listOf("تاریخ", "روز", "ورود", "خروج", "کارکرد", "شب‌کاری", "یادداشت")
                    else listOf("Date", "Day", "In", "Out", "Net", "Night", "Notes"),
                    rows = rows,
                    colWeights = listOf(1.1f, 0.9f, 0.8f, 0.8f, 0.8f, 0.8f, 1.3f)
                )
            ),
            format = format,
            rtl = isFa
        )
    }

    // Backup & Restore
    fun createBackup(password: String?) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { backupRepository.createBackupFile(password?.takeIf { it.isNotBlank() }) }
            }.onSuccess { file ->
                _state.update { it.copy(backupHistory = backupRepository.listBackupHistory()) }
                showMessage(isFa("نسخه پشتیبان ذخیره شد: ${file.name}", "Backup created: ${file.name}"))
            }.onFailure { showError(it.message) }
        }
    }

    fun previewBackupFile(context: Context, uri: Uri, password: String?) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                        ?: throw IllegalStateException("Cannot read backup file.")
                    backupRepository.previewBackup(content, password)
                }
            }.onSuccess { preview ->
                _state.update { it.copy(backupPreview = preview) }
            }.onFailure { showError(it.message) }
        }
    }

    fun previewLocalBackup(path: String, password: String?) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val content = java.io.File(path).readText(Charsets.UTF_8)
                    backupRepository.previewBackup(content, password)
                }
            }.onSuccess { preview ->
                _state.update { it.copy(backupPreview = preview) }
            }.onFailure { showError(it.message) }
        }
    }

    fun dismissBackupPreview() = _state.update { it.copy(backupPreview = null) }

    fun confirmRestoreBackup() {
        val preview = _state.value.backupPreview ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { backupRepository.restoreFromVerifiedPreview(preview) }
            }.onSuccess {
                _state.update { it.copy(backupPreview = null, backupHistory = backupRepository.listBackupHistory()) }
                recalculatePayroll()
                showMessage(isFa("بازیابی با موفقیت انجام شد (پشتیبان ایمنی قبل از بازیابی ذخیره شد).", "Restore succeeded (pre-restore safety backup saved)."))
            }.onFailure { showError(it.message) }
        }
    }

    private fun isFa(fa: String, en: String): String =
        if (_state.value.settings.languageCode == "fa") fa else en

    private fun showMessage(msg: String) = _state.update { it.copy(message = msg, errorMessage = null) }
    private fun showError(err: String?) = _state.update { it.copy(errorMessage = err ?: "Unexpected error") }

    class Factory(
        private val repository: AppRepository,
        private val backupRepository: BackupRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, backupRepository) as T
        }
    }
}
