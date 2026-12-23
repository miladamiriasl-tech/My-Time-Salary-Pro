package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.database.dao.*
import com.example.core.database.entity.*

class RoomConverters {
    @TypeConverter fun fromDayStatus(v: DayStatus): String = v.name
    @TypeConverter fun toDayStatus(v: String): DayStatus = DayStatus.valueOf(v)

    @TypeConverter fun fromSessionSource(v: SessionSource): String = v.name
    @TypeConverter fun toSessionSource(v: String): SessionSource = SessionSource.valueOf(v)

    @TypeConverter fun fromLeaveType(v: LeaveType): String = v.name
    @TypeConverter fun toLeaveType(v: String): LeaveType = LeaveType.valueOf(v)

    @TypeConverter fun fromApprovalStatus(v: ApprovalStatus): String = v.name
    @TypeConverter fun toApprovalStatus(v: String): ApprovalStatus = ApprovalStatus.valueOf(v)

    @TypeConverter fun fromHolidayCategory(v: HolidayCategory): String = v.name
    @TypeConverter fun toHolidayCategory(v: String): HolidayCategory = HolidayCategory.valueOf(v)

    @TypeConverter fun fromSalaryBasis(v: SalaryBasis): String = v.name
    @TypeConverter fun toSalaryBasis(v: String): SalaryBasis = SalaryBasis.valueOf(v)

    @TypeConverter fun fromMultiplierMode(v: MultiplierMode): String = v.name
    @TypeConverter fun toMultiplierMode(v: String): MultiplierMode = MultiplierMode.valueOf(v)

    @TypeConverter fun fromStackingPolicy(v: PremiumStackingPolicy): String = v.name
    @TypeConverter fun toStackingPolicy(v: String): PremiumStackingPolicy = PremiumStackingPolicy.valueOf(v)

    @TypeConverter fun fromPayrollStatus(v: PayrollStatus): String = v.name
    @TypeConverter fun toPayrollStatus(v: String): PayrollStatus = PayrollStatus.valueOf(v)
}

@Database(
    entities = [
        EmployeeEntity::class,
        CompanyEntity::class,
        AttendanceDayEntity::class,
        WorkSessionEntity::class,
        BreakEntity::class,
        WorkScheduleEntity::class,
        ShiftEntity::class,
        LeaveEntity::class,
        AbsenceEntity::class,
        MissionEntity::class,
        HolidayEntity::class,
        PayrollConfigurationEntity::class,
        PayrollCalculationEntity::class,
        PayrollSnapshotEntity::class,
        LoanEntity::class,
        AdvanceEntity::class,
        AllowanceEntity::class,
        DeductionEntity::class,
        ApplicationSettingsEntity::class,
        AuditLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class MyTimeSalaryDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun operationsDao(): OperationsDao
    abstract fun payrollDao(): PayrollDao
    abstract fun settingsAuditDao(): SettingsAuditDao

    companion object {
        const val DATABASE_NAME = "my_time_salary_pro.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE employees ADD COLUMN insuranceNumber TEXT")
                db.execSQL("ALTER TABLE employees ADD COLUMN birthDateJalali TEXT")
                db.execSQL("ALTER TABLE employees ADD COLUMN bankAccountNumber TEXT")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN marriageAllowanceMinorUnits INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN childAllowancePerChildMinorUnits INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN childrenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN seniorityAllowanceMonthlyMinorUnits INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN responsibilityAllowanceMinorUnits INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN insuranceTaxExemptionNumerator INTEGER NOT NULL DEFAULT 7")
                db.execSQL("ALTER TABLE payroll_configurations ADD COLUMN insuranceTaxExemptionDenominator INTEGER NOT NULL DEFAULT 7")
            }
        }

        fun build(context: Context): MyTimeSalaryDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MyTimeSalaryDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
