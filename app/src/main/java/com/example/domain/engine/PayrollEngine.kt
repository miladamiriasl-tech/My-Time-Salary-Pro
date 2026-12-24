package com.example.domain.engine

import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import com.example.core.database.dao.AttendanceDayWithSessions
import com.example.core.database.entity.*
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger

data class TaxBracket(
    val fromMinorUnits: Long = 0L,
    val upToMinorUnits: Long?, // null means infinity (top bracket)
    val rateBps: Int           // basis points: 1000 = 10%
)

data class TaxBracketBreakdown(
    val fromMinorUnits: Long,
    val upToMinorUnits: Long?,
    val rateBps: Int,
    val taxableSliceMinorUnits: Long,
    val taxAmountMinorUnits: Long
)

data class TaxTableResult(
    val employeeCode: String,
    val employeeName: String,
    val grossTaxableEarningsMinorUnits: Long,
    val insuranceExemptionNumerator: Int,
    val insuranceExemptionDenominator: Int,
    val insuranceExemptionMinorUnits: Long,
    val taxableIncomeAfterExemptionMinorUnits: Long,
    val brackets: List<TaxBracketBreakdown>,
    val totalTaxMinorUnits: Long
)

data class DecreeSummary(
    val monthLengthDays: Int,
    val effectiveWorkedDays: Int,
    val dailyBaseSalaryMinorUnits: Long,
    val monthlyBaseSalaryMinorUnits: Long,
    val foodAndHousingMinorUnits: Long,
    val marriageAllowanceMinorUnits: Long,
    val childAllowanceMinorUnits: Long,
    val seniorityMonthlyMinorUnits: Long,
    val responsibilityAllowanceMinorUnits: Long,
    val hourlyOvertimeRateMinorUnits: Long,
    val hourlyHolidayRateMinorUnits: Long,
    val hourlyMissionRateMinorUnits: Long,
    val totalDecreeMonthlyMinorUnits: Long,
    val dailyEffectivePayMinorUnits: Long
)

data class PayrollTraceLine(
    val key: String,
    val labelFa: String,
    val labelEn: String,
    val formula: String,
    val amountMinorUnits: Long
)

data class PayrollInput(
    val employeeId: String,
    val companyId: String,
    val employeeCode: String = "",
    val employeeName: String = "",
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val cutoffDate: SimpleDate,
    val config: PayrollConfigurationEntity,
    val schedule: WorkScheduleEntity?,
    val days: List<AttendanceDayWithSessions>,
    val leaves: List<LeaveEntity>,
    val absences: List<AbsenceEntity>,
    val missions: List<MissionEntity>,
    val holidays: List<HolidayEntity>,
    val activeLoans: List<LoanEntity>,
    val monthAdvances: List<AdvanceEntity>,
    val allowances: List<AllowanceEntity>,
    val deductions: List<DeductionEntity>,
    val status: PayrollStatus = PayrollStatus.PROVISIONAL,
    val existingId: String? = null
)

data class PayrollComputationResult(
    val entity: PayrollCalculationEntity,
    val decree: DecreeSummary,
    val taxTable: TaxTableResult,
    val trace: List<PayrollTraceLine>,
    val warnings: List<String>,
    val futureDaysCount: Int,
    val unclassifiedPastDaysCount: Int
)

/**
 * Deterministic payroll engine using integer monetary units (Long) and integer minutes (Int).
 * Prevents floating-point rounding drift and never penalizes future days or unclassified days.
 */
object PayrollEngine {

    private const val BPS_BASE = 10_000L

