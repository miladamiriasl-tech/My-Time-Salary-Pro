package com.example.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "companies",
    indices = [Index(value = ["name"])]
)
data class CompanyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val registrationCode: String? = null,
    val taxCode: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val logoUri: String? = null,
    val defaultCurrency: String = "IRR",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "employees",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["companyId"]), Index(value = ["employeeNumber"])]
)
data class EmployeeEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val fullName: String,
    val employeeNumber: String,
    val nationalId: String? = null,
    val insuranceNumber: String? = null,
    val birthDateJalali: String? = null,
    val bankAccountNumber: String? = null,
    val position: String,
    val employerName: String? = null,
    val employmentStartDateIso: String,
    val activeWorkScheduleId: String? = null,
    val activePayrollConfigId: String? = null,
    val isPrimaryProfile: Boolean = true,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

enum class DayStatus {
    PRESENT,
    ABSENT,
    PAID_LEAVE,
    UNPAID_LEAVE,
    MISSION,
    OFFICIAL_HOLIDAY,
    COMPANY_HOLIDAY,
    PERSONAL_HOLIDAY,
    WEEKEND,
    INCOMPLETE,
    UNCLASSIFIED,
    FUTURE
}

enum class SessionSource {
    AUTO_LIVE_PUNCH,
    MANUAL_ENTRY,
    EXCEL_IMPORT
}

@Entity(
    tableName = "attendance_days",
    foreignKeys = [
        ForeignKey(
            entity = EmployeeEntity::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["employeeId", "dateIso"], unique = true),
        Index(value = ["dateIso"]),
        Index(value = ["status"])
    ]
)
data class AttendanceDayEntity(
    @PrimaryKey val id: String,
    val employeeId: String,
    val companyId: String,
    val dateIso: String,
    val jalaliDateText: String,
    val scheduleIdSnapshot: String?,
    val shiftIdSnapshot: String?,
    val status: DayStatus,
    val requiredWorkMinutes: Int,
    val manualOverrideRequiredMinutes: Int? = null,
    val approvedOvertimeMinutes: Int? = null,
    val isManualStatusOverride: Boolean = false,
    val notes: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "work_sessions",
    foreignKeys = [
        ForeignKey(
            entity = AttendanceDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["attendanceDayId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["attendanceDayId"]),
        Index(value = ["employeeId", "isOpen"]),
        Index(value = ["startEpochMillis"])
    ]
)
data class WorkSessionEntity(
    @PrimaryKey val id: String,
    val attendanceDayId: String,
    val employeeId: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long? = null,
    val crossesMidnight: Boolean = false,
    val isOpen: Boolean = false,
    val source: SessionSource = SessionSource.MANUAL_ENTRY,
    val shiftId: String? = null,
    val notes: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "breaks",
    foreignKeys = [
        ForeignKey(
            entity = WorkSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workSessionId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["workSessionId"]),
        Index(value = ["attendanceDayId"]),
        Index(value = ["isOpen"])
    ]
)
data class BreakEntity(
    @PrimaryKey val id: String,
    val workSessionId: String,
    val attendanceDayId: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long? = null,
    val isPaidBreak: Boolean = false,
    val isAutomatic: Boolean = false,
    val isOpen: Boolean = false,
    val notes: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "work_schedules",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["companyId", "effectiveFromIso"])]
)
data class WorkScheduleEntity(
    @PrimaryKey val id: String,
    val companyId: String,
    val name: String,
    val effectiveFromIso: String,
    val effectiveToIso: String? = null,
    val workingDaysBitmask: Int, // Bit 0=Saturday .. Bit 6=Friday
    val fridayIsWorkingDay: Boolean = false,
    val defaultStartMinuteOfDay: Int,
    val defaultEndMinuteOfDay: Int,
    val defaultRequiredDailyMinutes: Int,
    val thursdayEndMinuteOfDay: Int? = null,
    val weekdayRuleJson: String = "{}",
    val isFlexibleArrival: Boolean = false,
    val lateGraceMinutes: Int = 0,
    val earlyDepartureGraceMinutes: Int = 0,
    val autoBreakMinutes: Int = 0,
    val autoBreakThresholdMinutes: Int = 360,
    val isAutoBreakPaid: Boolean = false,
    val isRotatingShift: Boolean = false,
    val isTemporaryOverride: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "shifts",
    foreignKeys = [
        ForeignKey(
            entity = WorkScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["workScheduleId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["workScheduleId"])]
)
data class ShiftEntity(
    @PrimaryKey val id: String,
    val workScheduleId: String,
    val name: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val crossesMidnight: Boolean = false,
    val requiredMinutes: Int,
    val isNightShift: Boolean = false,
    val rotationOrder: Int = 0,
    val rotationDaysCount: Int = 7,
    val colorHex: String = "#2563EB",
    val isArchived: Boolean = false
)
