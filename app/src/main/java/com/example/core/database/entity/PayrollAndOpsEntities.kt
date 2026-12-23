package com.example.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class LeaveType { PAID_DAILY, PAID_HOURLY, UNPAID_DAILY, UNPAID_HOURLY, SICK, CUSTOM }
enum class ApprovalStatus { PENDING, APPROVED, REJECTED }
enum class HolidayCategory { OFFICIAL, COMPANY, PERSONAL, CUSTOM }

@Entity(
    tableName = "leaves",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "dateIso"])]
)
data class LeaveEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val dateIso: String,
    val leaveType: LeaveType,
    val customCategoryName: String? = null,
    val isPaid: Boolean,
    val startMinuteOfDay: Int? = null,
    val endMinuteOfDay: Int? = null,
    val durationMinutes: Int,
    val deductsFromBalance: Boolean = true,
    val reason: String = "",
    val approvalStatus: ApprovalStatus = ApprovalStatus.APPROVED,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "absences",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "dateIso"])]
)
data class AbsenceEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val dateIso: String,
    val isFullDay: Boolean,
    val startMinuteOfDay: Int? = null,
    val endMinuteOfDay: Int? = null,
    val durationMinutes: Int,
    val reason: String = "",
    val isApproved: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "missions",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "dateIso"])]
)
data class MissionEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val dateIso: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val crossesMidnight: Boolean = false,
    val durationMinutes: Int,
    val location: String,
    val description: String = "",
    val allowanceMinorUnits: Long = 0L,
    val approvalStatus: ApprovalStatus = ApprovalStatus.APPROVED,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "holidays",
    indices = [Index(value = ["companyId", "dateIso"], unique = true)]
)
data class HolidayEntity(
    @PrimaryKey val id: String,
    val companyId: String?,
    val dateIso: String,
    val title: String,
    val category: HolidayCategory,
    val customWorkMultiplierBps: Int? = null,
    val countsAsPaidDayOff: Boolean = true,
    val isArchived: Boolean = false
)

enum class SalaryBasis { MONTHLY, DAILY, HOURLY }
enum class MultiplierMode { ADDITIONAL_PREMIUM, TOTAL_COMPENSATION }
enum class PremiumStackingPolicy { ADDITIVE, HIGHEST_ONLY, COMPOUND }
enum class PayrollStatus { PROVISIONAL, FINALIZED }

@Entity(
    tableName = "payroll_configurations",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "effectiveFromIso"])]
)
data class PayrollConfigurationEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val companyId: String,
    val name: String,
    val effectiveFromIso: String,
    val effectiveToIso: String? = null,
    val salaryBasis: SalaryBasis = SalaryBasis.MONTHLY,
    val baseSalaryMinorUnits: Long = 0L,
    val housingAllowanceMinorUnits: Long = 0L,
    val foodAllowanceMinorUnits: Long = 0L,
    val marriageAllowanceMinorUnits: Long = 0L,
    val childAllowancePerChildMinorUnits: Long = 0L,
    val childrenCount: Int = 0,
    val seniorityAllowanceMonthlyMinorUnits: Long = 0L,
    val responsibilityAllowanceMinorUnits: Long = 0L,
    val standardMonthlyDivisorMinutes: Int = 13200,
    val standardDailyMinutes: Int = 440,
    val dailyOvertimeThresholdMinutes: Int = 440,
    val dailyOvertimeLimitMinutes: Int = 240,
    val monthlyOvertimeLimitMinutes: Int = 4800,
    val requireOvertimeApproval: Boolean = false,
    val overtimeMultiplierBps: Int = 14000,
    val overtimeMultiplierMode: MultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
    val nightStartMinuteOfDay: Int = 22 * 60,
    val nightEndMinuteOfDay: Int = 6 * 60,
    val nightMultiplierBps: Int = 3500,
    val nightMultiplierMode: MultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
    val fridayMultiplierBps: Int = 4000,
    val fridayMultiplierMode: MultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
    val officialHolidayMultiplierBps: Int = 14000,
    val officialHolidayMultiplierMode: MultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
    val companyHolidayMultiplierBps: Int = 10000,
    val companyHolidayMultiplierMode: MultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
    val personalHolidayMultiplierBps: Int = 10000,
    val personalHolidayMultiplierMode: MultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
    val premiumStackingPolicy: PremiumStackingPolicy = PremiumStackingPolicy.ADDITIVE,
    val employeeInsuranceRateBps: Int = 700,
    val employerInsuranceRateBps: Int = 2300,
    val insuranceCeilingMinorUnits: Long = 0L,
    val insuranceTaxExemptionNumerator: Int = 7,   // 7/7 matches user Excel ("معافیت هفت هفتم"); editable to 2/7
    val insuranceTaxExemptionDenominator: Int = 7,
    val includeHousingInInsurance: Boolean = true,
    val includeFoodInInsurance: Boolean = true,
    val includeOvertimeInInsurance: Boolean = true,
    val monthlyTaxExemptionMinorUnits: Long = 0L,
    val taxBracketsJson: String = DEFAULT_IRAN_1405_TAX_BRACKETS_JSON,
    val annualPaidLeaveAllowanceMinutes: Int = 26 * 440,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
) {
    companion object {
        const val DEFAULT_IRAN_1405_TAX_BRACKETS_JSON =
            """[{"fromMinorUnits":0,"upToMinorUnits":400000000,"rateBps":0},{"fromMinorUnits":400000001,"upToMinorUnits":800000000,"rateBps":1000},{"fromMinorUnits":800000001,"upToMinorUnits":1000000000,"rateBps":1500},{"fromMinorUnits":1000000001,"upToMinorUnits":1200000000,"rateBps":2000},{"fromMinorUnits":1200000001,"upToMinorUnits":1400000000,"rateBps":2500},{"fromMinorUnits":1400000001,"upToMinorUnits":null,"rateBps":3000}]"""
    }
}

