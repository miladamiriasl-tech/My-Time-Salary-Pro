package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.core.common.Formatters
import com.example.core.database.MyTimeSalaryDatabase
import com.example.core.database.entity.*
import com.example.core.security.AesGcmBackupCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BackupPreview(
    val createdAtEpochMillis: Long,
    val isEncrypted: Boolean,
    val companiesCount: Int,
    val employeesCount: Int,
    val attendanceDaysCount: Int,
    val workSessionsCount: Int,
    val leavesCount: Int,
    val missionsCount: Int,
    val payrollSnapshotsCount: Int,
    val loansCount: Int,
    val checksumValid: Boolean,
    val rawPayloadJson: String
)

data class BackupHistoryItem(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val modifiedEpochMillis: Long,
    val isEncrypted: Boolean
)

/**
 * Full 20-table Room backup & restore engine with SHA-256 verification, optional AES-256-GCM
 * password encryption, restore preview, and automatic pre-restore safety snapshot.
 */
class BackupRepository(
    private val context: Context,
    private val db: MyTimeSalaryDatabase
) {
    private val backupsDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun buildRawBackupJson(): String {
        val dataObj = JSONObject().apply {
            put("companies", JSONArray().apply {
                db.organizationDao().getAllCompaniesRaw().forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("name", c.name); put("registrationCode", c.registrationCode)
                        put("taxCode", c.taxCode); put("address", c.address); put("phone", c.phone)
                        put("logoUri", c.logoUri); put("defaultCurrency", c.defaultCurrency)
                        put("createdAtEpochMillis", c.createdAtEpochMillis); put("updatedAtEpochMillis", c.updatedAtEpochMillis)
                        put("isArchived", c.isArchived)
                    })
                }
            })
            put("employees", JSONArray().apply {
                db.organizationDao().getAllEmployeesRaw().forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id); put("companyId", e.companyId); put("fullName", e.fullName)
                        put("employeeNumber", e.employeeNumber); put("nationalId", e.nationalId)
                        put("insuranceNumber", e.insuranceNumber); put("birthDateJalali", e.birthDateJalali)
                        put("bankAccountNumber", e.bankAccountNumber); put("position", e.position)
                        put("employerName", e.employerName); put("employmentStartDateIso", e.employmentStartDateIso)
                        put("activeWorkScheduleId", e.activeWorkScheduleId); put("activePayrollConfigId", e.activePayrollConfigId)
                        put("isPrimaryProfile", e.isPrimaryProfile); put("createdAtEpochMillis", e.createdAtEpochMillis)
                        put("updatedAtEpochMillis", e.updatedAtEpochMillis); put("isArchived", e.isArchived)
                    })
                }
            })
            put("attendanceDays", JSONArray().apply {
                db.attendanceDao().getAllDaysRaw().forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id); put("employeeId", d.employeeId); put("companyId", d.companyId)
                        put("dateIso", d.dateIso); put("jalaliDateText", d.jalaliDateText)
                        put("scheduleIdSnapshot", d.scheduleIdSnapshot); put("shiftIdSnapshot", d.shiftIdSnapshot)
                        put("status", d.status.name); put("requiredWorkMinutes", d.requiredWorkMinutes)
                        put("manualOverrideRequiredMinutes", d.manualOverrideRequiredMinutes)
                        put("approvedOvertimeMinutes", d.approvedOvertimeMinutes)
                        put("isManualStatusOverride", d.isManualStatusOverride); put("notes", d.notes)
                        put("createdAtEpochMillis", d.createdAtEpochMillis); put("updatedAtEpochMillis", d.updatedAtEpochMillis)
                        put("isArchived", d.isArchived)
                    })
                }
            })
            put("workSessions", JSONArray().apply {
                db.attendanceDao().getAllSessionsRaw().forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("attendanceDayId", s.attendanceDayId); put("employeeId", s.employeeId)
                        put("startEpochMillis", s.startEpochMillis); put("endEpochMillis", s.endEpochMillis)
                        put("crossesMidnight", s.crossesMidnight); put("isOpen", s.isOpen)
                        put("source", s.source.name); put("shiftId", s.shiftId); put("notes", s.notes)
                        put("createdAtEpochMillis", s.createdAtEpochMillis); put("updatedAtEpochMillis", s.updatedAtEpochMillis)
                        put("isArchived", s.isArchived)
                    })
                }
            })
            put("breaks", JSONArray().apply {
                db.attendanceDao().getAllBreaksRaw().forEach { b ->
                    put(JSONObject().apply {
                        put("id", b.id); put("workSessionId", b.workSessionId); put("attendanceDayId", b.attendanceDayId)
                        put("startEpochMillis", b.startEpochMillis); put("endEpochMillis", b.endEpochMillis)
                        put("isPaidBreak", b.isPaidBreak); put("isAutomatic", b.isAutomatic)
                        put("isOpen", b.isOpen); put("notes", b.notes)
                        put("createdAtEpochMillis", b.createdAtEpochMillis); put("updatedAtEpochMillis", b.updatedAtEpochMillis)
                        put("isArchived", b.isArchived)
                    })
                }
            })
            put("workSchedules", JSONArray().apply {
                db.scheduleDao().getAllSchedulesRaw().forEach { w ->
                    put(JSONObject().apply {
                        put("id", w.id); put("companyId", w.companyId); put("name", w.name)
                        put("effectiveFromIso", w.effectiveFromIso); put("effectiveToIso", w.effectiveToIso)
                        put("workingDaysBitmask", w.workingDaysBitmask); put("fridayIsWorkingDay", w.fridayIsWorkingDay)
                        put("defaultStartMinuteOfDay", w.defaultStartMinuteOfDay); put("defaultEndMinuteOfDay", w.defaultEndMinuteOfDay)
                        put("defaultRequiredDailyMinutes", w.defaultRequiredDailyMinutes)
                        put("thursdayEndMinuteOfDay", w.thursdayEndMinuteOfDay)
                        put("weekdayRuleJson", w.weekdayRuleJson); put("isFlexibleArrival", w.isFlexibleArrival)
                        put("lateGraceMinutes", w.lateGraceMinutes); put("earlyDepartureGraceMinutes", w.earlyDepartureGraceMinutes)
                        put("autoBreakMinutes", w.autoBreakMinutes); put("autoBreakThresholdMinutes", w.autoBreakThresholdMinutes)
                        put("isAutoBreakPaid", w.isAutoBreakPaid); put("isRotatingShift", w.isRotatingShift)
                        put("isTemporaryOverride", w.isTemporaryOverride)
                        put("createdAtEpochMillis", w.createdAtEpochMillis); put("updatedAtEpochMillis", w.updatedAtEpochMillis)
                        put("isArchived", w.isArchived)
                    })
                }
            })
            put("shifts", JSONArray().apply {
                db.scheduleDao().getAllShiftsRaw().forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("workScheduleId", s.workScheduleId); put("name", s.name)
                        put("startMinuteOfDay", s.startMinuteOfDay); put("endMinuteOfDay", s.endMinuteOfDay)
                        put("crossesMidnight", s.crossesMidnight); put("requiredMinutes", s.requiredMinutes)
                        put("isNightShift", s.isNightShift); put("rotationOrder", s.rotationOrder)
                        put("rotationDaysCount", s.rotationDaysCount); put("colorHex", s.colorHex); put("isArchived", s.isArchived)
                    })
                }
            })
            put("leaves", JSONArray().apply {
                db.operationsDao().getAllLeavesRaw().forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id); put("employeeId", l.employeeId); put("dateIso", l.dateIso)
                        put("leaveType", l.leaveType.name); put("customCategoryName", l.customCategoryName)
                        put("isPaid", l.isPaid); put("startMinuteOfDay", l.startMinuteOfDay)
                        put("endMinuteOfDay", l.endMinuteOfDay); put("durationMinutes", l.durationMinutes)
                        put("deductsFromBalance", l.deductsFromBalance); put("reason", l.reason)
                        put("approvalStatus", l.approvalStatus.name)
                        put("createdAtEpochMillis", l.createdAtEpochMillis); put("updatedAtEpochMillis", l.updatedAtEpochMillis)
                        put("isArchived", l.isArchived)
                    })
                }
            })
            put("absences", JSONArray().apply {
                db.operationsDao().getAllAbsencesRaw().forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("employeeId", a.employeeId); put("dateIso", a.dateIso)
                        put("isFullDay", a.isFullDay); put("startMinuteOfDay", a.startMinuteOfDay)
                        put("endMinuteOfDay", a.endMinuteOfDay); put("durationMinutes", a.durationMinutes)
                        put("reason", a.reason); put("isApproved", a.isApproved)
                        put("createdAtEpochMillis", a.createdAtEpochMillis); put("updatedAtEpochMillis", a.updatedAtEpochMillis)
                        put("isArchived", a.isArchived)
                    })
                }
            })
            put("missions", JSONArray().apply {
                db.operationsDao().getAllMissionsRaw().forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id); put("employeeId", m.employeeId); put("dateIso", m.dateIso)
                        put("startMinuteOfDay", m.startMinuteOfDay); put("endMinuteOfDay", m.endMinuteOfDay)
                        put("crossesMidnight", m.crossesMidnight); put("durationMinutes", m.durationMinutes)
                        put("location", m.location); put("description", m.description)
                        put("allowanceMinorUnits", m.allowanceMinorUnits); put("approvalStatus", m.approvalStatus.name)
                        put("createdAtEpochMillis", m.createdAtEpochMillis); put("updatedAtEpochMillis", m.updatedAtEpochMillis)
                        put("isArchived", m.isArchived)
                    })
                }
            })
            put("holidays", JSONArray().apply {
                db.operationsDao().getAllHolidaysRaw().forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id); put("companyId", h.companyId); put("dateIso", h.dateIso)
                        put("title", h.title); put("category", h.category.name)
                        put("customWorkMultiplierBps", h.customWorkMultiplierBps)
                        put("countsAsPaidDayOff", h.countsAsPaidDayOff); put("isArchived", h.isArchived)
                    })
                }
            })
            put("payrollConfigs", JSONArray().apply {
                db.payrollDao().getAllConfigsRaw().forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("employeeId", p.employeeId); put("companyId", p.companyId)
                        put("name", p.name); put("effectiveFromIso", p.effectiveFromIso); put("effectiveToIso", p.effectiveToIso)
                        put("salaryBasis", p.salaryBasis.name); put("baseSalaryMinorUnits", p.baseSalaryMinorUnits)
                        put("housingAllowanceMinorUnits", p.housingAllowanceMinorUnits); put("foodAllowanceMinorUnits", p.foodAllowanceMinorUnits)
                        put("marriageAllowanceMinorUnits", p.marriageAllowanceMinorUnits)
                        put("childAllowancePerChildMinorUnits", p.childAllowancePerChildMinorUnits); put("childrenCount", p.childrenCount)
                        put("seniorityAllowanceMonthlyMinorUnits", p.seniorityAllowanceMonthlyMinorUnits)
                        put("responsibilityAllowanceMinorUnits", p.responsibilityAllowanceMinorUnits)
                        put("standardMonthlyDivisorMinutes", p.standardMonthlyDivisorMinutes); put("standardDailyMinutes", p.standardDailyMinutes)
                        put("dailyOvertimeThresholdMinutes", p.dailyOvertimeThresholdMinutes); put("dailyOvertimeLimitMinutes", p.dailyOvertimeLimitMinutes)
                        put("monthlyOvertimeLimitMinutes", p.monthlyOvertimeLimitMinutes); put("requireOvertimeApproval", p.requireOvertimeApproval)
                        put("overtimeMultiplierBps", p.overtimeMultiplierBps); put("overtimeMultiplierMode", p.overtimeMultiplierMode.name)
                        put("nightStartMinuteOfDay", p.nightStartMinuteOfDay); put("nightEndMinuteOfDay", p.nightEndMinuteOfDay)
                        put("nightMultiplierBps", p.nightMultiplierBps); put("nightMultiplierMode", p.nightMultiplierMode.name)
                        put("fridayMultiplierBps", p.fridayMultiplierBps); put("fridayMultiplierMode", p.fridayMultiplierMode.name)
                        put("officialHolidayMultiplierBps", p.officialHolidayMultiplierBps); put("officialHolidayMultiplierMode", p.officialHolidayMultiplierMode.name)
                        put("companyHolidayMultiplierBps", p.companyHolidayMultiplierBps); put("companyHolidayMultiplierMode", p.companyHolidayMultiplierMode.name)
                        put("personalHolidayMultiplierBps", p.personalHolidayMultiplierBps); put("personalHolidayMultiplierMode", p.personalHolidayMultiplierMode.name)
                        put("premiumStackingPolicy", p.premiumStackingPolicy.name)
                        put("employeeInsuranceRateBps", p.employeeInsuranceRateBps); put("employerInsuranceRateBps", p.employerInsuranceRateBps)
                        put("insuranceCeilingMinorUnits", p.insuranceCeilingMinorUnits)
                        put("insuranceTaxExemptionNumerator", p.insuranceTaxExemptionNumerator)
                        put("insuranceTaxExemptionDenominator", p.insuranceTaxExemptionDenominator)
                        put("includeHousingInInsurance", p.includeHousingInInsurance); put("includeFoodInInsurance", p.includeFoodInInsurance)
                        put("includeOvertimeInInsurance", p.includeOvertimeInInsurance)
                        put("monthlyTaxExemptionMinorUnits", p.monthlyTaxExemptionMinorUnits); put("taxBracketsJson", p.taxBracketsJson)
                        put("annualPaidLeaveAllowanceMinutes", p.annualPaidLeaveAllowanceMinutes)
                        put("createdAtEpochMillis", p.createdAtEpochMillis); put("updatedAtEpochMillis", p.updatedAtEpochMillis)
                        put("isArchived", p.isArchived)
                    })
                }
            })
            put("payrollCalculations", JSONArray().apply {
                db.payrollDao().getAllCalculationsRaw().forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("employeeId", c.employeeId); put("companyId", c.companyId)
                        put("configurationId", c.configurationId); put("jalaliYear", c.jalaliYear); put("jalaliMonth", c.jalaliMonth)
                        put("cutoffDateIso", c.cutoffDateIso); put("status", c.status.name)
                        put("requiredWorkMinutes", c.requiredWorkMinutes); put("actualWorkMinutes", c.actualWorkMinutes)
                        put("normalPayableMinutes", c.normalPayableMinutes); put("overtimeMinutes", c.overtimeMinutes)
                        put("nightWorkMinutes", c.nightWorkMinutes); put("fridayWorkMinutes", c.fridayWorkMinutes)
                        put("officialHolidayWorkMinutes", c.officialHolidayWorkMinutes); put("companyHolidayWorkMinutes", c.companyHolidayWorkMinutes)
                        put("paidLeaveMinutes", c.paidLeaveMinutes); put("unpaidLeaveMinutes", c.unpaidLeaveMinutes)
                        put("absenceMinutes", c.absenceMinutes); put("undertimeMinutes", c.undertimeMinutes); put("missionMinutes", c.missionMinutes)
                        put("basePayMinorUnits", c.basePayMinorUnits); put("allowancesTotalMinorUnits", c.allowancesTotalMinorUnits)
                        put("overtimePayMinorUnits", c.overtimePayMinorUnits); put("nightPremiumMinorUnits", c.nightPremiumMinorUnits)
                        put("fridayPremiumMinorUnits", c.fridayPremiumMinorUnits); put("holidayPremiumMinorUnits", c.holidayPremiumMinorUnits)
                        put("missionAllowanceMinorUnits", c.missionAllowanceMinorUnits); put("customEarningsMinorUnits", c.customEarningsMinorUnits)
                        put("grossSalaryMinorUnits", c.grossSalaryMinorUnits); put("employeeInsuranceMinorUnits", c.employeeInsuranceMinorUnits)
                        put("employerInsuranceMinorUnits", c.employerInsuranceMinorUnits); put("incomeTaxMinorUnits", c.incomeTaxMinorUnits)
                        put("loanDeductionMinorUnits", c.loanDeductionMinorUnits); put("advanceDeductionMinorUnits", c.advanceDeductionMinorUnits)
                        put("absenceUndertimeDeductionMinorUnits", c.absenceUndertimeDeductionMinorUnits)
                        put("customDeductionsMinorUnits", c.customDeductionsMinorUnits); put("totalDeductionsMinorUnits", c.totalDeductionsMinorUnits)
                        put("netSalaryMinorUnits", c.netSalaryMinorUnits); put("calculationTraceJson", c.calculationTraceJson)
                        put("warningsJson", c.warningsJson); put("calculatedAtEpochMillis", c.calculatedAtEpochMillis)
                        put("finalizedAtEpochMillis", c.finalizedAtEpochMillis)
                    })
                }
            })
            put("payrollSnapshots", JSONArray().apply {
                db.payrollDao().getAllSnapshotsRaw().forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id); put("payrollCalculationId", s.payrollCalculationId)
                        put("employeeId", s.employeeId); put("jalaliYear", s.jalaliYear); put("jalaliMonth", s.jalaliMonth)
                        put("versionNumber", s.versionNumber); put("statusAtSnapshot", s.statusAtSnapshot.name)
                        put("fullPayrollPayloadJson", s.fullPayrollPayloadJson); put("sha256Checksum", s.sha256Checksum)
                        put("overrideReason", s.overrideReason); put("createdAtEpochMillis", s.createdAtEpochMillis)
                    })
                }
            })
            put("loans", JSONArray().apply {
                db.payrollDao().getAllLoansRaw().forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id); put("employeeId", l.employeeId); put("title", l.title)
                        put("principalMinorUnits", l.principalMinorUnits); put("totalInstallments", l.totalInstallments)
                        put("paidInstallments", l.paidInstallments); put("monthlyInstallmentMinorUnits", l.monthlyInstallmentMinorUnits)
                        put("remainingBalanceMinorUnits", l.remainingBalanceMinorUnits); put("startJalaliYear", l.startJalaliYear)
                        put("startJalaliMonth", l.startJalaliMonth); put("paymentHistoryJson", l.paymentHistoryJson)
                        put("isSettled", l.isSettled); put("notes", l.notes)
                        put("createdAtEpochMillis", l.createdAtEpochMillis); put("updatedAtEpochMillis", l.updatedAtEpochMillis)
                        put("isArchived", l.isArchived)
                    })
                }
            })
            put("advances", JSONArray().apply {
                db.payrollDao().getAllAdvancesRaw().forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("employeeId", a.employeeId); put("title", a.title)
                        put("amountMinorUnits", a.amountMinorUnits); put("dateIso", a.dateIso)
                        put("targetJalaliYear", a.targetJalaliYear); put("targetJalaliMonth", a.targetJalaliMonth)
                        put("isDeducted", a.isDeducted); put("notes", a.notes)
                        put("createdAtEpochMillis", a.createdAtEpochMillis); put("isArchived", a.isArchived)
                    })
                }
            })
            put("allowances", JSONArray().apply {
                db.payrollDao().getAllAllowancesRaw().forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("employeeId", a.employeeId); put("title", a.title)
                        put("amountMinorUnits", a.amountMinorUnits); put("isRecurringMonthly", a.isRecurringMonthly)
                        put("targetJalaliYear", a.targetJalaliYear); put("targetJalaliMonth", a.targetJalaliMonth)
                        put("isInsurable", a.isInsurable); put("isTaxable", a.isTaxable)
                        put("effectiveFromIso", a.effectiveFromIso); put("effectiveToIso", a.effectiveToIso); put("isArchived", a.isArchived)
                    })
                }
            })
            put("deductions", JSONArray().apply {
                db.payrollDao().getAllDeductionsRaw().forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id); put("employeeId", d.employeeId); put("title", d.title)
                        put("amountMinorUnits", d.amountMinorUnits); put("isRecurringMonthly", d.isRecurringMonthly)
                        put("targetJalaliYear", d.targetJalaliYear); put("targetJalaliMonth", d.targetJalaliMonth)
                        put("effectiveFromIso", d.effectiveFromIso); put("effectiveToIso", d.effectiveToIso)
                        put("notes", d.notes); put("isArchived", d.isArchived)
                    })
                }
            })
            db.settingsAuditDao().getSettings()?.let { st ->
                put("settings", JSONObject().apply {
                    put("languageCode", st.languageCode); put("themeMode", st.themeMode)
                    put("accentColorHex", st.accentColorHex); put("currencyCode", st.currencyCode)
                    put("usePersianDigits", st.usePersianDigits); put("calendarType", st.calendarType)
                    put("use24HourTime", st.use24HourTime); put("fontScaleMultiplier", st.fontScaleMultiplier.toDouble())
                    put("activeEmployeeId", st.activeEmployeeId); put("activeCompanyId", st.activeCompanyId)
                    put("notificationsEnabled", st.notificationsEnabled)
                    put("clockInReminderMinuteOfDay", st.clockInReminderMinuteOfDay)
                    put("clockOutReminderMinuteOfDay", st.clockOutReminderMinuteOfDay)
                    put("autoBackupIntervalDays", st.autoBackupIntervalDays)
                    put("lastBackupEpochMillis", st.lastBackupEpochMillis)
                    put("updatedAtEpochMillis", st.updatedAtEpochMillis)
                })
            }
            put("auditLogs", JSONArray().apply {
                db.settingsAuditDao().getAllAuditLogsRaw().forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id); put("entityType", l.entityType); put("entityId", l.entityId)
                        put("action", l.action); put("previousPayloadJson", l.previousPayloadJson)
                        put("newPayloadJson", l.newPayloadJson); put("reason", l.reason)
                        put("timestampEpochMillis", l.timestampEpochMillis)
                    })
                }
            })
        }

        val dataString = dataObj.toString()
        val checksum = Formatters.sha256Hex(dataString)
        return JSONObject().apply {
            put("format", "MTSPRO_BACKUP")
            put("schemaVersion", 1)
            put("createdAtEpochMillis", System.currentTimeMillis())
            put("sha256", checksum)
            put("data", dataObj)
        }.toString()
    }

    suspend fun createBackupFile(password: String?): File {
        val raw = buildRawBackupJson()
        val encrypted = !password.isNullOrEmpty()
        val finalContent = if (encrypted) {
            AesGcmBackupCrypto.encrypt(raw, password.toCharArray())
        } else raw
        val ext = if (encrypted) "mtsbak.enc" else "mtsbak.json"
        val file = File(backupsDir, "backup_${System.currentTimeMillis()}.$ext")
        file.writeText(finalContent, Charsets.UTF_8)
        db.settingsAuditDao().getSettings()?.let { st ->
            db.settingsAuditDao().upsertSettings(st.copy(lastBackupEpochMillis = System.currentTimeMillis()))
        }
        return file
    }

    fun listBackupHistory(): List<BackupHistoryItem> {
        return backupsDir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                BackupHistoryItem(
                    fileName = f.name,
                    filePath = f.absolutePath,
                    sizeBytes = f.length(),
                    modifiedEpochMillis = f.lastModified(),
                    isEncrypted = f.name.endsWith(".enc")
                )
            } ?: emptyList()
    }

    fun previewBackup(rawFileContent: String, password: String?): BackupPreview {
        val isEnc = AesGcmBackupCrypto.isEncryptedEnvelope(rawFileContent)
        val plain = if (isEnc) {
            require(!password.isNullOrEmpty()) { "رمز عبور برای بازگشایی فایل پشتیبان رمزنگاری‌شده لازم است." }
            AesGcmBackupCrypto.decrypt(rawFileContent, password.toCharArray())
        } else rawFileContent

        val root = JSONObject(plain)
        require(root.optString("format") == "MTSPRO_BACKUP") { "فرمت فایل پشتیبان نامعتبر است." }
        val dataObj = root.getJSONObject("data")
        val storedSha = root.optString("sha256", "")
        val computedSha = Formatters.sha256Hex(dataObj.toString())
        val checksumValid = storedSha.isNotBlank() && storedSha == computedSha

        return BackupPreview(
            createdAtEpochMillis = root.optLong("createdAtEpochMillis", 0L),
            isEncrypted = isEnc,
            companiesCount = dataObj.optJSONArray("companies")?.length() ?: 0,
            employeesCount = dataObj.optJSONArray("employees")?.length() ?: 0,
            attendanceDaysCount = dataObj.optJSONArray("attendanceDays")?.length() ?: 0,
            workSessionsCount = dataObj.optJSONArray("workSessions")?.length() ?: 0,
            leavesCount = dataObj.optJSONArray("leaves")?.length() ?: 0,
            missionsCount = dataObj.optJSONArray("missions")?.length() ?: 0,
            payrollSnapshotsCount = dataObj.optJSONArray("payrollSnapshots")?.length() ?: 0,
            loansCount = dataObj.optJSONArray("loans")?.length() ?: 0,
            checksumValid = checksumValid,
            rawPayloadJson = plain
        )
    }

    suspend fun restoreFromVerifiedPreview(preview: BackupPreview) {
        require(preview.checksumValid) { "Checksum فایل پشتیبان نامعتبر است؛ بازیابی لغو شد." }
        // Safety rule: ALWAYS take a pre-restore backup before touching active DB!
        val safetyFile = File(backupsDir, "pre_restore_${System.currentTimeMillis()}.mtsbak.json")
        safetyFile.writeText(buildRawBackupJson(), Charsets.UTF_8)

        val data = JSONObject(preview.rawPayloadJson).getJSONObject("data")

        db.withTransaction {
            // Upsert in FK dependency order without destructive wipe so historical snapshots persist safely
            fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
            fun JSONObject.optIntOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
            fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)

            data.optJSONArray("companies")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    CompanyEntity(
                        id = o.getString("id"), name = o.getString("name"),
                        registrationCode = o.optStringOrNull("registrationCode"),
                        taxCode = o.optStringOrNull("taxCode"), address = o.optStringOrNull("address"),
                        phone = o.optStringOrNull("phone"), logoUri = o.optStringOrNull("logoUri"),
                        defaultCurrency = o.optString("defaultCurrency", "IRR"),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.organizationDao().upsertCompanies(list)
            }
            data.optJSONArray("employees")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    EmployeeEntity(
                        id = o.getString("id"), companyId = o.getString("companyId"),
                        fullName = o.getString("fullName"), employeeNumber = o.getString("employeeNumber"),
                        nationalId = o.optStringOrNull("nationalId"),
                        insuranceNumber = o.optStringOrNull("insuranceNumber"),
                        birthDateJalali = o.optStringOrNull("birthDateJalali"),
                        bankAccountNumber = o.optStringOrNull("bankAccountNumber"),
                        position = o.getString("position"),
                        employerName = o.optStringOrNull("employerName"),
                        employmentStartDateIso = o.getString("employmentStartDateIso"),
                        activeWorkScheduleId = o.optStringOrNull("activeWorkScheduleId"),
                        activePayrollConfigId = o.optStringOrNull("activePayrollConfigId"),
                        isPrimaryProfile = o.optBoolean("isPrimaryProfile", true),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.organizationDao().upsertEmployees(list)
            }
            data.optJSONArray("workSchedules")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    WorkScheduleEntity(
                        id = o.getString("id"), companyId = o.getString("companyId"), name = o.getString("name"),
                        effectiveFromIso = o.getString("effectiveFromIso"), effectiveToIso = o.optStringOrNull("effectiveToIso"),
                        workingDaysBitmask = o.getInt("workingDaysBitmask"), fridayIsWorkingDay = o.optBoolean("fridayIsWorkingDay", false),
                        defaultStartMinuteOfDay = o.getInt("defaultStartMinuteOfDay"), defaultEndMinuteOfDay = o.getInt("defaultEndMinuteOfDay"),
                        defaultRequiredDailyMinutes = o.getInt("defaultRequiredDailyMinutes"),
                        thursdayEndMinuteOfDay = o.optIntOrNull("thursdayEndMinuteOfDay"),
                        weekdayRuleJson = o.optString("weekdayRuleJson", "{}"),
                        isFlexibleArrival = o.optBoolean("isFlexibleArrival", false),
                        lateGraceMinutes = o.optInt("lateGraceMinutes", 0),
                        earlyDepartureGraceMinutes = o.optInt("earlyDepartureGraceMinutes", 0),
                        autoBreakMinutes = o.optInt("autoBreakMinutes", 0),
                        autoBreakThresholdMinutes = o.optInt("autoBreakThresholdMinutes", 360),
                        isAutoBreakPaid = o.optBoolean("isAutoBreakPaid", false),
                        isRotatingShift = o.optBoolean("isRotatingShift", false),
                        isTemporaryOverride = o.optBoolean("isTemporaryOverride", false),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.scheduleDao().upsertSchedules(list)
            }
            data.optJSONArray("attendanceDays")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AttendanceDayEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), companyId = o.getString("companyId"),
                        dateIso = o.getString("dateIso"), jalaliDateText = o.getString("jalaliDateText"),
                        scheduleIdSnapshot = o.optStringOrNull("scheduleIdSnapshot"),
                        shiftIdSnapshot = o.optStringOrNull("shiftIdSnapshot"),
                        status = DayStatus.valueOf(o.getString("status")),
                        requiredWorkMinutes = o.getInt("requiredWorkMinutes"),
                        manualOverrideRequiredMinutes = o.optIntOrNull("manualOverrideRequiredMinutes"),
                        approvedOvertimeMinutes = o.optIntOrNull("approvedOvertimeMinutes"),
                        isManualStatusOverride = o.optBoolean("isManualStatusOverride", false),
                        notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.attendanceDao().upsertDays(list)
            }
            data.optJSONArray("workSessions")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    WorkSessionEntity(
                        id = o.getString("id"), attendanceDayId = o.getString("attendanceDayId"),
                        employeeId = o.getString("employeeId"), startEpochMillis = o.getLong("startEpochMillis"),
                        endEpochMillis = o.optLongOrNull("endEpochMillis"),
                        crossesMidnight = o.optBoolean("crossesMidnight", false),
                        isOpen = o.optBoolean("isOpen", false),
                        source = SessionSource.valueOf(o.optString("source", "MANUAL_ENTRY")),
                        shiftId = o.optStringOrNull("shiftId"), notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.attendanceDao().upsertSessions(list)
            }
            data.optJSONArray("breaks")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    BreakEntity(
                        id = o.getString("id"), workSessionId = o.getString("workSessionId"),
                        attendanceDayId = o.getString("attendanceDayId"),
                        startEpochMillis = o.getLong("startEpochMillis"),
                        endEpochMillis = o.optLongOrNull("endEpochMillis"),
                        isPaidBreak = o.optBoolean("isPaidBreak", false),
                        isAutomatic = o.optBoolean("isAutomatic", false),
                        isOpen = o.optBoolean("isOpen", false), notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.attendanceDao().upsertBreaks(list)
            }
            data.optJSONArray("leaves")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    LeaveEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), dateIso = o.getString("dateIso"),
                        leaveType = LeaveType.valueOf(o.getString("leaveType")),
                        customCategoryName = o.optStringOrNull("customCategoryName"),
                        isPaid = o.getBoolean("isPaid"),
                        startMinuteOfDay = o.optIntOrNull("startMinuteOfDay"),
                        endMinuteOfDay = o.optIntOrNull("endMinuteOfDay"),
                        durationMinutes = o.getInt("durationMinutes"),
                        deductsFromBalance = o.optBoolean("deductsFromBalance", true),
                        reason = o.optString("reason", ""),
                        approvalStatus = ApprovalStatus.valueOf(o.optString("approvalStatus", "APPROVED")),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.operationsDao().upsertLeaves(list)
            }
            data.optJSONArray("absences")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AbsenceEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), dateIso = o.getString("dateIso"),
                        isFullDay = o.getBoolean("isFullDay"),
                        startMinuteOfDay = o.optIntOrNull("startMinuteOfDay"),
                        endMinuteOfDay = o.optIntOrNull("endMinuteOfDay"),
                        durationMinutes = o.getInt("durationMinutes"),
                        reason = o.optString("reason", ""),
                        isApproved = o.optBoolean("isApproved", false),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.operationsDao().upsertAbsences(list)
            }
            data.optJSONArray("missions")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    MissionEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), dateIso = o.getString("dateIso"),
                        startMinuteOfDay = o.getInt("startMinuteOfDay"), endMinuteOfDay = o.getInt("endMinuteOfDay"),
                        crossesMidnight = o.optBoolean("crossesMidnight", false),
                        durationMinutes = o.getInt("durationMinutes"), location = o.getString("location"),
                        description = o.optString("description", ""),
                        allowanceMinorUnits = o.optLong("allowanceMinorUnits", 0L),
                        approvalStatus = ApprovalStatus.valueOf(o.optString("approvalStatus", "APPROVED")),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.operationsDao().upsertMissions(list)
            }
            data.optJSONArray("holidays")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    HolidayEntity(
                        id = o.getString("id"), companyId = o.optStringOrNull("companyId"),
                        dateIso = o.getString("dateIso"), title = o.getString("title"),
                        category = HolidayCategory.valueOf(o.getString("category")),
                        customWorkMultiplierBps = o.optIntOrNull("customWorkMultiplierBps"),
                        countsAsPaidDayOff = o.optBoolean("countsAsPaidDayOff", true),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.operationsDao().upsertHolidays(list)
            }
            data.optJSONArray("payrollConfigs")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    PayrollConfigurationEntity(
                        id = o.getString("id"),
                        employeeId = o.getString("employeeId"),
                        companyId = o.getString("companyId"),
                        name = o.optString("name", "تنظیمات حقوق"),
                        effectiveFromIso = o.optString("effectiveFromIso", "2020-01-01"),
                        effectiveToIso = o.optStringOrNull("effectiveToIso"),
                        salaryBasis = runCatching { SalaryBasis.valueOf(o.optString("salaryBasis", "MONTHLY")) }.getOrDefault(SalaryBasis.MONTHLY),
                        baseSalaryMinorUnits = o.optLong("baseSalaryMinorUnits", 0L),
                        housingAllowanceMinorUnits = o.optLong("housingAllowanceMinorUnits", 0L),
                        foodAllowanceMinorUnits = o.optLong("foodAllowanceMinorUnits", 0L),
                        marriageAllowanceMinorUnits = o.optLong("marriageAllowanceMinorUnits", 0L),
                        childAllowancePerChildMinorUnits = o.optLong("childAllowancePerChildMinorUnits", 0L),
                        childrenCount = o.optInt("childrenCount", 0),
                        seniorityAllowanceMonthlyMinorUnits = o.optLong("seniorityAllowanceMonthlyMinorUnits", 0L),
                        responsibilityAllowanceMinorUnits = o.optLong("responsibilityAllowanceMinorUnits", 0L),
                        standardMonthlyDivisorMinutes = o.optInt("standardMonthlyDivisorMinutes", 13200),
                        standardDailyMinutes = o.optInt("standardDailyMinutes", 440),
                        dailyOvertimeThresholdMinutes = o.optInt("dailyOvertimeThresholdMinutes", 440),
                        dailyOvertimeLimitMinutes = o.optInt("dailyOvertimeLimitMinutes", 240),
                        monthlyOvertimeLimitMinutes = o.optInt("monthlyOvertimeLimitMinutes", 4800),
                        requireOvertimeApproval = o.optBoolean("requireOvertimeApproval", false),
                        overtimeMultiplierBps = o.optInt("overtimeMultiplierBps", 14000),
                        overtimeMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("overtimeMultiplierMode", "TOTAL_COMPENSATION")) }.getOrDefault(MultiplierMode.TOTAL_COMPENSATION),
                        nightStartMinuteOfDay = o.optInt("nightStartMinuteOfDay", 22 * 60),
                        nightEndMinuteOfDay = o.optInt("nightEndMinuteOfDay", 6 * 60),
                        nightMultiplierBps = o.optInt("nightMultiplierBps", 3500),
                        nightMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("nightMultiplierMode", "ADDITIONAL_PREMIUM")) }.getOrDefault(MultiplierMode.ADDITIONAL_PREMIUM),
                        fridayMultiplierBps = o.optInt("fridayMultiplierBps", 4000),
                        fridayMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("fridayMultiplierMode", "ADDITIONAL_PREMIUM")) }.getOrDefault(MultiplierMode.ADDITIONAL_PREMIUM),
                        officialHolidayMultiplierBps = o.optInt("officialHolidayMultiplierBps", 14000),
                        officialHolidayMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("officialHolidayMultiplierMode", "TOTAL_COMPENSATION")) }.getOrDefault(MultiplierMode.TOTAL_COMPENSATION),
                        companyHolidayMultiplierBps = o.optInt("companyHolidayMultiplierBps", 10000),
                        companyHolidayMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("companyHolidayMultiplierMode", "TOTAL_COMPENSATION")) }.getOrDefault(MultiplierMode.TOTAL_COMPENSATION),
                        personalHolidayMultiplierBps = o.optInt("personalHolidayMultiplierBps", 10000),
                        personalHolidayMultiplierMode = runCatching { MultiplierMode.valueOf(o.optString("personalHolidayMultiplierMode", "TOTAL_COMPENSATION")) }.getOrDefault(MultiplierMode.TOTAL_COMPENSATION),
                        premiumStackingPolicy = runCatching { PremiumStackingPolicy.valueOf(o.optString("premiumStackingPolicy", "ADDITIVE")) }.getOrDefault(PremiumStackingPolicy.ADDITIVE),
                        employeeInsuranceRateBps = o.optInt("employeeInsuranceRateBps", 700),
                        employerInsuranceRateBps = o.optInt("employerInsuranceRateBps", 2300),
                        insuranceCeilingMinorUnits = o.optLong("insuranceCeilingMinorUnits", 0L),
                        insuranceTaxExemptionNumerator = o.optInt("insuranceTaxExemptionNumerator", 7),
                        insuranceTaxExemptionDenominator = o.optInt("insuranceTaxExemptionDenominator", 7).coerceAtLeast(1),
                        includeHousingInInsurance = o.optBoolean("includeHousingInInsurance", true),
                        includeFoodInInsurance = o.optBoolean("includeFoodInInsurance", true),
                        includeOvertimeInInsurance = o.optBoolean("includeOvertimeInInsurance", true),
                        monthlyTaxExemptionMinorUnits = o.optLong("monthlyTaxExemptionMinorUnits", 0L),
                        taxBracketsJson = o.optString("taxBracketsJson", PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON)
                            .ifBlank { PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON },
                        annualPaidLeaveAllowanceMinutes = o.optInt("annualPaidLeaveAllowanceMinutes", 26 * 440),
                        createdAtEpochMillis = o.optLong("createdAtEpochMillis", System.currentTimeMillis()),
                        updatedAtEpochMillis = o.optLong("updatedAtEpochMillis", System.currentTimeMillis()),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.payrollDao().upsertConfigs(list)
            }
            data.optJSONArray("loans")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    LoanEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), title = o.getString("title"),
                        principalMinorUnits = o.getLong("principalMinorUnits"),
                        totalInstallments = o.getInt("totalInstallments"),
                        paidInstallments = o.optInt("paidInstallments", 0),
                        monthlyInstallmentMinorUnits = o.getLong("monthlyInstallmentMinorUnits"),
                        remainingBalanceMinorUnits = o.getLong("remainingBalanceMinorUnits"),
                        startJalaliYear = o.getInt("startJalaliYear"), startJalaliMonth = o.getInt("startJalaliMonth"),
                        paymentHistoryJson = o.optString("paymentHistoryJson", "[]"),
                        isSettled = o.optBoolean("isSettled", false), notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        updatedAtEpochMillis = o.getLong("updatedAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.payrollDao().upsertLoans(list)
            }
            data.optJSONArray("advances")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AdvanceEntity(
                        id = o.getString("id"), employeeId = o.getString("employeeId"), title = o.getString("title"),
                        amountMinorUnits = o.getLong("amountMinorUnits"), dateIso = o.getString("dateIso"),
                        targetJalaliYear = o.getInt("targetJalaliYear"), targetJalaliMonth = o.getInt("targetJalaliMonth"),
                        isDeducted = o.optBoolean("isDeducted", false), notes = o.optString("notes", ""),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.payrollDao().upsertAdvances(list)
            }
            data.optJSONArray("shifts")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ShiftEntity(
                        id = o.getString("id"),
                        workScheduleId = o.getString("workScheduleId"),
                        name = o.getString("name"),
                        startMinuteOfDay = o.getInt("startMinuteOfDay"),
                        endMinuteOfDay = o.getInt("endMinuteOfDay"),
                        crossesMidnight = o.optBoolean("crossesMidnight", false),
                        requiredMinutes = o.getInt("requiredMinutes"),
                        isNightShift = o.optBoolean("isNightShift", false),
                        rotationOrder = o.optInt("rotationOrder", 0),
                        rotationDaysCount = o.optInt("rotationDaysCount", 7),
                        colorHex = o.optString("colorHex", "#2563EB"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.scheduleDao().upsertShifts(list)
            }
            data.optJSONArray("allowances")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AllowanceEntity(
                        id = o.getString("id"),
                        employeeId = o.getString("employeeId"),
                        title = o.getString("title"),
                        amountMinorUnits = o.getLong("amountMinorUnits"),
                        isRecurringMonthly = o.optBoolean("isRecurringMonthly", true),
                        targetJalaliYear = o.optIntOrNull("targetJalaliYear"),
                        targetJalaliMonth = o.optIntOrNull("targetJalaliMonth"),
                        isInsurable = o.optBoolean("isInsurable", true),
                        isTaxable = o.optBoolean("isTaxable", true),
                        effectiveFromIso = o.getString("effectiveFromIso"),
                        effectiveToIso = o.optStringOrNull("effectiveToIso"),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.payrollDao().upsertAllowances(list)
            }
            data.optJSONArray("deductions")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    DeductionEntity(
                        id = o.getString("id"),
                        employeeId = o.getString("employeeId"),
                        title = o.getString("title"),
                        amountMinorUnits = o.getLong("amountMinorUnits"),
                        isRecurringMonthly = o.optBoolean("isRecurringMonthly", false),
                        targetJalaliYear = o.optIntOrNull("targetJalaliYear"),
                        targetJalaliMonth = o.optIntOrNull("targetJalaliMonth"),
                        effectiveFromIso = o.getString("effectiveFromIso"),
                        effectiveToIso = o.optStringOrNull("effectiveToIso"),
                        notes = o.optString("notes", ""),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                }
                db.payrollDao().upsertDeductions(list)
            }
            data.optJSONArray("payrollCalculations")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    PayrollCalculationEntity(
                        id = o.getString("id"),
                        employeeId = o.getString("employeeId"),
                        companyId = o.getString("companyId"),
                        configurationId = o.getString("configurationId"),
                        jalaliYear = o.getInt("jalaliYear"),
                        jalaliMonth = o.getInt("jalaliMonth"),
                        cutoffDateIso = o.getString("cutoffDateIso"),
                        status = runCatching { PayrollStatus.valueOf(o.optString("status", "PROVISIONAL")) }.getOrDefault(PayrollStatus.PROVISIONAL),
                        requiredWorkMinutes = o.optInt("requiredWorkMinutes", 0),
                        actualWorkMinutes = o.optInt("actualWorkMinutes", 0),
                        normalPayableMinutes = o.optInt("normalPayableMinutes", 0),
                        overtimeMinutes = o.optInt("overtimeMinutes", 0),
                        nightWorkMinutes = o.optInt("nightWorkMinutes", 0),
                        fridayWorkMinutes = o.optInt("fridayWorkMinutes", 0),
                        officialHolidayWorkMinutes = o.optInt("officialHolidayWorkMinutes", 0),
                        companyHolidayWorkMinutes = o.optInt("companyHolidayWorkMinutes", 0),
                        paidLeaveMinutes = o.optInt("paidLeaveMinutes", 0),
                        unpaidLeaveMinutes = o.optInt("unpaidLeaveMinutes", 0),
                        absenceMinutes = o.optInt("absenceMinutes", 0),
                        undertimeMinutes = o.optInt("undertimeMinutes", 0),
                        missionMinutes = o.optInt("missionMinutes", 0),
                        basePayMinorUnits = o.optLong("basePayMinorUnits", 0L),
                        allowancesTotalMinorUnits = o.optLong("allowancesTotalMinorUnits", 0L),
                        overtimePayMinorUnits = o.optLong("overtimePayMinorUnits", 0L),
                        nightPremiumMinorUnits = o.optLong("nightPremiumMinorUnits", 0L),
                        fridayPremiumMinorUnits = o.optLong("fridayPremiumMinorUnits", 0L),
                        holidayPremiumMinorUnits = o.optLong("holidayPremiumMinorUnits", 0L),
                        missionAllowanceMinorUnits = o.optLong("missionAllowanceMinorUnits", 0L),
                        customEarningsMinorUnits = o.optLong("customEarningsMinorUnits", 0L),
                        grossSalaryMinorUnits = o.optLong("grossSalaryMinorUnits", 0L),
                        employeeInsuranceMinorUnits = o.optLong("employeeInsuranceMinorUnits", 0L),
                        employerInsuranceMinorUnits = o.optLong("employerInsuranceMinorUnits", 0L),
                        incomeTaxMinorUnits = o.optLong("incomeTaxMinorUnits", 0L),
                        loanDeductionMinorUnits = o.optLong("loanDeductionMinorUnits", 0L),
                        advanceDeductionMinorUnits = o.optLong("advanceDeductionMinorUnits", 0L),
                        absenceUndertimeDeductionMinorUnits = o.optLong("absenceUndertimeDeductionMinorUnits", 0L),
                        customDeductionsMinorUnits = o.optLong("customDeductionsMinorUnits", 0L),
                        totalDeductionsMinorUnits = o.optLong("totalDeductionsMinorUnits", 0L),
                        netSalaryMinorUnits = o.optLong("netSalaryMinorUnits", 0L),
                        calculationTraceJson = o.optString("calculationTraceJson", "[]"),
                        warningsJson = o.optString("warningsJson", "[]"),
                        calculatedAtEpochMillis = o.optLong("calculatedAtEpochMillis", System.currentTimeMillis()),
                        finalizedAtEpochMillis = o.optLongOrNull("finalizedAtEpochMillis")
                    )
                }
                db.payrollDao().upsertPayrollCalculations(list)
            }
            data.optJSONArray("payrollSnapshots")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    PayrollSnapshotEntity(
                        id = o.getString("id"), payrollCalculationId = o.getString("payrollCalculationId"),
                        employeeId = o.getString("employeeId"), jalaliYear = o.getInt("jalaliYear"),
                        jalaliMonth = o.getInt("jalaliMonth"), versionNumber = o.getInt("versionNumber"),
                        statusAtSnapshot = PayrollStatus.valueOf(o.getString("statusAtSnapshot")),
                        fullPayrollPayloadJson = o.getString("fullPayrollPayloadJson"),
                        sha256Checksum = o.getString("sha256Checksum"),
                        overrideReason = o.optStringOrNull("overrideReason"),
                        createdAtEpochMillis = o.getLong("createdAtEpochMillis")
                    )
                }
                db.payrollDao().upsertSnapshots(list)
            }
            data.optJSONObject("settings")?.let { st ->
                db.settingsAuditDao().upsertSettings(
                    ApplicationSettingsEntity(
                        id = 1,
                        languageCode = st.optString("languageCode", "fa"),
                        themeMode = st.optString("themeMode", "DARK"),
                        accentColorHex = st.optString("accentColorHex", "#2B82FF"),
                        currencyCode = st.optString("currencyCode", "IRR"),
                        usePersianDigits = st.optBoolean("usePersianDigits", true),
                        calendarType = st.optString("calendarType", "JALALI"),
                        use24HourTime = st.optBoolean("use24HourTime", true),
                        fontScaleMultiplier = st.optDouble("fontScaleMultiplier", 1.0).toFloat(),
                        activeEmployeeId = st.optStringOrNull("activeEmployeeId"),
                        activeCompanyId = st.optStringOrNull("activeCompanyId"),
                        notificationsEnabled = st.optBoolean("notificationsEnabled", true),
                        clockInReminderMinuteOfDay = st.optIntOrNull("clockInReminderMinuteOfDay"),
                        clockOutReminderMinuteOfDay = st.optIntOrNull("clockOutReminderMinuteOfDay"),
                        autoBackupIntervalDays = st.optInt("autoBackupIntervalDays", 7),
                        lastBackupEpochMillis = st.optLongOrNull("lastBackupEpochMillis"),
                        updatedAtEpochMillis = st.optLong("updatedAtEpochMillis", System.currentTimeMillis())
                    )
                )
            }
            data.optJSONArray("auditLogs")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AuditLogEntity(
                        id = o.getString("id"),
                        entityType = o.getString("entityType"),
                        entityId = o.getString("entityId"),
                        action = o.getString("action"),
                        previousPayloadJson = o.optStringOrNull("previousPayloadJson"),
                        newPayloadJson = o.optStringOrNull("newPayloadJson"),
                        reason = o.optStringOrNull("reason"),
                        timestampEpochMillis = o.optLong("timestampEpochMillis", System.currentTimeMillis())
                    )
                }
                db.settingsAuditDao().upsertAuditLogs(list)
            }
            db.settingsAuditDao().insertAuditLog(
                AuditLogEntity(
                    id = Formatters.newId(),
                    entityType = "DATABASE",
                    entityId = "ALL",
                    action = "RESTORE",
                    reason = "Restored from verified backup (pre-restore backup saved: ${safetyFile.name})",
                    timestampEpochMillis = System.currentTimeMillis()
                )
            )
        }
    }
}