    /**
     * Parses the tax table JSON. Blank / empty array means "no custom table yet" and returns
     * an empty list, while malformed JSON throws instead of silently pretending there is no tax.
     */
    fun parseTaxBrackets(json: String): List<TaxBracket> {
        val trimmed = json.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        val arr = JSONArray(trimmed)
        if (arr.length() == 0) return emptyList()
        var rollingFrom = 0L
        val result = ArrayList<TaxBracket>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val upTo = if (obj.isNull("upToMinorUnits")) null else obj.getLong("upToMinorUnits")
            val from = if (obj.has("fromMinorUnits") && !obj.isNull("fromMinorUnits")) {
                obj.getLong("fromMinorUnits")
            } else {
                rollingFrom
            }
            result.add(TaxBracket(fromMinorUnits = from, upToMinorUnits = upTo, rateBps = obj.getInt("rateBps")))
            if (upTo != null && upTo < Long.MAX_VALUE) rollingFrom = upTo + 1L
        }
        return result
    }

    fun serializeTaxBrackets(brackets: List<TaxBracket>): String {
        val arr = JSONArray()
        brackets.forEach { b ->
            arr.put(JSONObject().apply {
                put("fromMinorUnits", b.fromMinorUnits)
                if (b.upToMinorUnits == null) put("upToMinorUnits", JSONObject.NULL)
                else put("upToMinorUnits", b.upToMinorUnits)
                put("rateBps", b.rateBps)
            })
        }
        return arr.toString()
    }

    fun validateTaxBrackets(brackets: List<TaxBracket>): List<String> {
        val errors = mutableListOf<String>()
        var prevMax: Long? = null
        var sawOpenEnded = false
        if (brackets.isNotEmpty() && brackets.first().fromMinorUnits != 0L) {
            errors.add("اولین پله مالیاتی باید از صفر شروع شود.")
        }
        for ((index, b) in brackets.withIndex()) {
            val row = index + 1
            if (sawOpenEnded) {
                errors.add("پله مالیاتی $row پس از پله نامحدود قرار گرفته است.")
            }
            if (b.rateBps !in 0..10_000) {
                errors.add("نرخ پله مالیاتی $row خارج از بازه ۰ تا ۱۰۰٪ است.")
            }
            if (b.fromMinorUnits < 0L) {
                errors.add("ابتداي پله مالیاتی $row نمی‌تواند منفی باشد.")
            }
            val previous = prevMax
            if (previous != null && (previous == Long.MAX_VALUE || b.fromMinorUnits != previous + 1L)) {
                errors.add("پله مالیاتی $row باید دقیقاً بعد از سقف پله قبلی شروع شود (بدون فاصله یا هم‌پوشانی).")
            }
            val upTo = b.upToMinorUnits
            if (upTo == null) {
                sawOpenEnded = true
            } else {
                if (upTo < b.fromMinorUnits) {
                    errors.add("سقف پله مالیاتی $row (${upTo}) کمتر از ابتدای همان پله (${b.fromMinorUnits}) است.")
                }
                if (previous != null && upTo <= previous) {
                    errors.add("سقف پله مالیاتی $row باید بزرگ‌تر از پله قبلی باشد.")
                }
                prevMax = upTo
            }
        }
        return errors
    }

    fun additionalPremiumBps(multiplierBps: Int, mode: MultiplierMode): Long {
        return when (mode) {
            MultiplierMode.ADDITIONAL_PREMIUM -> multiplierBps.toLong().coerceAtLeast(0L)
            MultiplierMode.TOTAL_COMPENSATION -> (multiplierBps.toLong() - BPS_BASE).coerceAtLeast(0L)
        }
    }

    private fun mulDivRoundHalfUp(value: Long, numerator: Long, denominator: Long): Long {
        if (denominator <= 0L || value == 0L || numerator == 0L) return 0L
        val prod = BigInteger.valueOf(value).multiply(BigInteger.valueOf(numerator))
        val den = BigInteger.valueOf(denominator)
        val divRem = prod.divideAndRemainder(den)
        val absRemTimes2 = divRem[1].abs().multiply(BigInteger.valueOf(2L))
        return if (absRemTimes2 >= den) {
            divRem[0].add(BigInteger.valueOf(if (prod.signum() >= 0) 1L else -1L)).toLong()
        } else {
            divRem[0].toLong()
        }
    }

    fun calculate(input: PayrollInput): PayrollComputationResult {
        val cfg = input.config
        val bounds = JalaliCalendarEngine.monthBounds(input.jalaliYear, input.jalaliMonth)
        val monthLen = bounds.lengthDays
        val warnings = mutableListOf<String>()
        val trace = mutableListOf<PayrollTraceLine>()

        // Tax brackets (use default 1405 table if empty or malformed, and never silently drop tax)
        val configuredBracketsJson = cfg.taxBracketsJson.trim()
        val useDefaultTable = configuredBracketsJson.isEmpty() || configuredBracketsJson == "[]"
        val sourceJson = if (useDefaultTable) PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON else configuredBracketsJson
        var brackets = runCatching { parseTaxBrackets(sourceJson) }.getOrElse { error ->
            warnings.add("جدول مالیات ذخیره‌شده نامعتبر است (${error.message ?: "JSON error"}); جدول پیش‌فرض ۱۴۰۵ اعمال شد.")
            runCatching { parseTaxBrackets(PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON) }.getOrDefault(emptyList())
        }
        var bracketErrors = validateTaxBrackets(brackets)
        if (bracketErrors.isNotEmpty() && !useDefaultTable) {
            warnings.addAll(bracketErrors)
            warnings.add("جدول مالیات سفارشی معتبر نبود؛ جدول پیش‌فرض ۱۴۰۵ اعمال شد.")
            brackets = runCatching { parseTaxBrackets(PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON) }.getOrDefault(emptyList())
            bracketErrors = validateTaxBrackets(brackets)
        }
        if (bracketErrors.isNotEmpty()) {
            warnings.addAll(bracketErrors)
        }

        // Compute exact rate denominator without premature integer truncation
        val divisorMinutes = when (cfg.salaryBasis) {
            SalaryBasis.MONTHLY -> cfg.standardMonthlyDivisorMinutes.coerceAtLeast(60).toLong()
            SalaryBasis.DAILY -> cfg.standardDailyMinutes.coerceAtLeast(60).toLong()
            SalaryBasis.HOURLY -> 60L
        }
        val monthlyDivisorMinutes = cfg.standardMonthlyDivisorMinutes.coerceAtLeast(60).toLong()

        fun moneyForMinutes(minutes: Int, rateBps: Long): Long {
            if (minutes <= 0 || rateBps <= 0L || cfg.baseSalaryMinorUnits <= 0L) return 0L
            val num = BigInteger.valueOf(cfg.baseSalaryMinorUnits)
                .multiply(BigInteger.valueOf(minutes.toLong()))
                .multiply(BigInteger.valueOf(rateBps))
            val den = BigInteger.valueOf(divisorMinutes).multiply(BigInteger.valueOf(BPS_BASE))
            val divRem = num.divideAndRemainder(den)
            val remTimes2 = divRem[1].abs().multiply(BigInteger.valueOf(2L))
            return if (remTimes2 >= den) {
                divRem[0].add(BigInteger.valueOf(if (num.signum() >= 0) 1L else -1L)).toLong()
            } else {
                divRem[0].toLong()
            }
        }

        val dayMap = input.days.associateBy { it.day.dateIso }
        val leaveMap = input.leaves.filter { !it.isArchived && it.approvalStatus == ApprovalStatus.APPROVED }.groupBy { it.dateIso }
        val absenceMap = input.absences.filter { !it.isArchived }.groupBy { it.dateIso }
        val missionMap = input.missions.filter { !it.isArchived && it.approvalStatus == ApprovalStatus.APPROVED }.groupBy { it.dateIso }
        // Prefer company-specific holiday over global (companyId == null) holiday for the same date
        val holidayMap = input.holidays
            .filter { !it.isArchived }
            .sortedBy { if (it.companyId == null) 0 else 1 }
            .associateBy { it.dateIso }

        var requiredMinutesTotal = 0
        var actualWorkMinutesTotal = 0
        var normalPayableMinutes = 0
        var rawOvertimeMinutes = 0
        var nightWorkMinutesTotal = 0
        var fridayWorkMinutesTotal = 0
        var officialHolidayWorkMinutes = 0
        var companyHolidayWorkMinutes = 0
        var personalHolidayWorkMinutes = 0
        var paidLeaveMinutesTotal = 0
        var unpaidLeaveMinutesTotal = 0
        var confirmedAbsenceMinutesTotal = 0
        var undertimeMinutesTotal = 0
        var missionMinutesTotal = 0
        var missionAllowanceTotal = 0L
        var futureDaysCount = 0
        var unclassifiedPastDaysCount = 0
        var openSessionCount = 0
        var absentFullDaysCount = 0

        var nightPremiumTotal = 0L
        var fridayPremiumTotal = 0L
        var holidayPremiumTotal = 0L

        var cursor = bounds.startGregorian
        for (dayOffset in 0 until bounds.lengthDays) {
            val dateIso = cursor.toIsoString()
            val isFuture = cursor > input.cutoffDate
            if (isFuture) {
                futureDaysCount++
                cursor = cursor.plusDays(1)
                continue
            }

            val dayWithSessions = dayMap[dateIso]
            val holiday = holidayMap[dateIso]
            val dowIndex = JalaliCalendarEngine.persianDayOfWeekIndex(cursor)
            val isFriday = dowIndex == 6
            val scheduledRequired = when {
                holiday != null && holiday.countsAsPaidDayOff -> 0
                dayWithSessions?.day?.manualOverrideRequiredMinutes != null ->
                    dayWithSessions.day.manualOverrideRequiredMinutes
                else -> AttendanceCalculator.requiredMinutesForDate(
                    cursor, input.schedule, cfg.standardDailyMinutes
                )
            }
            requiredMinutesTotal += scheduledRequired

            val dayBreakdown = if (dayWithSessions != null) {
                AttendanceCalculator.calculateDay(
                    sessions = dayWithSessions.sessions,
                    breaks = dayWithSessions.breaks,
                    schedule = input.schedule,
                    nightStartMinuteOfDay = cfg.nightStartMinuteOfDay,
                    nightEndMinuteOfDay = cfg.nightEndMinuteOfDay
                )
            } else null

            if (dayBreakdown?.hasOpenSession == true) openSessionCount++

            val workedMin = dayBreakdown?.netWorkMinutes ?: 0
            val nightMin = dayBreakdown?.nightWorkMinutes ?: 0
            val dayPaidLeave = (leaveMap[dateIso] ?: emptyList()).filter { it.isPaid }.sumOf { it.durationMinutes }
            val dayUnpaidLeave = (leaveMap[dateIso] ?: emptyList()).filter { !it.isPaid }.sumOf { it.durationMinutes }
            val dayAbsences = absenceMap[dateIso] ?: emptyList()
            val dayAbsenceMin = dayAbsences.sumOf { it.durationMinutes }
            if (dayAbsences.any { it.isFullDay }) absentFullDaysCount++
            val dayMissions = missionMap[dateIso] ?: emptyList()
            val dayMissionMin = dayMissions.sumOf { it.durationMinutes }
            val dayMissionAllowance = dayMissions.sumOf { it.allowanceMinorUnits }

            actualWorkMinutesTotal += workedMin
            nightWorkMinutesTotal += nightMin
            paidLeaveMinutesTotal += dayPaidLeave
            unpaidLeaveMinutesTotal += dayUnpaidLeave
            confirmedAbsenceMinutesTotal += dayAbsenceMin
            missionMinutesTotal += dayMissionMin
            missionAllowanceTotal += dayMissionAllowance

            val coveredNormal = workedMin + dayPaidLeave + dayMissionMin
            val effectiveThreshold = minOf(scheduledRequired, cfg.dailyOvertimeThresholdMinutes.takeIf { it > 0 } ?: scheduledRequired)

            if (holiday != null && workedMin > 0) {
                when (holiday.category) {
                    HolidayCategory.OFFICIAL -> {
                        officialHolidayWorkMinutes += workedMin
                        val mult = holiday.customWorkMultiplierBps ?: cfg.officialHolidayMultiplierBps
                        val effectiveBps = if (cfg.officialHolidayMultiplierMode == MultiplierMode.TOTAL_COMPENSATION) {
                            mult.toLong()
                        } else {
                            BPS_BASE + additionalPremiumBps(mult, cfg.officialHolidayMultiplierMode)
                        }
                        holidayPremiumTotal += moneyForMinutes(workedMin, effectiveBps)
                        // Working on an official holiday is real overtime too (shown in overtime hours/pay)
                        rawOvertimeMinutes += workedMin
                    }
                    HolidayCategory.COMPANY -> {
                        companyHolidayWorkMinutes += workedMin
                        val mult = holiday.customWorkMultiplierBps ?: cfg.companyHolidayMultiplierBps
                        val effectiveBps = if (cfg.companyHolidayMultiplierMode == MultiplierMode.TOTAL_COMPENSATION) {
                            mult.toLong()
                        } else {
                            BPS_BASE + additionalPremiumBps(mult, cfg.companyHolidayMultiplierMode)
                        }
                        holidayPremiumTotal += moneyForMinutes(workedMin, effectiveBps)
                        rawOvertimeMinutes += workedMin
                    }
                    HolidayCategory.PERSONAL, HolidayCategory.CUSTOM -> {
                        personalHolidayWorkMinutes += workedMin
                        val mult = holiday.customWorkMultiplierBps ?: cfg.personalHolidayMultiplierBps
                        val effectiveBps = if (cfg.personalHolidayMultiplierMode == MultiplierMode.TOTAL_COMPENSATION) {
                            mult.toLong()
                        } else {
                            BPS_BASE + additionalPremiumBps(mult, cfg.personalHolidayMultiplierMode)
                        }
                        holidayPremiumTotal += moneyForMinutes(workedMin, effectiveBps)
                        rawOvertimeMinutes += workedMin
                    }
                }
            } else if (isFriday && workedMin > 0) {
                fridayWorkMinutesTotal += workedMin
                val fridayBps = if (cfg.fridayMultiplierMode == MultiplierMode.ADDITIONAL_PREMIUM) {
                    cfg.fridayMultiplierBps.toLong()
                } else {
                    additionalPremiumBps(cfg.fridayMultiplierBps, cfg.fridayMultiplierMode)
                }
                fridayPremiumTotal += moneyForMinutes(workedMin, fridayBps)
                if (!(input.schedule?.fridayIsWorkingDay ?: false)) {
                    // Non-working Friday work counts as overtime as well as Friday premium
                    rawOvertimeMinutes += workedMin
                }
            }

            val isNonWorkingDay = holiday != null || (isFriday && !(input.schedule?.fridayIsWorkingDay ?: false))
            if (!isNonWorkingDay) {
                val normalForDay = minOf(coveredNormal, scheduledRequired)
                normalPayableMinutes += normalForDay

                val candidateOt = (workedMin + dayMissionMin - maxOf(effectiveThreshold, 0)).coerceAtLeast(0)
                val approvedOt = if (cfg.requireOvertimeApproval) {
                    dayWithSessions?.day?.approvedOvertimeMinutes?.coerceAtMost(candidateOt) ?: 0
                } else candidateOt
                val cappedDailyOt = if (cfg.dailyOvertimeLimitMinutes > 0) {
                    approvedOt.coerceAtMost(cfg.dailyOvertimeLimitMinutes)
                } else approvedOt

                rawOvertimeMinutes += cappedDailyOt

                val hasAnyRecord = dayWithSessions != null ||
                    dayPaidLeave > 0 || dayUnpaidLeave > 0 ||
                    dayAbsenceMin > 0 || dayMissionMin > 0
                if (scheduledRequired > 0 && !hasAnyRecord) {
                    unclassifiedPastDaysCount++
                } else if (scheduledRequired > 0 && hasAnyRecord) {
                    val gap = (scheduledRequired - coveredNormal - dayUnpaidLeave - dayAbsenceMin).coerceAtLeast(0)
                    if (gap > 0 && (workedMin > 0 || dayPaidLeave > 0 || dayMissionMin > 0)) {
                        undertimeMinutesTotal += gap
                    }
                }
            } else if (workedMin > 0 && holiday == null) {
                normalPayableMinutes += workedMin
            }

            if (nightMin > 0) {
                val nightAddBps = if (cfg.nightMultiplierMode == MultiplierMode.ADDITIONAL_PREMIUM) {
                    cfg.nightMultiplierBps.toLong()
                } else {
                    additionalPremiumBps(cfg.nightMultiplierBps, cfg.nightMultiplierMode)
                }
                nightPremiumTotal += moneyForMinutes(nightMin, nightAddBps)
            }

            cursor = cursor.plusDays(1)
        }

        val finalOvertimeMinutes = if (cfg.monthlyOvertimeLimitMinutes > 0) {
            rawOvertimeMinutes.coerceAtMost(cfg.monthlyOvertimeLimitMinutes)
        } else rawOvertimeMinutes

        val otPayBps = when (cfg.overtimeMultiplierMode) {
            MultiplierMode.TOTAL_COMPENSATION -> cfg.overtimeMultiplierBps.toLong()
            MultiplierMode.ADDITIONAL_PREMIUM -> BPS_BASE + cfg.overtimeMultiplierBps.toLong()
        }
        // Holiday / non-working Friday work is already included in rawOvertimeMinutes above,
        // so the overtime metric and overtime pay both include holiday work.
        // For COMPOUND stacking, night premium compounds strictly over night minutes only.
        val overtimePayTotal = moneyForMinutes(finalOvertimeMinutes, otPayBps)
        if (cfg.premiumStackingPolicy == PremiumStackingPolicy.COMPOUND && nightWorkMinutesTotal > 0 && finalOvertimeMinutes > 0) {
            val compoundNightMinutes = minOf(nightWorkMinutesTotal, finalOvertimeMinutes)
            val nightAddBps = if (cfg.nightMultiplierMode == MultiplierMode.ADDITIONAL_PREMIUM) {
                cfg.nightMultiplierBps.toLong()
            } else {
                additionalPremiumBps(cfg.nightMultiplierBps, cfg.nightMultiplierMode)
            }
            val extraCompoundBps = (additionalPremiumBps(cfg.overtimeMultiplierBps, cfg.overtimeMultiplierMode) * nightAddBps) / BPS_BASE
            nightPremiumTotal += moneyForMinutes(compoundNightMinutes, extraCompoundBps)
        } else if (cfg.premiumStackingPolicy == PremiumStackingPolicy.HIGHEST_ONLY && nightWorkMinutesTotal > 0) {
            // Keep only the higher additional premium on overlapping night-friday minutes
            val overlapNightFriday = minOf(nightWorkMinutesTotal, fridayWorkMinutesTotal)
            if (overlapNightFriday > 0) {
                val nightAdd = additionalPremiumBps(cfg.nightMultiplierBps, cfg.nightMultiplierMode)
                val friAdd = additionalPremiumBps(cfg.fridayMultiplierBps, cfg.fridayMultiplierMode)
                val smallerAdd = minOf(nightAdd, friAdd)
                val overlapReduction = moneyForMinutes(overlapNightFriday, smallerAdd)
                nightPremiumTotal = (nightPremiumTotal - overlapReduction).coerceAtLeast(0L)
            }
        }

        // Base Pay & Decree (حکم) Calculation matching user screenshot
        val monthlyBaseSalary = when (cfg.salaryBasis) {
            SalaryBasis.MONTHLY -> cfg.baseSalaryMinorUnits
            SalaryBasis.DAILY -> cfg.baseSalaryMinorUnits * monthLen.toLong()
            SalaryBasis.HOURLY -> moneyForMinutes(monthlyDivisorMinutes.toInt(), BPS_BASE)
        }
        val dailyBaseSalary = monthlyBaseSalary / monthLen.toLong().coerceAtLeast(1L)

        val basePayMinorUnits = when (cfg.salaryBasis) {
            SalaryBasis.MONTHLY -> cfg.baseSalaryMinorUnits
            SalaryBasis.DAILY -> moneyForMinutes(normalPayableMinutes, BPS_BASE)
            SalaryBasis.HOURLY -> moneyForMinutes(normalPayableMinutes, BPS_BASE)
        }

        val foodAndHousing = cfg.housingAllowanceMinorUnits + cfg.foodAllowanceMinorUnits
        val marriageAllowance = cfg.marriageAllowanceMinorUnits
        val childAllowance = cfg.childAllowancePerChildMinorUnits * cfg.childrenCount.coerceAtLeast(0).toLong()
        val seniorityMonthly = cfg.seniorityAllowanceMonthlyMinorUnits
        val responsibilityAllowance = cfg.responsibilityAllowanceMinorUnits

        val totalDecreeMonthly = monthlyBaseSalary +
            foodAndHousing +
            marriageAllowance +
            childAllowance +
            seniorityMonthly +
            responsibilityAllowance

        val dailyEffectivePay = totalDecreeMonthly / monthLen.toLong().coerceAtLeast(1L)
        val effectiveWorkedDays = (monthLen - absentFullDaysCount).coerceAtLeast(0)

        val hourlyOtRate = moneyForMinutes(60, otPayBps)
        val hourlyHolidayRate = moneyForMinutes(
            60,
            if (cfg.officialHolidayMultiplierMode == MultiplierMode.TOTAL_COMPENSATION)
                cfg.officialHolidayMultiplierBps.toLong()
            else BPS_BASE + cfg.officialHolidayMultiplierBps.toLong()
        )
        val hourlyMissionRate = moneyForMinutes(60, BPS_BASE)

        val decree = DecreeSummary(
            monthLengthDays = monthLen,
            effectiveWorkedDays = effectiveWorkedDays,
            dailyBaseSalaryMinorUnits = dailyBaseSalary,
            monthlyBaseSalaryMinorUnits = monthlyBaseSalary,
            foodAndHousingMinorUnits = foodAndHousing,
            marriageAllowanceMinorUnits = marriageAllowance,
            childAllowanceMinorUnits = childAllowance,
            seniorityMonthlyMinorUnits = seniorityMonthly,
            responsibilityAllowanceMinorUnits = responsibilityAllowance,
            hourlyOvertimeRateMinorUnits = hourlyOtRate,
            hourlyHolidayRateMinorUnits = hourlyHolidayRate,
            hourlyMissionRateMinorUnits = hourlyMissionRate,
            totalDecreeMonthlyMinorUnits = totalDecreeMonthly,
            dailyEffectivePayMinorUnits = dailyEffectivePay
        )

        // Confirmed Absence / Unpaid Leave / Undertime deduction
        val deductibleMinutes = confirmedAbsenceMinutesTotal + unpaidLeaveMinutesTotal + undertimeMinutesTotal
        val absenceUndertimeDeduction = if (cfg.salaryBasis == SalaryBasis.MONTHLY) {
            moneyForMinutes(deductibleMinutes, BPS_BASE)
        } else 0L

        // Active custom allowances
        val cutoffIso = input.cutoffDate.toIsoString()
        val activeCustomAllowances = input.allowances.filter { a ->
            !a.isArchived &&
                a.effectiveFromIso <= cutoffIso &&
                (a.effectiveToIso == null || a.effectiveToIso >= cutoffIso) &&
                (a.isRecurringMonthly || (a.targetJalaliYear == input.jalaliYear && a.targetJalaliMonth == input.jalaliMonth))
        }
        val customEarningsTotal = activeCustomAllowances.sumOf { it.amountMinorUnits }
        val fixedAllowancesTotal = foodAndHousing + marriageAllowance + childAllowance + seniorityMonthly + responsibilityAllowance
        val allowancesTotal = fixedAllowancesTotal + customEarningsTotal

        val grossSalary = (basePayMinorUnits +
            allowancesTotal +
            overtimePayTotal +
            nightPremiumTotal +
            fridayPremiumTotal +
            holidayPremiumTotal +
            missionAllowanceTotal -
            absenceUndertimeDeduction).coerceAtLeast(0L)

        // Social Security Insurance (بیمه تامین اجتماعی)
        var insurableEarnings = basePayMinorUnits - absenceUndertimeDeduction + seniorityMonthly + responsibilityAllowance
        if (cfg.includeHousingInInsurance) insurableEarnings += cfg.housingAllowanceMinorUnits
        if (cfg.includeFoodInInsurance) insurableEarnings += cfg.foodAllowanceMinorUnits
        if (cfg.includeOvertimeInInsurance) insurableEarnings += overtimePayTotal + holidayPremiumTotal + fridayPremiumTotal
        insurableEarnings += activeCustomAllowances.filter { it.isInsurable }.sumOf { it.amountMinorUnits }
        insurableEarnings = insurableEarnings.coerceAtLeast(0L)
        if (cfg.insuranceCeilingMinorUnits > 0L) {
            insurableEarnings = insurableEarnings.coerceAtMost(cfg.insuranceCeilingMinorUnits)
        }
        val employeeInsurance = mulDivRoundHalfUp(insurableEarnings, cfg.employeeInsuranceRateBps.toLong(), BPS_BASE)
        val employerInsurance = mulDivRoundHalfUp(insurableEarnings, cfg.employerInsuranceRateBps.toLong(), BPS_BASE)

        // Progressive Tax Table matching Screenshot 2 ("جدول محاسبات مالیات حقوق")
        val grossTaxableEarnings = (
            basePayMinorUnits - absenceUndertimeDeduction +
                overtimePayTotal + nightPremiumTotal + fridayPremiumTotal + holidayPremiumTotal +
                fixedAllowancesTotal +
                activeCustomAllowances.filter { it.isTaxable }.sumOf { it.amountMinorUnits }
            ).coerceAtLeast(0L)

        val exemptionNum = cfg.insuranceTaxExemptionNumerator.coerceAtLeast(0)
        val exemptionDen = cfg.insuranceTaxExemptionDenominator.coerceAtLeast(1)
        val insuranceTaxExemption = mulDivRoundHalfUp(employeeInsurance, exemptionNum.toLong(), exemptionDen.toLong())
        val taxableAfterExemption = (grossTaxableEarnings - insuranceTaxExemption - cfg.monthlyTaxExemptionMinorUnits).coerceAtLeast(0L)

        val bracketBreakdowns = mutableListOf<TaxBracketBreakdown>()
        var incomeTax = 0L
        if (bracketErrors.isEmpty() && brackets.isNotEmpty()) {
            for (bracket in brackets) {
                // Inclusive bracket range [fromMinorUnits .. upToMinorUnits]
                val from = bracket.fromMinorUnits.coerceAtLeast(0L)
                val slice = if (taxableAfterExemption < from) {
                    0L
                } else {
                    val top = bracket.upToMinorUnits?.let { minOf(taxableAfterExemption, it) } ?: taxableAfterExemption
                    (top - from + 1L).coerceAtLeast(0L)
                }
                val taxForSlice = mulDivRoundHalfUp(slice, bracket.rateBps.toLong(), BPS_BASE)
                incomeTax += taxForSlice
                bracketBreakdowns.add(
                    TaxBracketBreakdown(
                        fromMinorUnits = bracket.fromMinorUnits,
                        upToMinorUnits = bracket.upToMinorUnits,
                        rateBps = bracket.rateBps,
                        taxableSliceMinorUnits = slice,
                        taxAmountMinorUnits = taxForSlice
                    )
                )
            }
        }

        val taxTable = TaxTableResult(
            employeeCode = input.employeeCode,
            employeeName = input.employeeName,
            grossTaxableEarningsMinorUnits = grossTaxableEarnings,
            insuranceExemptionNumerator = exemptionNum,
            insuranceExemptionDenominator = exemptionDen,
            insuranceExemptionMinorUnits = insuranceTaxExemption,
            taxableIncomeAfterExemptionMinorUnits = taxableAfterExemption,
            brackets = bracketBreakdowns,
            totalTaxMinorUnits = incomeTax
        )

        // Loans & Advances & Custom Deductions
        val loanDeduction = input.activeLoans.filter { !it.isArchived && !it.isSettled }.sumOf {
            minOf(it.monthlyInstallmentMinorUnits, it.remainingBalanceMinorUnits).coerceAtLeast(0L)
        }
        val advanceDeduction = input.monthAdvances.filter { !it.isArchived }.sumOf { it.amountMinorUnits }
        val activeCustomDeductions = input.deductions.filter { d ->
            !d.isArchived &&
                d.effectiveFromIso <= cutoffIso &&
                (d.effectiveToIso == null || d.effectiveToIso >= cutoffIso) &&
                (d.isRecurringMonthly || (d.targetJalaliYear == input.jalaliYear && d.targetJalaliMonth == input.jalaliMonth))
        }
        val customDeductionsTotal = activeCustomDeductions.sumOf { it.amountMinorUnits }

        val totalDeductions = employeeInsurance + incomeTax + loanDeduction + advanceDeduction + customDeductionsTotal
        val netSalary = (grossSalary - totalDeductions).coerceAtLeast(0L)

        if (openSessionCount > 0) {
            warnings.add("$openSessionCount شیفت باز (بدون خروج) در این ماه وجود دارد.")
        }
        if (unclassifiedPastDaysCount > 0) {
            warnings.add("$unclassifiedPastDaysCount روز کاری گذشته بدون ثبت وضعیت است (کسر خودکار اعمال نشده).")
        }
        if (futureDaysCount > 0) {
            warnings.add("$futureDaysCount روز آینده تا پایان ماه بدون کسر محاسبه شده است.")
        }

        // Complete deterministic trace
        trace.add(PayrollTraceLine("base", "پایه حقوق (${cfg.salaryBasis.name})", "Base Salary", "Basis: ${cfg.salaryBasis.name}", basePayMinorUnits))
        trace.add(PayrollTraceLine("housing_food", "حق بن و مسکن", "Housing & Food", "Fixed decree allowance", foodAndHousing))
        if (marriageAllowance > 0L) trace.add(PayrollTraceLine("marriage", "حق تاهل", "Marriage Allowance", "Fixed monthly", marriageAllowance))
        if (childAllowance > 0L) trace.add(PayrollTraceLine("child", "حق فرزند", "Child Allowance", "${cfg.childrenCount} child(ren)", childAllowance))
        if (seniorityMonthly > 0L) trace.add(PayrollTraceLine("seniority", "پایه سنوات ماهانه", "Seniority Pay", "Monthly decree", seniorityMonthly))
        if (responsibilityAllowance > 0L) trace.add(PayrollTraceLine("responsibility", "فوق‌العاده مسئولیت", "Responsibility", "Monthly decree", responsibilityAllowance))
        if (customEarningsTotal > 0L) trace.add(PayrollTraceLine("custom_earn", "سایر مزایا", "Custom Allowances", "${activeCustomAllowances.size} active items", customEarningsTotal))
        if (overtimePayTotal > 0L) trace.add(PayrollTraceLine("overtime", "اضافه‌کاری", "Overtime", "$finalOvertimeMinutes min @ ${cfg.overtimeMultiplierBps / 100.0}%", overtimePayTotal))
        if (nightPremiumTotal > 0L) trace.add(PayrollTraceLine("night", "فوق‌العاده شب‌کاری", "Night Premium", "$nightWorkMinutesTotal min @ ${cfg.nightMultiplierBps / 100.0}%", nightPremiumTotal))
        if (fridayPremiumTotal > 0L) trace.add(PayrollTraceLine("friday", "فوق‌العاده جمعه‌کاری", "Friday Premium", "$fridayWorkMinutesTotal min @ ${cfg.fridayMultiplierBps / 100.0}%", fridayPremiumTotal))
        if (holidayPremiumTotal > 0L) trace.add(PayrollTraceLine("holiday", "تعطیل‌کاری", "Holiday Work", "Official: ${officialHolidayWorkMinutes}m, Company: ${companyHolidayWorkMinutes}m", holidayPremiumTotal))
        if (missionAllowanceTotal > 0L) trace.add(PayrollTraceLine("mission", "حق مأموریت", "Mission Allowance", "$missionMinutesTotal min", missionAllowanceTotal))
        if (absenceUndertimeDeduction > 0L) trace.add(PayrollTraceLine("absence", "کسر کار / غیبت / مرخصی بی‌حقوق", "Undertime/Absence", "$deductibleMinutes min", -absenceUndertimeDeduction))
        trace.add(PayrollTraceLine("gross", "جمع درآمد", "Gross Salary", "Total earnings", grossSalary))
        if (employeeInsurance > 0L) trace.add(PayrollTraceLine("ins_emp", "بیمه تامین اجتماعی (۷٪)", "Employee Insurance", "${cfg.employeeInsuranceRateBps / 100.0}% of $insurableEarnings", -employeeInsurance))
        trace.add(PayrollTraceLine("tax", "مالیات بر درآمد", "Income Tax", "Taxable after $exemptionNum/$exemptionDen exemption: $taxableAfterExemption", -incomeTax))
        if (loanDeduction > 0L) trace.add(PayrollTraceLine("loan", "قسط وام", "Loan Installments", "${input.activeLoans.size} active", -loanDeduction))
        if (advanceDeduction > 0L) trace.add(PayrollTraceLine("advance", "مساعده", "Salary Advances", "${input.monthAdvances.size} items", -advanceDeduction))
        if (customDeductionsTotal > 0L) trace.add(PayrollTraceLine("custom_ded", "سایر کسورات", "Custom Deductions", "${activeCustomDeductions.size} items", -customDeductionsTotal))
        trace.add(PayrollTraceLine("net", "خالص پرداختی", "Net Payable", "Total earnings minus total deductions", netSalary))

        val traceJson = JSONArray().apply {
            trace.forEach { t ->
                put(JSONObject().apply {
                    put("key", t.key)
                    put("labelFa", t.labelFa)
                    put("labelEn", t.labelEn)
                    put("formula", t.formula)
                    put("amountMinorUnits", t.amountMinorUnits)
                })
            }
        }.toString()

        val warningsJson = JSONArray().apply { warnings.forEach { put(it) } }.toString()
        val calcId = input.existingId ?: Formatters.newId()
        val now = System.currentTimeMillis()
        val entity = PayrollCalculationEntity(
            id = calcId,
            employeeId = input.employeeId,
            companyId = input.companyId,
            configurationId = cfg.id,
            jalaliYear = input.jalaliYear,
            jalaliMonth = input.jalaliMonth,
            cutoffDateIso = cutoffIso,
            status = input.status,
            requiredWorkMinutes = requiredMinutesTotal,
            actualWorkMinutes = actualWorkMinutesTotal,
            normalPayableMinutes = normalPayableMinutes,
            overtimeMinutes = finalOvertimeMinutes,
            nightWorkMinutes = nightWorkMinutesTotal,
            fridayWorkMinutes = fridayWorkMinutesTotal,
            officialHolidayWorkMinutes = officialHolidayWorkMinutes,
            companyHolidayWorkMinutes = companyHolidayWorkMinutes,
            paidLeaveMinutes = paidLeaveMinutesTotal,
            unpaidLeaveMinutes = unpaidLeaveMinutesTotal,
            absenceMinutes = confirmedAbsenceMinutesTotal,
            undertimeMinutes = undertimeMinutesTotal,
            missionMinutes = missionMinutesTotal,
            basePayMinorUnits = basePayMinorUnits,
            allowancesTotalMinorUnits = allowancesTotal,
            overtimePayMinorUnits = overtimePayTotal,
            nightPremiumMinorUnits = nightPremiumTotal,
            fridayPremiumMinorUnits = fridayPremiumTotal,
            holidayPremiumMinorUnits = holidayPremiumTotal,
            missionAllowanceMinorUnits = missionAllowanceTotal,
            customEarningsMinorUnits = customEarningsTotal,
            grossSalaryMinorUnits = grossSalary,
            employeeInsuranceMinorUnits = employeeInsurance,
            employerInsuranceMinorUnits = employerInsurance,
            incomeTaxMinorUnits = incomeTax,
            loanDeductionMinorUnits = loanDeduction,
            advanceDeductionMinorUnits = advanceDeduction,
            absenceUndertimeDeductionMinorUnits = absenceUndertimeDeduction,
            customDeductionsMinorUnits = customDeductionsTotal,
            totalDeductionsMinorUnits = totalDeductions,
            netSalaryMinorUnits = netSalary,
            calculationTraceJson = traceJson,
            warningsJson = warningsJson,
            calculatedAtEpochMillis = now,
            finalizedAtEpochMillis = if (input.status == PayrollStatus.FINALIZED) now else null
        )

        return PayrollComputationResult(
            entity = entity,
            decree = decree,
            taxTable = taxTable,
            trace = trace,
            warnings = warnings,
            futureDaysCount = futureDaysCount,
            unclassifiedPastDaysCount = unclassifiedPastDaysCount
        )
    }
}
