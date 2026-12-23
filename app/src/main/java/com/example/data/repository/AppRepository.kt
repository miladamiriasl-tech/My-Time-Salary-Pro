package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.calendar.IranOfficialHolidays
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.MyTimeSalaryDatabase
import com.example.core.database.dao.AttendanceDayWithSessions
import com.example.core.database.entity.*
import com.example.core.export.ImportConflictMode
import com.example.core.export.ImportedAttendanceRow
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.PayrollComputationResult
import com.example.domain.engine.PayrollEngine
import com.example.domain.engine.PayrollInput
import kotlinx.coroutines.flow.Flow

data class ActiveProfile(
    val company: CompanyEntity,
    val employee: EmployeeEntity,
    val settings: ApplicationSettingsEntity
)

class AppRepository(val db: MyTimeSalaryDatabase) {

    suspend fun ensureInitialized(): ActiveProfile {
        val now = System.currentTimeMillis()
        var settings = db.settingsAuditDao().getSettings()
        var company = settings?.activeCompanyId?.let { db.organizationDao().getCompanyById(it) }
            ?: db.organizationDao().getAllCompaniesRaw().firstOrNull { !it.isArchived }
        var employee = settings?.activeEmployeeId?.let { db.organizationDao().getEmployeeById(it) }
            ?: db.organizationDao().getPrimaryEmployee()

        if (company == null) {
            company = CompanyEntity(
                id = "company_default",
                name = "شرکت من",
                defaultCurrency = "IRR",
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            db.organizationDao().upsertCompany(company)
        }

        if (employee == null) {
            val todayIso = SimpleDate.today().toIsoString()
            employee = EmployeeEntity(
                id = "employee_default",
                companyId = company.id,
                fullName = "کاربر اصلی",
                employeeNumber = "1001",
                position = "کارشناس",
                employmentStartDateIso = todayIso,
                isPrimaryProfile = true,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            db.organizationDao().upsertEmployee(employee)
        }

        val effectiveSchedule = db.scheduleDao().getEffectiveScheduleForDate(company.id, SimpleDate.today().toIsoString())
        if (effectiveSchedule == null) {
            val defaultSched = WorkScheduleEntity(
                id = "schedule_default",
                companyId = company.id,
                name = "برنامه کاری استاندارد (قابل ویرایش)",
                effectiveFromIso = "2020-01-01",
                workingDaysBitmask = 0b0111111, // Sat..Thu (bits 0..5)
                fridayIsWorkingDay = false,
                defaultStartMinuteOfDay = 7 * 60 + 30,
                defaultEndMinuteOfDay = 16 * 60,
                defaultRequiredDailyMinutes = 440,
                thursdayEndMinuteOfDay = 12 * 60,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            db.scheduleDao().upsertSchedule(defaultSched)
            db.organizationDao().upsertEmployee(employee.copy(activeWorkScheduleId = defaultSched.id))
        }

        val effectivePayrollCfg = db.payrollDao().getEffectiveConfig(employee.id, SimpleDate.today().toIsoString())
        if (effectivePayrollCfg == null) {
            // Starts with 0 base salary so we never display fictitious earnings
            val defaultCfg = PayrollConfigurationEntity(
                id = "payroll_cfg_default",
                employeeId = employee.id,
                companyId = company.id,
                name = "تنظیمات پیش‌فرض حقوق (قابل ویرایش)",
                effectiveFromIso = "2020-01-01",
                salaryBasis = SalaryBasis.MONTHLY,
                baseSalaryMinorUnits = 0L,
                housingAllowanceMinorUnits = 0L,
                foodAllowanceMinorUnits = 0L,
                standardMonthlyDivisorMinutes = 13200,
                standardDailyMinutes = 440,
                dailyOvertimeThresholdMinutes = 440,
                overtimeMultiplierBps = 14000,
                overtimeMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
                nightStartMinuteOfDay = 22 * 60,
                nightEndMinuteOfDay = 6 * 60,
                nightMultiplierBps = 3500,
                nightMultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
                fridayMultiplierBps = 4000,
                fridayMultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
                officialHolidayMultiplierBps = 14000,
                officialHolidayMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
                companyHolidayMultiplierBps = 10000,
                companyHolidayMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
                employeeInsuranceRateBps = 700,
                employerInsuranceRateBps = 2300,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            db.payrollDao().upsertConfig(defaultCfg)
        }

        if (settings == null) {
            settings = ApplicationSettingsEntity(
                activeEmployeeId = employee.id,
                activeCompanyId = company.id,
                updatedAtEpochMillis = now
            )
            db.settingsAuditDao().upsertSettings(settings)
        } else if (settings.activeEmployeeId == null || settings.activeCompanyId == null) {
            settings = settings.copy(
                activeEmployeeId = employee.id,
                activeCompanyId = company.id,
                updatedAtEpochMillis = now
            )
            db.settingsAuditDao().upsertSettings(settings)
        }

        // Seed Iran official public holidays (1404-1406) without overwriting existing user entries
        val existingDates = db.operationsDao().getAllHolidaysRaw()
            .filter { it.companyId == company.id || it.companyId == null }
            .map { it.dateIso }
            .toSet()
        val missingHolidays = IranOfficialHolidays.defaultSeedHolidays(company.id)
            .filter { it.dateIso !in existingDates }
        if (missingHolidays.isNotEmpty()) {
            db.operationsDao().upsertHolidays(missingHolidays)
        }

        return ActiveProfile(company, employee, settings)
    }

    suspend fun ensureIranHolidaysForYear(companyId: String?, jalaliYear: Int) {
        val existingDates = db.operationsDao().getAllHolidaysRaw()
            .filter { it.companyId == companyId || it.companyId == null }
            .map { it.dateIso }
            .toSet()
        val missing = IranOfficialHolidays.holidaysForYear(jalaliYear, companyId)
            .filter { it.dateIso !in existingDates }
        if (missing.isNotEmpty()) {
            db.operationsDao().upsertHolidays(missing)
        }
    }

    fun observeSettings(): Flow<ApplicationSettingsEntity?> = db.settingsAuditDao().observeSettings()
    fun observeEmployees(): Flow<List<EmployeeEntity>> = db.organizationDao().observeEmployees()
    fun observeCompanies(): Flow<List<CompanyEntity>> = db.organizationDao().observeCompanies()
    fun observeOpenSessions(employeeId: String): Flow<List<WorkSessionEntity>> = db.attendanceDao().observeOpenSessions(employeeId)
    fun observeOpenBreaks(): Flow<List<BreakEntity>> = db.attendanceDao().observeOpenBreaks()
    fun observeRecentDays(employeeId: String, limit: Int = 10): Flow<List<AttendanceDayWithSessions>> = db.attendanceDao().observeRecentDays(employeeId, limit)
    fun observeDaysInRange(employeeId: String, startIso: String, endIso: String): Flow<List<AttendanceDayWithSessions>> =
        db.attendanceDao().observeDaysInRange(employeeId, startIso, endIso)
    fun observeSchedules(companyId: String): Flow<List<WorkScheduleEntity>> = db.scheduleDao().observeSchedules(companyId)
    fun observeLeaves(employeeId: String): Flow<List<LeaveEntity>> = db.operationsDao().observeAllLeaves(employeeId)
    fun observeAbsences(employeeId: String): Flow<List<AbsenceEntity>> = db.operationsDao().observeAllAbsences(employeeId)
    fun observeMissions(employeeId: String): Flow<List<MissionEntity>> = db.operationsDao().observeAllMissions(employeeId)
    fun observeHolidays(companyId: String?): Flow<List<HolidayEntity>> = db.operationsDao().observeAllHolidays(companyId)
    fun observePayroll(employeeId: String, year: Int, month: Int): Flow<PayrollCalculationEntity?> = db.payrollDao().observePayroll(employeeId, year, month)
    fun observeAllPayrolls(employeeId: String): Flow<List<PayrollCalculationEntity>> = db.payrollDao().observeAllPayrolls(employeeId)
    fun observePayrollConfigs(employeeId: String): Flow<List<PayrollConfigurationEntity>> = db.payrollDao().observeConfigs(employeeId)
    fun observeSnapshots(employeeId: String): Flow<List<PayrollSnapshotEntity>> = db.payrollDao().observeAllSnapshots(employeeId)
    fun observeLoans(employeeId: String): Flow<List<LoanEntity>> = db.payrollDao().observeLoans(employeeId)
    fun observeAdvances(employeeId: String): Flow<List<AdvanceEntity>> = db.payrollDao().observeAdvances(employeeId)
    fun observeAllowances(employeeId: String): Flow<List<AllowanceEntity>> = db.payrollDao().observeAllowances(employeeId)
    fun observeDeductions(employeeId: String): Flow<List<DeductionEntity>> = db.payrollDao().observeDeductions(employeeId)
    fun observeAuditLogs(): Flow<List<AuditLogEntity>> = db.settingsAuditDao().observeRecentAuditLogs()

    /** Atomic live clock-in preventing duplicate open sessions globally. */
    suspend fun clockIn(employee: EmployeeEntity, nowMs: Long = System.currentTimeMillis()): Result<WorkSessionEntity> = runCatching {
        db.withTransaction {
            val open = db.attendanceDao().getOpenSessions(employee.id)
            if (open.isNotEmpty()) {
                throw IllegalStateException("یک شیفت باز هم‌اکنون فعال است؛ ابتدا خروج ثبت کنید.")
            }
            val date = SimpleDate.fromEpochMillis(nowMs)
            val dateIso = date.toIsoString()
            val jalaliText = JalaliCalendarEngine.fromGregorian(date).formatSlash(false)
            val schedule = db.scheduleDao().getEffectiveScheduleForDate(employee.companyId, dateIso)
            val reqMin = AttendanceCalculator.requiredMinutesForDate(date, schedule)

            val existingDay = db.attendanceDao().getDayByDate(employee.id, dateIso)?.day
            val dayId = existingDay?.id ?: Formatters.newId()
            if (existingDay == null) {
                db.attendanceDao().insertDayOrReplace(
                    AttendanceDayEntity(
                        id = dayId,
                        employeeId = employee.id,
                        companyId = employee.companyId,
                        dateIso = dateIso,
                        jalaliDateText = jalaliText,
                        scheduleIdSnapshot = schedule?.id,
                        shiftIdSnapshot = null,
                        status = DayStatus.INCOMPLETE,
                        requiredWorkMinutes = reqMin,
                        createdAtEpochMillis = nowMs,
                        updatedAtEpochMillis = nowMs
                    )
                )
            } else {
                db.attendanceDao().upsertDay(existingDay.copy(status = DayStatus.INCOMPLETE, updatedAtEpochMillis = nowMs))
            }

            val session = WorkSessionEntity(
                id = Formatters.newId(),
                attendanceDayId = dayId,
                employeeId = employee.id,
                startEpochMillis = nowMs,
                endEpochMillis = null,
                crossesMidnight = false,
                isOpen = true,
                source = SessionSource.AUTO_LIVE_PUNCH,
                createdAtEpochMillis = nowMs,
                updatedAtEpochMillis = nowMs
            )
            db.attendanceDao().upsertSession(session)
            logAudit("WORK_SESSION", session.id, "CLOCK_IN", "Started at $nowMs")
            session
        }
    }

    private suspend fun com.example.core.database.dao.AttendanceDao.insertDayOrReplace(day: AttendanceDayEntity) = upsertDay(day)

    /** Atomic live clock-out closing any open break and updating crossesMidnight & DayStatus. */
    suspend fun clockOut(employee: EmployeeEntity, nowMs: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        db.withTransaction {
            val open = db.attendanceDao().getOpenSessions(employee.id)
            if (open.isEmpty()) {
                throw IllegalStateException("هیچ شیفت بازی برای ثبت خروج وجود ندارد.")
            }
            val session = open.first()
            val openBreak = db.attendanceDao().getOpenBreakForSession(session.id)
            if (openBreak != null) {
                db.attendanceDao().upsertBreak(openBreak.copy(endEpochMillis = nowMs, isOpen = false, updatedAtEpochMillis = nowMs))
            }
            val startDate = SimpleDate.fromEpochMillis(session.startEpochMillis)
            val endDate = SimpleDate.fromEpochMillis(nowMs)
            val crosses = startDate != endDate
            db.attendanceDao().upsertSession(
                session.copy(
                    endEpochMillis = nowMs.coerceAtLeast(session.startEpochMillis),
                    crossesMidnight = crosses,
                    isOpen = false,
                    updatedAtEpochMillis = nowMs
                )
            )
            val day = db.attendanceDao().getDayByDate(employee.id, startDate.toIsoString())?.day
            if (day != null) {
                db.attendanceDao().upsertDay(day.copy(status = DayStatus.PRESENT, updatedAtEpochMillis = nowMs))
            }
            logAudit("WORK_SESSION", session.id, "CLOCK_OUT", "Ended at $nowMs, crossesMidnight=$crosses")
        }
    }

    suspend fun startBreak(employee: EmployeeEntity, isPaid: Boolean = false, nowMs: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        db.withTransaction {
            val session = db.attendanceDao().getOpenSessions(employee.id).firstOrNull()
                ?: throw IllegalStateException("ابتدا شروع کار را ثبت کنید.")
            val existing = db.attendanceDao().getOpenBreakForSession(session.id)
            if (existing != null) throw IllegalStateException("استراحت باز هم‌اکنون فعال است.")
            val brk = BreakEntity(
                id = Formatters.newId(),
                workSessionId = session.id,
                attendanceDayId = session.attendanceDayId,
                startEpochMillis = nowMs,
                isPaidBreak = isPaid,
                isOpen = true,
                createdAtEpochMillis = nowMs,
                updatedAtEpochMillis = nowMs
            )
            db.attendanceDao().upsertBreak(brk)
            logAudit("BREAK", brk.id, "START_BREAK", "Started break")
        }
    }

    suspend fun endBreak(employee: EmployeeEntity, nowMs: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        db.withTransaction {
            val session = db.attendanceDao().getOpenSessions(employee.id).firstOrNull()
                ?: throw IllegalStateException("شیفت بازی یافت نشد.")
            val existing = db.attendanceDao().getOpenBreakForSession(session.id)
                ?: throw IllegalStateException("استراحت بازی وجود ندارد.")
            db.attendanceDao().upsertBreak(
                existing.copy(endEpochMillis = nowMs.coerceAtLeast(existing.startEpochMillis), isOpen = false, updatedAtEpochMillis = nowMs)
            )
            logAudit("BREAK", existing.id, "END_BREAK", "Ended break")
        }
    }

    /** Manual attendance entry supporting multiple sessions and overnight shifts. */
    suspend fun addManualSession(
        employee: EmployeeEntity,
        date: SimpleDate,
        entryMinuteOfDay: Int,
        exitMinuteOfDay: Int,
        breakMinutes: Int,
        notes: String,
        source: SessionSource = SessionSource.MANUAL_ENTRY
    ): Result<Unit> = runCatching {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val dateIso = date.toIsoString()
            val jalaliText = JalaliCalendarEngine.fromGregorian(date).formatSlash(false)
            val schedule = db.scheduleDao().getEffectiveScheduleForDate(employee.companyId, dateIso)
            val reqMin = AttendanceCalculator.requiredMinutesForDate(date, schedule)

            val existingDay = db.attendanceDao().getDayByDate(employee.id, dateIso)?.day
            val dayId = existingDay?.id ?: Formatters.newId()
            db.attendanceDao().upsertDay(
                existingDay?.copy(
                    status = DayStatus.PRESENT,
                    notes = if (notes.isNotBlank()) notes else existingDay.notes,
                    updatedAtEpochMillis = now
                ) ?: AttendanceDayEntity(
                    id = dayId,
                    employeeId = employee.id,
                    companyId = employee.companyId,
                    dateIso = dateIso,
                    jalaliDateText = jalaliText,
                    scheduleIdSnapshot = schedule?.id,
                    shiftIdSnapshot = null,
                    status = DayStatus.PRESENT,
                    requiredWorkMinutes = reqMin,
                    notes = notes,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now
                )
            )

            val crossesMidnight = exitMinuteOfDay < entryMinuteOfDay
            val startMs = SimpleDate.toEpochMillis(date, entryMinuteOfDay)
            val endDate = if (crossesMidnight) date.plusDays(1) else date
            val endMs = SimpleDate.toEpochMillis(endDate, exitMinuteOfDay)

            val session = WorkSessionEntity(
                id = Formatters.newId(),
                attendanceDayId = dayId,
                employeeId = employee.id,
                startEpochMillis = startMs,
                endEpochMillis = endMs,
                crossesMidnight = crossesMidnight,
                isOpen = false,
                source = source,
                notes = notes,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
            db.attendanceDao().upsertSession(session)

            if (breakMinutes > 0) {
                val brkEnd = (startMs + breakMinutes * 60_000L).coerceAtMost(endMs)
                db.attendanceDao().upsertBreak(
                    BreakEntity(
                        id = Formatters.newId(),
                        workSessionId = session.id,
                        attendanceDayId = dayId,
                        startEpochMillis = startMs,
                        endEpochMillis = brkEnd,
                        isPaidBreak = false,
                        isOpen = false,
                        notes = "Manual break",
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now
                    )
                )
            }
            logAudit("WORK_SESSION", session.id, "CREATE", "Manual session $dateIso $entryMinuteOfDay-$exitMinuteOfDay")
        }
    }

    suspend fun archiveSession(session: WorkSessionEntity) {
        db.withTransaction {
            db.attendanceDao().upsertSession(session.copy(isArchived = true, isOpen = false, updatedAtEpochMillis = System.currentTimeMillis()))
            logAudit("WORK_SESSION", session.id, "ARCHIVE", "Archived by user")
        }
    }

    suspend fun getExistingAttendanceDatesIso(employeeId: String): Set<String> =
        db.attendanceDao().getAllDaysRaw()
            .filter { it.employeeId == employeeId && !it.isArchived }
            .map { it.dateIso }
            .toSet()

    suspend fun applyExcelImport(
        employee: EmployeeEntity,
        rows: List<ImportedAttendanceRow>,
        conflictMode: ImportConflictMode
    ): Int {
        var applied = 0
        db.withTransaction {
            for (row in rows) {
                if (row.error != null) continue
                val date = SimpleDate.parseIso(row.dateIso) ?: continue
                val entryMin = Formatters.parseTimeToMinutes(row.entryTime) ?: continue
                val exitMin = Formatters.parseTimeToMinutes(row.exitTime) ?: continue
                val existing = db.attendanceDao().getDayByDate(employee.id, row.dateIso)

                if (existing != null) {
                    when (conflictMode) {
                        ImportConflictMode.SKIP -> continue
                        ImportConflictMode.REPLACE -> {
                            val ts = System.currentTimeMillis()
                            existing.sessions.forEach { s ->
                                db.attendanceDao().upsertSession(s.copy(isArchived = true, isOpen = false, updatedAtEpochMillis = ts))
                            }
                            existing.breaks.forEach { b ->
                                db.attendanceDao().upsertBreak(b.copy(isArchived = true, isOpen = false, updatedAtEpochMillis = ts))
                            }
                            addManualSession(employee, date, entryMin, exitMin, row.breakMinutes, row.notes, SessionSource.EXCEL_IMPORT)
                            applied++
                        }
                        ImportConflictMode.MERGE -> {
                            addManualSession(employee, date, entryMin, exitMin, row.breakMinutes, row.notes, SessionSource.EXCEL_IMPORT)
                            applied++
                        }
                    }
                } else {
                    addManualSession(employee, date, entryMin, exitMin, row.breakMinutes, row.notes, SessionSource.EXCEL_IMPORT)
                    applied++
                }
            }
            logAudit("IMPORT", employee.id, "IMPORT", "Imported $applied rows with mode $conflictMode")
        }
        return applied
    }

    suspend fun computeAndSavePayroll(
        employee: EmployeeEntity,
        jalaliYear: Int,
        jalaliMonth: Int,
        cutoffDate: SimpleDate = SimpleDate.today(),
        finalize: Boolean = false,
        overrideReason: String? = null
    ): Result<PayrollComputationResult> = runCatching {
        db.withTransaction {
            val bounds = JalaliCalendarEngine.monthBounds(jalaliYear, jalaliMonth)
            val startIso = bounds.startGregorian.toIsoString()
            val endIso = bounds.endGregorian.toIsoString()
            val effectiveLookupIso = if (endIso < cutoffDate.toIsoString()) endIso else cutoffDate.toIsoString()
            val config = db.payrollDao().getEffectiveConfig(employee.id, effectiveLookupIso)
                ?: db.payrollDao().getEffectiveConfig(employee.id, cutoffDate.toIsoString())
                ?: throw IllegalStateException("تنظیمات حقوق یافت نشد.")
            val schedule = db.scheduleDao().getEffectiveScheduleForDate(employee.companyId, endIso)
            val existing = db.payrollDao().getPayroll(employee.id, jalaliYear, jalaliMonth)

            val result = PayrollEngine.calculate(
                PayrollInput(
                    employeeId = employee.id,
                    companyId = employee.companyId,
                    employeeCode = employee.employeeNumber,
                    employeeName = employee.fullName,
                    jalaliYear = jalaliYear,
                    jalaliMonth = jalaliMonth,
                    cutoffDate = cutoffDate,
                    config = config,
                    schedule = schedule,
                    days = db.attendanceDao().getDaysInRange(employee.id, startIso, endIso),
                    leaves = db.operationsDao().getLeavesInRange(employee.id, startIso, endIso),
                    absences = db.operationsDao().getAbsencesInRange(employee.id, startIso, endIso),
                    missions = db.operationsDao().getMissionsInRange(employee.id, startIso, endIso),
                    holidays = db.operationsDao().getHolidaysInRange(employee.companyId, startIso, endIso),
                    activeLoans = db.payrollDao().getActiveLoans(employee.id),
                    monthAdvances = db.payrollDao().getAdvancesForMonth(employee.id, jalaliYear, jalaliMonth),
                    allowances = db.payrollDao().getAllowances(employee.id),
                    deductions = db.payrollDao().getDeductions(employee.id),
                    status = if (finalize) PayrollStatus.FINALIZED else PayrollStatus.PROVISIONAL,
                    existingId = existing?.id
                )
            )
            db.payrollDao().upsertPayrollCalculation(result.entity)

            if (finalize) {
                val version = db.payrollDao().getLatestSnapshotVersion(result.entity.id) + 1
                val payload = result.entity.calculationTraceJson
                db.payrollDao().insertSnapshot(
                    PayrollSnapshotEntity(
                        id = Formatters.newId(),
                        payrollCalculationId = result.entity.id,
                        employeeId = employee.id,
                        jalaliYear = jalaliYear,
                        jalaliMonth = jalaliMonth,
                        versionNumber = version,
                        statusAtSnapshot = PayrollStatus.FINALIZED,
                        fullPayrollPayloadJson = payload,
                        sha256Checksum = Formatters.sha256Hex(payload),
                        overrideReason = overrideReason,
                        createdAtEpochMillis = System.currentTimeMillis()
                    )
                )
                logAudit("PAYROLL", result.entity.id, "FINALIZE_PAYROLL", overrideReason ?: "Finalized $jalaliYear/$jalaliMonth v$version")
            }
            result
        }
    }

    suspend fun saveLeave(leave: LeaveEntity) {
        db.operationsDao().upsertLeave(leave)
        logAudit("LEAVE", leave.id, "UPSERT", leave.dateIso)
    }

    suspend fun saveAbsence(absence: AbsenceEntity) {
        db.operationsDao().upsertAbsence(absence)
        logAudit("ABSENCE", absence.id, "UPSERT", absence.dateIso)
    }

    suspend fun saveMission(mission: MissionEntity) {
        db.operationsDao().upsertMission(mission)
        logAudit("MISSION", mission.id, "UPSERT", mission.dateIso)
    }

    suspend fun saveHoliday(holiday: HolidayEntity) {
        db.operationsDao().upsertHoliday(holiday)
        logAudit("HOLIDAY", holiday.id, "UPSERT", "${holiday.dateIso} (${holiday.category})")
    }

    suspend fun saveSchedule(schedule: WorkScheduleEntity) {
        db.scheduleDao().upsertSchedule(schedule)
        logAudit("SCHEDULE", schedule.id, "UPSERT", schedule.name)
    }

    suspend fun savePayrollConfig(config: PayrollConfigurationEntity) {
        db.payrollDao().upsertConfig(config)
        logAudit("PAYROLL_CONFIG", config.id, "UPSERT", config.name)
    }

    suspend fun saveLoan(loan: LoanEntity) {
        db.payrollDao().upsertLoan(loan)
        logAudit("LOAN", loan.id, "UPSERT", loan.title)
    }

    suspend fun saveAdvance(advance: AdvanceEntity) {
        db.payrollDao().upsertAdvance(advance)
        logAudit("ADVANCE", advance.id, "UPSERT", advance.title)
    }

    suspend fun saveAllowance(allowance: AllowanceEntity) {
        db.payrollDao().upsertAllowance(allowance)
        logAudit("ALLOWANCE", allowance.id, "UPSERT", allowance.title)
    }

    suspend fun saveDeduction(deduction: DeductionEntity) {
        db.payrollDao().upsertDeduction(deduction)
        logAudit("DEDUCTION", deduction.id, "UPSERT", deduction.title)
    }

    suspend fun saveSettings(settings: ApplicationSettingsEntity) {
        db.settingsAuditDao().upsertSettings(settings.copy(updatedAtEpochMillis = System.currentTimeMillis()))
        logAudit("SETTINGS", "1", "UPDATE", "Updated app settings")
    }

    suspend fun saveEmployee(employee: EmployeeEntity) {
        db.organizationDao().upsertEmployee(employee.copy(updatedAtEpochMillis = System.currentTimeMillis()))
        logAudit("EMPLOYEE", employee.id, "UPDATE", employee.fullName)
    }

    suspend fun saveCompany(company: CompanyEntity) {
        db.organizationDao().upsertCompany(company.copy(updatedAtEpochMillis = System.currentTimeMillis()))
        logAudit("COMPANY", company.id, "UPDATE", company.name)
    }

    private suspend fun logAudit(entityType: String, entityId: String, action: String, reason: String?) {
        db.settingsAuditDao().insertAuditLog(
            AuditLogEntity(
                id = Formatters.newId(),
                entityType = entityType,
                entityId = entityId,
                action = action,
                reason = reason,
                timestampEpochMillis = System.currentTimeMillis()
            )
        )
    }
}
