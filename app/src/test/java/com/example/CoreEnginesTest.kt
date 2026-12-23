package com.example

import com.example.core.calendar.IranOfficialHolidays
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.NumberToPersianWords
import com.example.core.database.dao.AttendanceDayWithSessions
import com.example.core.database.entity.*
import com.example.core.export.ExcelEngine
import com.example.core.export.ExcelSheetData
import com.example.core.security.AesGcmBackupCrypto
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.PayrollEngine
import com.example.domain.engine.PayrollInput
import com.example.domain.engine.TaxBracket
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoreEnginesTest {

    @Test
    fun jalaliLeapYearsAndRoundTrip() {
        assertTrue(JalaliCalendarEngine.isLeapYear(1399))
        assertTrue(JalaliCalendarEngine.isLeapYear(1403))
        assertFalse(JalaliCalendarEngine.isLeapYear(1404))
        assertEquals(30, JalaliCalendarEngine.monthLength(1403, 12))
        assertEquals(29, JalaliCalendarEngine.monthLength(1404, 12))

        // Verify 10 years of consecutive daily round-trips
        var cur = SimpleDate(2020, 1, 1)
        repeat(3650) {
            val j = JalaliCalendarEngine.fromGregorian(cur)
            val back = JalaliCalendarEngine.toGregorian(j)
            assertEquals("Round-trip failed for $cur -> $j", cur, back)
            cur = cur.plusDays(1)
        }
    }

    @Test
    fun persianDigitsAndDateParsing() {
        assertEquals("۱۴۰۵/۰۱/۲۳", JalaliCalendarEngine.toPersianDigits("1405/01/23"))
        assertEquals("1405/01/23", JalaliCalendarEngine.toEnglishDigits("۱۴۰۵/۰۱/۲۳"))
        assertEquals(JalaliDate(1403, 12, 30), JalaliDate.parseSlash("۱۴۰۳/۱۲/۳۰"))
        assertNull(JalaliDate.parseSlash("1404/12/30"))
    }

    @Test
    fun multipleSessionsAndOverlapDetection() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 4, 10)
        val s1 = WorkSessionEntity(
            id = "s1", attendanceDayId = "d1", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 7 * 60 + 30, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 12 * 60, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val s2 = WorkSessionEntity(
            id = "s2", attendanceDayId = "d1", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 13 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 17 * 60 + 30, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val bd = AttendanceCalculator.calculateDay(listOf(s1, s2), emptyList(), null, timeZone = tz)
        assertEquals(540, bd.netWorkMinutes)
        assertTrue(bd.issues.isEmpty())

        // Overlapping session should NOT double count minutes and MUST flag ERROR
        val sOverlap = s1.copy(
            id = "s3",
            startEpochMillis = SimpleDate.toEpochMillis(day, 11 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 13 * 60, tz)
        )
        val bdOverlap = AttendanceCalculator.calculateDay(listOf(s1, sOverlap), emptyList(), null, timeZone = tz)
        assertEquals(330, bdOverlap.netWorkMinutes)
        assertTrue(bdOverlap.issues.any { it.code == "OVERLAPPING_SESSION" })
    }

    @Test
    fun overnightShiftAndNightWindowSplit() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 4, 10)
        val next = day.plusDays(1)
        val s = WorkSessionEntity(
            id = "sn", attendanceDayId = "dn", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 20 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(next, 5 * 60 + 30, tz),
            crossesMidnight = true,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val bd = AttendanceCalculator.calculateDay(listOf(s), emptyList(), null, nightStartMinuteOfDay = 22 * 60, nightEndMinuteOfDay = 6 * 60, timeZone = tz)
        assertEquals(570, bd.netWorkMinutes)
        assertEquals(450, bd.nightWorkMinutes) // 22:00..05:30 = 7h30m = 450m
        assertTrue(bd.hasOvernightSession)
    }

    @Test
    fun autoAndManualBreaks() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 4, 10)
        val s = WorkSessionEntity(
            id = "sb", attendanceDayId = "db", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 8 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 16 * 60, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val sched = WorkScheduleEntity(
            id = "w1", companyId = "c1", name = "Std", effectiveFromIso = "2020-01-01",
            workingDaysBitmask = 0b0111111, defaultStartMinuteOfDay = 480, defaultEndMinuteOfDay = 960,
            defaultRequiredDailyMinutes = 450, autoBreakMinutes = 30, autoBreakThresholdMinutes = 360,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val bdAuto = AttendanceCalculator.calculateDay(listOf(s), emptyList(), sched, timeZone = tz)
        assertEquals(30, bdAuto.autoBreakAppliedMinutes)
        assertEquals(450, bdAuto.netWorkMinutes)

        val manualBreak = BreakEntity(
            id = "b1", workSessionId = "sb", attendanceDayId = "db",
            startEpochMillis = SimpleDate.toEpochMillis(day, 12 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 12 * 60 + 45, tz),
            isPaidBreak = false, createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val bdManual = AttendanceCalculator.calculateDay(listOf(s), listOf(manualBreak), sched, timeZone = tz)
        assertEquals(0, bdManual.autoBreakAppliedMinutes)
        assertEquals(435, bdManual.netWorkMinutes)
    }

    @Test
    fun payrollFutureDayExclusionAndTaxInsurance() {
        val cfg = PayrollConfigurationEntity(
            id = "cfg", employeeId = "e1", companyId = "c1", name = "Test",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 132_000_000L, // 10,000 per minute for easy exact assertions
            housingAllowanceMinorUnits = 9_000_000L,
            foodAllowanceMinorUnits = 14_000_000L,
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            employeeInsuranceRateBps = 700,
            insuranceCeilingMinorUnits = 0L,
            monthlyTaxExemptionMinorUnits = 120_000_000L,
            taxBracketsJson = """[{"upToMinorUnits":100000000,"rateBps":1000},{"upToMinorUnits":null,"rateBps":2000}]""",
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val loan = LoanEntity(
            id = "l1", employeeId = "e1", title = "Loan", principalMinorUnits = 20_000_000L,
            totalInstallments = 4, monthlyInstallmentMinorUnits = 5_000_000L,
            remainingBalanceMinorUnits = 15_000_000L, startJalaliYear = 1405, startJalaliMonth = 1,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val cutoff = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 1, 5))
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 1,
                cutoffDate = cutoff, config = cfg, schedule = null,
                days = emptyList<AttendanceDayWithSessions>(),
                leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = listOf(loan), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(26, res.futureDaysCount) // 31 - 5 = 26 future days
        assertEquals(0L, res.entity.absenceUndertimeDeductionMinorUnits) // Missing/future NEVER deducted!
        assertEquals(5_000_000L, res.entity.loanDeductionMinorUnits)
        assertTrue(res.entity.employeeInsuranceMinorUnits > 0L)
        assertTrue(res.trace.isNotEmpty())
    }

    @Test
    fun taxBracketValidationRejectsOutOfOrder() {
        val errors = PayrollEngine.validateTaxBrackets(
            listOf(TaxBracket(upToMinorUnits = 100L, rateBps = 1000), TaxBracket(upToMinorUnits = 50L, rateBps = 2000))
        )
        assertTrue(errors.isNotEmpty())
    }

    @Test
    fun excelXlsxRoundTripWithPersianContent() {
        val bytes = ExcelEngine.writeXlsx(
            sheets = listOf(
                ExcelSheetData(
                    name = "تایم‌شیت",
                    headers = listOf("Date", "Entry", "Exit", "Notes"),
                    rows = listOf(listOf("۱۴۰۵/۰۱/۰۵", "07:30", "16:00", "عادی"))
                )
            ),
            rtl = true
        )
        val preview = ExcelEngine.parseImportFile("test.xlsx", bytes.inputStream(), emptySet())
        assertEquals(1, preview.validCount)
        assertEquals(0, preview.errorCount)
        assertEquals("1405/01/05", preview.rows.first().jalaliText)
    }

    @Test
    fun backupEncryptionHandlesWrongPasswordAndTampering() {
        val payload = """{"format":"MTSPRO_BACKUP","data":{"test":123}}"""
        val enc = AesGcmBackupCrypto.encrypt(payload, "SecretPass#2026".toCharArray())
        assertTrue(AesGcmBackupCrypto.isEncryptedEnvelope(enc))
        assertEquals(payload, AesGcmBackupCrypto.decrypt(enc, "SecretPass#2026".toCharArray()))

        var wrongFailed = false
        try {
            AesGcmBackupCrypto.decrypt(enc, "WrongPass".toCharArray())
        } catch (_: Exception) {
            wrongFailed = true
        }
        assertTrue(wrongFailed)

        val tampered = enc.replaceFirst("a", "b")
        var tamperFailed = false
        try {
            AesGcmBackupCrypto.decrypt(tampered, "SecretPass#2026".toCharArray())
        } catch (_: Exception) {
            tamperFailed = true
        }
        assertTrue(tamperFailed)
    }

    @Test
    fun iranOfficialHolidaysIncludeVerifiedDatesAndLeapDay() {
        val h1404 = IranOfficialHolidays.holidaysForYear(1404, "c1")
        val h1405 = IranOfficialHolidays.holidaysForYear(1405, "c1")
        val h1406 = IranOfficialHolidays.holidaysForYear(1406, "c1")
        assertTrue(h1404.size >= 25)
        assertTrue(h1405.size >= 25)
        assertTrue(h1406.size >= 25)
        assertTrue(h1404.all { it.category == HolidayCategory.OFFICIAL && it.countsAsPaidDayOff })

        // Verify key 1405 dates
        val qurban1405 = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 6)).toIsoString()
        val ghadir1405 = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 14)).toIsoString()
        val fitr1405 = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 12, 19)).toIsoString()
        assertTrue(h1405.any { it.dateIso == qurban1405 })
        assertTrue(h1405.any { it.dateIso == ghadir1405 })
        assertTrue(h1405.any { it.dateIso == fitr1405 })

        // Leap year 1403 includes 30 Esfand
        val h1403 = IranOfficialHolidays.holidaysForYear(1403, "c1")
        val esfand30 = JalaliCalendarEngine.toGregorian(JalaliDate(1403, 12, 30)).toIsoString()
        assertTrue(h1403.any { it.dateIso == esfand30 })
    }

    @Test
    fun officialHolidayWorkCalculatedInPayroll() {
        val holidayDate = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 6)) // Eid al-Qurban 1405
        val holidays = IranOfficialHolidays.holidaysForYear(1405, "c1")
        val tz = TimeZone.getTimeZone("UTC")
        val dayEntity = AttendanceDayEntity(
            id = "d_hol", employeeId = "e1", companyId = "c1",
            dateIso = holidayDate.toIsoString(),
            jalaliDateText = "1405/03/06",
            scheduleIdSnapshot = null,
            shiftIdSnapshot = null,
            status = DayStatus.OFFICIAL_HOLIDAY,
            requiredWorkMinutes = 0,
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0
        )
        val s = WorkSessionEntity(
            id = "s_hol", attendanceDayId = "d_hol", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(holidayDate, 8 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(holidayDate, 16 * 60, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val cfg = PayrollConfigurationEntity(
            id = "cfg", employeeId = "e1", companyId = "c1", name = "Test",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 132_000_000L, // 10,000 per min
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            officialHolidayMultiplierBps = 14000,
            officialHolidayMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = holidayDate, config = cfg, schedule = null,
                days = listOf(AttendanceDayWithSessions(dayEntity, listOf(s), emptyList())),
                leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = holidays, activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(480, res.entity.officialHolidayWorkMinutes)
        assertTrue(res.entity.holidayPremiumMinorUnits > 0L)
    }

    @Test
    fun persianWordsMatchesScreenshotAmount() {
        val words = NumberToPersianWords.convert(374_716_729L, "ریال")
        assertEquals("سیصد و هفتاد و چهار میلیون و هفتصد و شانزده هزار و هفتصد و بیست و نه ریال", words)
        assertEquals("صفر ریال", NumberToPersianWords.convert(0L, "ریال"))
    }

    @Test
    fun progressiveTaxTableAndScreenshot2ExactMath() {
        // Exact math from Screenshot 2:
        // Gross = 388,299,122; 7% insurance = 27,180,938.54 -> 27,180,939; 7/7 exemption -> taxable = 361,118,183; tax = 0
        val cfgZero = PayrollConfigurationEntity(
            id = "cfg_tax1", employeeId = "e1", companyId = "c1", name = "Iran1405",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 388_299_122L,
            housingAllowanceMinorUnits = 0L,
            foodAllowanceMinorUnits = 0L,
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            employeeInsuranceRateBps = 700,
            insuranceTaxExemptionNumerator = 7,
            insuranceTaxExemptionDenominator = 7,
            includeHousingInInsurance = true,
            includeFoodInInsurance = true,
            includeOvertimeInInsurance = true,
            monthlyTaxExemptionMinorUnits = 0L,
            taxBracketsJson = PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val resZero = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", employeeCode = "1", employeeName = "تست",
                jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 1)),
                config = cfgZero, schedule = null,
                days = emptyList(), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(388_299_122L, resZero.taxTable.grossTaxableEarningsMinorUnits)
        assertEquals(27_180_939L, resZero.entity.employeeInsuranceMinorUnits)
        assertEquals(27_180_939L, resZero.taxTable.insuranceExemptionMinorUnits)
        assertEquals(361_118_183L, resZero.taxTable.taxableIncomeAfterExemptionMinorUnits)
        assertEquals(0L, resZero.taxTable.totalTaxMinorUnits)

        // Progressive tax crossing all brackets: taxable = 1,500,000,000 with 0 insurance
        // 0..400M @0% = 0
        // 400M..800M @10% = 40M
        // 800M..1000M @15% = 30M
        // 1000M..1200M @20% = 40M
        // 1200M..1400M @25% = 50M
        // 1400M..1500M @30% = 30M
        // Total = 190,000,000
        val cfgHigh = cfgZero.copy(
            baseSalaryMinorUnits = 1_500_000_000L,
            employeeInsuranceRateBps = 0,
            insuranceTaxExemptionNumerator = 0
        )
        val resHigh = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 1)),
                config = cfgHigh, schedule = null,
                days = emptyList(), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(1_500_000_000L, resHigh.taxTable.taxableIncomeAfterExemptionMinorUnits)
        assertEquals(190_000_000L, resHigh.taxTable.totalTaxMinorUnits)
        assertEquals(190_000_000L, resHigh.entity.incomeTaxMinorUnits)
    }

    @Test
    fun decreeSummarySumsAllContractItems() {
        val cfg = PayrollConfigurationEntity(
            id = "cfg_decree", employeeId = "e1", companyId = "c1", name = "Decree",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 253_825_675L,
            housingAllowanceMinorUnits = 30_000_000L,
            foodAllowanceMinorUnits = 22_000_000L,
            marriageAllowanceMinorUnits = 5_000_000L,
            childAllowancePerChildMinorUnits = 10_000_000L,
            childrenCount = 2,
            seniorityAllowanceMonthlyMinorUnits = 5_166_677L,
            responsibilityAllowanceMinorUnits = 30_000_000L,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 31)),
                config = cfg, schedule = null,
                days = emptyList(), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(52_000_000L, res.decree.foodAndHousingMinorUnits)
        assertEquals(20_000_000L, res.decree.childAllowanceMinorUnits)
        val expectedTotal = 253_825_675L + 52_000_000L + 5_000_000L + 20_000_000L + 5_166_677L + 30_000_000L
        assertEquals(expectedTotal, res.decree.totalDecreeMonthlyMinorUnits)
    }

    @Test
    fun latestExitTracksMaximumEndTimestampNotListOrder() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 5, 1)
        val longEarly = WorkSessionEntity(
            id = "s_long", attendanceDayId = "d1", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 8 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 18 * 60, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val shortInside = WorkSessionEntity(
            id = "s_short", attendanceDayId = "d1", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 9 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(day, 12 * 60, tz),
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val bd = AttendanceCalculator.calculateDay(listOf(longEarly, shortInside), emptyList(), null, timeZone = tz)
        assertEquals(8 * 60, bd.earliestEntryMinute)
        assertEquals(18 * 60, bd.latestExitMinute)
    }

    @Test
    fun backupAadDetectsHeaderTampering() {
        val payload = """{"format":"MTSPRO_BACKUP","data":{"check":true}}"""
        val enc = AesGcmBackupCrypto.encrypt(payload, "Strong#Pass99".toCharArray())
        assertEquals(payload, AesGcmBackupCrypto.decrypt(enc, "Strong#Pass99".toCharArray()))
        // Tamper with iteration count in JSON header — GCM AAD must reject decryption
        val headerTampered = enc.replace("120000", "120001")
        var rejected = false
        try {
            AesGcmBackupCrypto.decrypt(headerTampered, "Strong#Pass99".toCharArray())
        } catch (_: Exception) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun excelZipMagicDetectionWorksWithoutExtension() {
        val bytes = ExcelEngine.writeXlsx(
            sheets = listOf(
                ExcelSheetData(
                    name = "تایم‌شیت",
                    headers = listOf("تاریخ", "ورود", "خروج", "استراحت", "توضیح"),
                    rows = listOf(listOf("1405/02/10", "08:00", "16:30", "30", "شیفت روز"))
                )
            ),
            rtl = true
        )
        // Simulate Android SAF opaque document name with no .xlsx extension
        val preview = ExcelEngine.parseImportFile("document:94812", bytes.inputStream(), emptySet())
        assertEquals(1, preview.validCount)
        assertEquals(0, preview.errorCount)
        assertEquals("1405/02/10", preview.rows.first().jalaliText)
        assertEquals("تایم‌شیت", preview.sheetNames.first())
    }

    @Test
    fun highestOnlyStackingPreservesWeekdayOvertimeWhenHolidayExists() {
        val tz = TimeZone.getTimeZone("UTC")
        val holDay = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 6))
        val workDay = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 9))
        val cfg = PayrollConfigurationEntity(
            id = "cfg_stack", employeeId = "e1", companyId = "c1", name = "Stack",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 132_000_000L, // 10,000/min
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            dailyOvertimeThresholdMinutes = 440,
            overtimeMultiplierBps = 14000,
            overtimeMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
            officialHolidayMultiplierBps = 14000,
            officialHolidayMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
            premiumStackingPolicy = PremiumStackingPolicy.HIGHEST_ONLY,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val holidays = IranOfficialHolidays.holidaysForYear(1405, "c1")
        val holAtt = AttendanceDayWithSessions(
            AttendanceDayEntity("d1", "e1", "c1", holDay.toIsoString(), "1405/03/06", null, null, DayStatus.OFFICIAL_HOLIDAY, 0, createdAtEpochMillis = 0, updatedAtEpochMillis = 0),
            listOf(WorkSessionEntity("s1", "d1", "e1", SimpleDate.toEpochMillis(holDay, 8 * 60, tz), SimpleDate.toEpochMillis(holDay, 16 * 60, tz), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)),
            emptyList()
        )
        val workAtt = AttendanceDayWithSessions(
            AttendanceDayEntity("d2", "e1", "c1", workDay.toIsoString(), "1405/03/09", null, null, DayStatus.PRESENT, 440, createdAtEpochMillis = 0, updatedAtEpochMillis = 0),
            listOf(WorkSessionEntity("s2", "d2", "e1", SimpleDate.toEpochMillis(workDay, 8 * 60, tz), SimpleDate.toEpochMillis(workDay, 18 * 60, tz), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)),
            emptyList()
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = workDay, config = cfg, schedule = null,
                days = listOf(holAtt, workAtt),
                leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = holidays, activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertTrue("Holiday premium should be paid", res.entity.holidayPremiumMinorUnits > 0L)
        assertEquals("Weekday overtime (160 min) must NOT be wiped by holiday", 160, res.entity.overtimeMinutes)
        assertTrue("Weekday overtime pay must NOT be wiped by holiday", res.entity.overtimePayMinorUnits > 0L)
    }

    @Test
    fun companyHolidayRespectsAdditionalPremiumMode() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 4, 10))
        val companyHol = HolidayEntity(
            id = "h_comp", companyId = "c1", dateIso = day.toIsoString(),
            title = "Company Anniversary", category = HolidayCategory.COMPANY,
            countsAsPaidDayOff = true
        )
        val cfg = PayrollConfigurationEntity(
            id = "cfg_comp", employeeId = "e1", companyId = "c1", name = "Comp",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 132_000_000L, // 10,000/min
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            companyHolidayMultiplierBps = 4000, // +40% ADDITIONAL_PREMIUM => 140% effective
            companyHolidayMultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val att = AttendanceDayWithSessions(
            AttendanceDayEntity("dc", "e1", "c1", day.toIsoString(), "1405/04/10", null, null, DayStatus.COMPANY_HOLIDAY, 0, createdAtEpochMillis = 0, updatedAtEpochMillis = 0),
            listOf(WorkSessionEntity("sc", "dc", "e1", SimpleDate.toEpochMillis(day, 8 * 60, tz), SimpleDate.toEpochMillis(day, 9 * 60, tz), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)),
            emptyList()
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 4,
                cutoffDate = day, config = cfg, schedule = null,
                days = listOf(att), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = listOf(companyHol), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        // 60 min * 10,000/min * 1.40 = 840,000
        assertEquals(840_000L, res.entity.holidayPremiumMinorUnits)
    }
}