@Entity(
    tableName = "payroll_calculations",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["employeeId", "jalaliYear", "jalaliMonth"], unique = true)
    ]
)
data class PayrollCalculationEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val companyId: String,
    val configurationId: String,
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val cutoffDateIso: String,
    val status: PayrollStatus,
    val requiredWorkMinutes: Int,
    val actualWorkMinutes: Int,
    val normalPayableMinutes: Int,
    val overtimeMinutes: Int,
    val nightWorkMinutes: Int,
    val fridayWorkMinutes: Int,
    val officialHolidayWorkMinutes: Int,
    val companyHolidayWorkMinutes: Int,
    val paidLeaveMinutes: Int,
    val unpaidLeaveMinutes: Int,
    val absenceMinutes: Int,
    val undertimeMinutes: Int,
    val missionMinutes: Int,
    val basePayMinorUnits: Long,
    val allowancesTotalMinorUnits: Long,
    val overtimePayMinorUnits: Long,
    val nightPremiumMinorUnits: Long,
    val fridayPremiumMinorUnits: Long,
    val holidayPremiumMinorUnits: Long,
    val missionAllowanceMinorUnits: Long,
    val customEarningsMinorUnits: Long,
    val grossSalaryMinorUnits: Long,
    val employeeInsuranceMinorUnits: Long,
    val employerInsuranceMinorUnits: Long,
    val incomeTaxMinorUnits: Long,
    val loanDeductionMinorUnits: Long,
    val advanceDeductionMinorUnits: Long,
    val absenceUndertimeDeductionMinorUnits: Long,
    val customDeductionsMinorUnits: Long,
    val totalDeductionsMinorUnits: Long,
    val netSalaryMinorUnits: Long,
    val calculationTraceJson: String,
    val warningsJson: String,
    val calculatedAtEpochMillis: Long,
    val finalizedAtEpochMillis: Long? = null
)

@Entity(
    tableName = "payroll_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = PayrollCalculationEntity::class,
            parentColumns = ["id"],
            childColumns = ["payrollCalculationId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["payrollCalculationId"]), Index(value = ["employeeId", "jalaliYear", "jalaliMonth"])]
)
data class PayrollSnapshotEntity(
    @PrimaryKey val id: String,
    val payrollCalculationId: String,
    val employeeId: String,
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val versionNumber: Int,
    val statusAtSnapshot: PayrollStatus,
    val fullPayrollPayloadJson: String,
    val sha256Checksum: String,
    val overrideReason: String? = null,
    val createdAtEpochMillis: Long
)

@Entity(
    tableName = "loans",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "isSettled"])]
)
data class LoanEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val title: String,
    val principalMinorUnits: Long,
    val totalInstallments: Int,
    val paidInstallments: Int = 0,
    val monthlyInstallmentMinorUnits: Long,
    val remainingBalanceMinorUnits: Long,
    val startJalaliYear: Int,
    val startJalaliMonth: Int,
    val paymentHistoryJson: String = "[]",
    val isSettled: Boolean = false,
    val notes: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "advances",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "targetJalaliYear", "targetJalaliMonth"])]
)
data class AdvanceEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val title: String,
    val amountMinorUnits: Long,
    val dateIso: String,
    val targetJalaliYear: Int,
    val targetJalaliMonth: Int,
    val isDeducted: Boolean = false,
    val notes: String = "",
    val createdAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "allowances",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "effectiveFromIso"])]
)
data class AllowanceEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val title: String,
    val amountMinorUnits: Long,
    val isRecurringMonthly: Boolean = true,
    val targetJalaliYear: Int? = null,
    val targetJalaliMonth: Int? = null,
    val isInsurable: Boolean = true,
    val isTaxable: Boolean = true,
    val effectiveFromIso: String,
    val effectiveToIso: String? = null,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "deductions",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["employeeId", "effectiveFromIso"])]
)
data class DeductionEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val title: String,
    val amountMinorUnits: Long,
    val isRecurringMonthly: Boolean = false,
    val targetJalaliYear: Int? = null,
    val targetJalaliMonth: Int? = null,
    val effectiveFromIso: String,
    val effectiveToIso: String? = null,
    val notes: String = "",
    val isArchived: Boolean = false
)

@Entity(tableName = "application_settings")
data class ApplicationSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val languageCode: String = "fa",
    val themeMode: String = "DARK",
    val accentColorHex: String = "#2B82FF",
    val currencyCode: String = "IRR",
    val usePersianDigits: Boolean = true,
    val calendarType: String = "JALALI",
    val use24HourTime: Boolean = true,
    val fontScaleMultiplier: Float = 1.0f,
    val activeEmployeeId: String? = null,
    val activeCompanyId: String? = null,
    val notificationsEnabled: Boolean = true,
    val clockInReminderMinuteOfDay: Int? = 450,
    val clockOutReminderMinuteOfDay: Int? = 960,
    val autoBackupIntervalDays: Int = 7,
    val lastBackupEpochMillis: Long? = null,
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["entityType", "entityId"]), Index(value = ["timestampEpochMillis"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val previousPayloadJson: String? = null,
    val newPayloadJson: String? = null,
    val reason: String? = null,
    val timestampEpochMillis: Long
)
