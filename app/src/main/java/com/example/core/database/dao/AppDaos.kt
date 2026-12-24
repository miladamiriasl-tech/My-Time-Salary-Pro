package com.example.core.database.dao

import androidx.room.*
import com.example.core.database.entity.*
import kotlinx.coroutines.flow.Flow

data class AttendanceDayWithSessions(
    @Embedded val day: AttendanceDayEntity,
    @Relation(parentColumn = "id", entityColumn = "attendanceDayId")
    val sessions: List<WorkSessionEntity>,
    @Relation(parentColumn = "id", entityColumn = "attendanceDayId")
    val breaks: List<BreakEntity>
)

@Dao
interface OrganizationDao {
    @Query("SELECT * FROM companies WHERE isArchived = 0 ORDER BY name ASC")
    fun observeCompanies(): Flow<List<CompanyEntity>>

    @Query("SELECT * FROM companies")
    suspend fun getAllCompaniesRaw(): List<CompanyEntity>

    @Query("SELECT * FROM companies WHERE id = :id LIMIT 1")
    suspend fun getCompanyById(id: String): CompanyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompany(company: CompanyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanies(companies: List<CompanyEntity>)

    @Query("SELECT * FROM employees WHERE isArchived = 0 ORDER BY fullName ASC")
    fun observeEmployees(): Flow<List<EmployeeEntity>>

    @Query("SELECT * FROM employees")
    suspend fun getAllEmployeesRaw(): List<EmployeeEntity>

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    suspend fun getEmployeeById(id: String): EmployeeEntity?

    @Query("SELECT * FROM employees WHERE isPrimaryProfile = 1 AND isArchived = 0 LIMIT 1")
    suspend fun getPrimaryEmployee(): EmployeeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmployee(employee: EmployeeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmployees(employees: List<EmployeeEntity>)
}

@Dao
interface AttendanceDao {
    @Transaction
    @Query(
        """
        SELECT * FROM attendance_days
        WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startDateIso AND :endDateIso
        ORDER BY dateIso ASC
        """
    )
    fun observeDaysInRange(employeeId: String, startDateIso: String, endDateIso: String): Flow<List<AttendanceDayWithSessions>>

    @Transaction
    @Query(
        """
        SELECT * FROM attendance_days
        WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startDateIso AND :endDateIso
        ORDER BY dateIso ASC
        """
    )
    suspend fun getDaysInRange(employeeId: String, startDateIso: String, endDateIso: String): List<AttendanceDayWithSessions>

    @Transaction
    @Query("SELECT * FROM attendance_days WHERE employeeId = :employeeId AND dateIso = :dateIso AND isArchived = 0 LIMIT 1")
    suspend fun getDayByDate(employeeId: String, dateIso: String): AttendanceDayWithSessions?

    @Query("SELECT * FROM attendance_days")
    suspend fun getAllDaysRaw(): List<AttendanceDayEntity>

    @Query("SELECT * FROM work_sessions")
    suspend fun getAllSessionsRaw(): List<WorkSessionEntity>

    @Query("SELECT * FROM breaks")
    suspend fun getAllBreaksRaw(): List<BreakEntity>

    @Query("SELECT * FROM work_sessions WHERE employeeId = :employeeId AND isOpen = 1 AND isArchived = 0")
    fun observeOpenSessions(employeeId: String): Flow<List<WorkSessionEntity>>

    @Query("SELECT * FROM work_sessions WHERE employeeId = :employeeId AND isOpen = 1 AND isArchived = 0")
    suspend fun getOpenSessions(employeeId: String): List<WorkSessionEntity>

    @Query("SELECT * FROM breaks WHERE workSessionId = :sessionId AND isOpen = 1 AND isArchived = 0 LIMIT 1")
    suspend fun getOpenBreakForSession(sessionId: String): BreakEntity?

    @Query("SELECT * FROM breaks WHERE isOpen = 1 AND isArchived = 0")
    fun observeOpenBreaks(): Flow<List<BreakEntity>>

    @Query("SELECT * FROM work_sessions WHERE attendanceDayId = :dayId AND isArchived = 0 ORDER BY startEpochMillis ASC")
    suspend fun getSessionsForDay(dayId: String): List<WorkSessionEntity>

    @Query("SELECT * FROM work_sessions WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY startEpochMillis ASC")
    suspend fun getSessionsForEmployee(employeeId: String): List<WorkSessionEntity>

    @Query("SELECT * FROM work_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): WorkSessionEntity?

    @Query("SELECT * FROM attendance_days WHERE employeeId = :employeeId AND dateIso = :dateIso LIMIT 1")
    suspend fun getDayEntityByDate(employeeId: String, dateIso: String): AttendanceDayEntity?

    @Query("SELECT * FROM attendance_days WHERE id = :dayId LIMIT 1")
    suspend fun getDayById(dayId: String): AttendanceDayEntity?

    @Query("SELECT * FROM breaks WHERE workSessionId = :sessionId AND isArchived = 0 ORDER BY startEpochMillis ASC")
    suspend fun getBreaksForSession(sessionId: String): List<BreakEntity>

    @Query("UPDATE breaks SET isArchived = 1, isOpen = 0, updatedAtEpochMillis = :updatedAt WHERE workSessionId = :sessionId AND isArchived = 0")
    suspend fun archiveBreaksForSession(sessionId: String, updatedAt: Long)

    @Query("SELECT * FROM breaks WHERE attendanceDayId = :dayId AND isArchived = 0 ORDER BY startEpochMillis ASC")
    suspend fun getBreaksForDay(dayId: String): List<BreakEntity>

    // Use @Upsert (not REPLACE) so editing/archiving a day or session updates the row in
    // place; REPLACE deletes+reinserts and violates RESTRICT foreign keys from child rows.
    @Upsert
    suspend fun upsertDay(day: AttendanceDayEntity)

    @Upsert
    suspend fun upsertDays(days: List<AttendanceDayEntity>)

    @Upsert
    suspend fun upsertSession(session: WorkSessionEntity)

    @Upsert
    suspend fun upsertSessions(sessions: List<WorkSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBreak(breakEntity: BreakEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBreaks(breaks: List<BreakEntity>)

    @Transaction
    @Query("SELECT * FROM attendance_days WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY dateIso DESC LIMIT :limit")
    fun observeRecentDays(employeeId: String, limit: Int): Flow<List<AttendanceDayWithSessions>>
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM work_schedules WHERE companyId = :companyId AND isArchived = 0 ORDER BY effectiveFromIso DESC")
    fun observeSchedules(companyId: String): Flow<List<WorkScheduleEntity>>

    @Query("SELECT * FROM work_schedules")
    suspend fun getAllSchedulesRaw(): List<WorkScheduleEntity>

    @Query(
        """
        SELECT * FROM work_schedules
        WHERE companyId = :companyId AND isArchived = 0
          AND effectiveFromIso <= :dateIso
          AND (effectiveToIso IS NULL OR effectiveToIso >= :dateIso)
        ORDER BY isTemporaryOverride DESC, effectiveFromIso DESC
        LIMIT 1
        """
    )
    suspend fun getEffectiveScheduleForDate(companyId: String, dateIso: String): WorkScheduleEntity?

    @Query("SELECT * FROM work_schedules WHERE id = :id LIMIT 1")
    suspend fun getScheduleById(id: String): WorkScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: WorkScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedules(schedules: List<WorkScheduleEntity>)

    @Query("SELECT * FROM shifts WHERE workScheduleId = :scheduleId AND isArchived = 0 ORDER BY rotationOrder ASC")
    fun observeShifts(scheduleId: String): Flow<List<ShiftEntity>>

    @Query("SELECT * FROM shifts")
    suspend fun getAllShiftsRaw(): List<ShiftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShift(shift: ShiftEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShifts(shifts: List<ShiftEntity>)
}

@Dao
interface OperationsDao {
    @Query("SELECT * FROM leaves WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso ORDER BY dateIso DESC")
    fun observeLeavesInRange(employeeId: String, startIso: String, endIso: String): Flow<List<LeaveEntity>>

    @Query("SELECT * FROM leaves WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY dateIso DESC")
    fun observeAllLeaves(employeeId: String): Flow<List<LeaveEntity>>

    @Query("SELECT * FROM leaves WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso")
    suspend fun getLeavesInRange(employeeId: String, startIso: String, endIso: String): List<LeaveEntity>

    @Query("SELECT * FROM leaves")
    suspend fun getAllLeavesRaw(): List<LeaveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeave(leave: LeaveEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeaves(leaves: List<LeaveEntity>)

    @Query("SELECT * FROM absences WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso ORDER BY dateIso DESC")
    fun observeAbsencesInRange(employeeId: String, startIso: String, endIso: String): Flow<List<AbsenceEntity>>

    @Query("SELECT * FROM absences WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY dateIso DESC")
    fun observeAllAbsences(employeeId: String): Flow<List<AbsenceEntity>>

    @Query("SELECT * FROM absences WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso")
    suspend fun getAbsencesInRange(employeeId: String, startIso: String, endIso: String): List<AbsenceEntity>

    @Query("SELECT * FROM absences")
    suspend fun getAllAbsencesRaw(): List<AbsenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAbsence(absence: AbsenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAbsences(absences: List<AbsenceEntity>)

    @Query("SELECT * FROM missions WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso ORDER BY dateIso DESC")
    fun observeMissionsInRange(employeeId: String, startIso: String, endIso: String): Flow<List<MissionEntity>>

    @Query("SELECT * FROM missions WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY dateIso DESC")
    fun observeAllMissions(employeeId: String): Flow<List<MissionEntity>>

    @Query("SELECT * FROM missions WHERE employeeId = :employeeId AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso")
    suspend fun getMissionsInRange(employeeId: String, startIso: String, endIso: String): List<MissionEntity>

    @Query("SELECT * FROM missions")
    suspend fun getAllMissionsRaw(): List<MissionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMission(mission: MissionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMissions(missions: List<MissionEntity>)

    @Query("SELECT * FROM holidays WHERE (companyId IS NULL OR companyId = :companyId) AND isArchived = 0 ORDER BY dateIso ASC")
    fun observeAllHolidays(companyId: String?): Flow<List<HolidayEntity>>

    @Query("SELECT * FROM holidays WHERE (companyId IS NULL OR companyId = :companyId) AND isArchived = 0 AND dateIso BETWEEN :startIso AND :endIso")
    suspend fun getHolidaysInRange(companyId: String?, startIso: String, endIso: String): List<HolidayEntity>

    @Query("SELECT * FROM holidays")
    suspend fun getAllHolidaysRaw(): List<HolidayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHoliday(holiday: HolidayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolidays(holidays: List<HolidayEntity>)
}

@Dao
interface PayrollDao {
    @Query(
        """
        SELECT * FROM payroll_configurations
        WHERE employeeId = :employeeId AND isArchived = 0
          AND effectiveFromIso <= :cutoffDateIso
          AND (effectiveToIso IS NULL OR effectiveToIso >= :cutoffDateIso)
        ORDER BY effectiveFromIso DESC
        LIMIT 1
        """
    )
    suspend fun getEffectiveConfig(employeeId: String, cutoffDateIso: String): PayrollConfigurationEntity?

    @Query("SELECT * FROM payroll_configurations WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY effectiveFromIso DESC")
    fun observeConfigs(employeeId: String): Flow<List<PayrollConfigurationEntity>>

    @Query("SELECT * FROM payroll_configurations")
    suspend fun getAllConfigsRaw(): List<PayrollConfigurationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: PayrollConfigurationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfigs(configs: List<PayrollConfigurationEntity>)

    @Query("SELECT * FROM payroll_calculations WHERE employeeId = :employeeId AND jalaliYear = :year AND jalaliMonth = :month LIMIT 1")
    fun observePayroll(employeeId: String, year: Int, month: Int): Flow<PayrollCalculationEntity?>

    @Query("SELECT * FROM payroll_calculations WHERE employeeId = :employeeId AND jalaliYear = :year AND jalaliMonth = :month LIMIT 1")
    suspend fun getPayroll(employeeId: String, year: Int, month: Int): PayrollCalculationEntity?

    @Query("SELECT * FROM payroll_calculations WHERE employeeId = :employeeId ORDER BY jalaliYear DESC, jalaliMonth DESC")
    fun observeAllPayrolls(employeeId: String): Flow<List<PayrollCalculationEntity>>

    @Query("SELECT * FROM payroll_calculations")
    suspend fun getAllCalculationsRaw(): List<PayrollCalculationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayrollCalculation(calc: PayrollCalculationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayrollCalculations(calcs: List<PayrollCalculationEntity>)

    @Query("SELECT * FROM payroll_snapshots WHERE employeeId = :employeeId ORDER BY createdAtEpochMillis DESC")
    fun observeAllSnapshots(employeeId: String): Flow<List<PayrollSnapshotEntity>>

    @Query("SELECT * FROM payroll_snapshots")
    suspend fun getAllSnapshotsRaw(): List<PayrollSnapshotEntity>

    @Query("SELECT COALESCE(MAX(versionNumber), 0) FROM payroll_snapshots WHERE payrollCalculationId = :calcId")
    suspend fun getLatestSnapshotVersion(calcId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: PayrollSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshots(snapshots: List<PayrollSnapshotEntity>)

    @Query("SELECT * FROM loans WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY isSettled ASC, createdAtEpochMillis DESC")
    fun observeLoans(employeeId: String): Flow<List<LoanEntity>>

    @Query("SELECT * FROM loans WHERE employeeId = :employeeId AND isArchived = 0 AND isSettled = 0")
    suspend fun getActiveLoans(employeeId: String): List<LoanEntity>

    @Query("SELECT * FROM loans")
    suspend fun getAllLoansRaw(): List<LoanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoan(loan: LoanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoans(loans: List<LoanEntity>)

    @Query("SELECT * FROM advances WHERE employeeId = :employeeId AND isArchived = 0 ORDER BY dateIso DESC")
    fun observeAdvances(employeeId: String): Flow<List<AdvanceEntity>>

    @Query("SELECT * FROM advances WHERE employeeId = :employeeId AND targetJalaliYear = :year AND targetJalaliMonth = :month AND isArchived = 0")
    suspend fun getAdvancesForMonth(employeeId: String, year: Int, month: Int): List<AdvanceEntity>

    @Query("SELECT * FROM advances")
    suspend fun getAllAdvancesRaw(): List<AdvanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdvance(advance: AdvanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdvances(advances: List<AdvanceEntity>)

    @Query("SELECT * FROM allowances WHERE employeeId = :employeeId AND isArchived = 0")
    fun observeAllowances(employeeId: String): Flow<List<AllowanceEntity>>

    @Query("SELECT * FROM allowances WHERE employeeId = :employeeId AND isArchived = 0")
    suspend fun getAllowances(employeeId: String): List<AllowanceEntity>

    @Query("SELECT * FROM allowances")
    suspend fun getAllAllowancesRaw(): List<AllowanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllowance(allowance: AllowanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllowances(allowances: List<AllowanceEntity>)

    @Query("SELECT * FROM deductions WHERE employeeId = :employeeId AND isArchived = 0")
    fun observeDeductions(employeeId: String): Flow<List<DeductionEntity>>

    @Query("SELECT * FROM deductions WHERE employeeId = :employeeId AND isArchived = 0")
    suspend fun getDeductions(employeeId: String): List<DeductionEntity>

    @Query("SELECT * FROM deductions")
    suspend fun getAllDeductionsRaw(): List<DeductionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeduction(deduction: DeductionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeductions(deductions: List<DeductionEntity>)
}

@Dao
interface SettingsAuditDao {
    @Query("SELECT * FROM application_settings WHERE id = 1")
    fun observeSettings(): Flow<ApplicationSettingsEntity?>

    @Query("SELECT * FROM application_settings WHERE id = 1")
    suspend fun getSettings(): ApplicationSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: ApplicationSettingsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(logs: List<AuditLogEntity>)

    @Query("SELECT * FROM audit_logs")
    suspend fun getAllAuditLogsRaw(): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs ORDER BY timestampEpochMillis DESC LIMIT :limit")
    fun observeRecentAuditLogs(limit: Int = 200): Flow<List<AuditLogEntity>>
}
