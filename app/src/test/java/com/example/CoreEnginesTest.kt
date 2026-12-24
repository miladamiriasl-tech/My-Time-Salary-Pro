package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.calendar.IranOfficialHolidays
import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.NumberToPersianWords
import com.example.core.database.MyTimeSalaryDatabase
import com.example.core.database.dao.AttendanceDayWithSessions
import com.example.core.database.entity.*
import com.example.core.export.ExcelEngine
import com.example.core.export.ExcelSheetData
import com.example.core.security.AesGcmBackupCrypto
import com.example.data.repository.AppRepository
import com.example.domain.engine.AttendanceCalculator
import com.example.domain.engine.PayrollEngine
import com.example.domain.engine.PayrollInput
import com.example.domain.engine.TaxBracket
import kotlinx.coroutines.runBlocking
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
    fun autoBreakIsExcludedFromNightWorkMinutes() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 4, 10)
        val next = day.plusDays(1)
        val s = WorkSessionEntity(
            id = "snight", attendanceDayId = "dnight", employeeId = "e1",
            startEpochMillis = SimpleDate.toEpochMillis(day, 20 * 60, tz),
            endEpochMillis = SimpleDate.toEpochMillis(next, 5 * 60 + 30, tz),
            crossesMidnight = true,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val sched = WorkScheduleEntity(
            id = "wNight", companyId = "c1", name = "Night", effectiveFromIso = "2020-01-01",
            workingDaysBitmask = 0b0111111, defaultStartMinuteOfDay = 1200, defaultEndMinuteOfDay = 330,
            defaultRequiredDailyMinutes = 540, autoBreakMinutes = 30, autoBreakThresholdMinutes = 360,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        // Gross 20:00..05:30 = 570m. Night window 22:00..06:00 = 450m.
        // 30m centered auto-break falls at 00:30..01:00 inside night => net night = 420m.
        val bd = AttendanceCalculator.calculateDay(
            listOf(s), emptyList(), sched,
            nightStartMinuteOfDay = 22 * 60, nightEndMinuteOfDay = 6 * 60,
            timeZone = tz
        )
        assertEquals(30, bd.autoBreakAppliedMinutes)
        assertEquals(540, bd.netWorkMinutes)
        assertEquals(420, bd.nightWorkMinutes)
    }

    @Test
    fun isoDateParsingRejectsImpossibleDates() {
        assertEquals(SimpleDate(2024, 2, 29), SimpleDate.parseIso("2024-02-29"))
        assertNull(SimpleDate.parseIso("2025-02-29"))
        assertNull(SimpleDate.parseIso("2026-02-31"))
        assertNull(SimpleDate.parseIso("2026-04-31"))
        assertNull(SimpleDate.parseIso("2026-13-01"))
        assertNull(SimpleDate.parseIso("not-a-date"))
        assertEquals(SimpleDate(2026, 12, 31), SimpleDate.parseIso("۲۰۲۶-۱۲-۳۱"))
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

        // Gap between brackets, non-zero start, and buckets after an open-ended bracket are invalid.
        assertTrue(
            PayrollEngine.validateTaxBrackets(
                listOf(TaxBracket(fromMinorUnits = 100L, upToMinorUnits = 200L, rateBps = 1000))
            ).isNotEmpty()
        )
        assertTrue(
            PayrollEngine.validateTaxBrackets(
                listOf(
                    TaxBracket(fromMinorUnits = 0L, upToMinorUnits = 100L, rateBps = 0),
                    TaxBracket(fromMinorUnits = 101L, upToMinorUnits = 200L, rateBps = 1000),
                    TaxBracket(fromMinorUnits = 202L, upToMinorUnits = null, rateBps = 2000),
                    TaxBracket(fromMinorUnits = 203L, upToMinorUnits = 300L, rateBps = 3000)
                )
            ).isNotEmpty()
        )
        // Open-ended bracket that overlaps the previous cap is invalid.
        assertTrue(
            PayrollEngine.validateTaxBrackets(
                listOf(
                    TaxBracket(fromMinorUnits = 0L, upToMinorUnits = 100L, rateBps = 0),
                    TaxBracket(fromMinorUnits = 100L, upToMinorUnits = null, rateBps = 1000)
                )
            ).isNotEmpty()
        )

        val defaults = PayrollEngine.parseTaxBrackets(PayrollConfigurationEntity.DEFAULT_IRAN_1405_TAX_BRACKETS_JSON)
        assertEquals(6, defaults.size)
        assertTrue(PayrollEngine.validateTaxBrackets(defaults).isEmpty())
        // Malformed JSON must fail loudly instead of being treated as an empty tax table.
        assertTrue(runCatching { PayrollEngine.parseTaxBrackets("{not valid json") }.isFailure)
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
        // Holiday work is real overtime and must be counted in overtime minutes/pay too.
        assertEquals(480, res.entity.overtimeMinutes)
        assertTrue(res.entity.overtimePayMinorUnits > 0L)
    }

    @Test
    fun invalidSavedTaxTableFallsBackToDefaultWithWarning() {
        val cfg = PayrollConfigurationEntity(
            id = "cfg_bad_tax", employeeId = "e1", companyId = "c1", name = "BadTax",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 1_500_000_000L,
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            employeeInsuranceRateBps = 0,
            insuranceTaxExemptionNumerator = 0,
            taxBracketsJson = "{broken",
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1", jalaliYear = 1405, jalaliMonth = 3,
                cutoffDate = JalaliCalendarEngine.toGregorian(JalaliDate(1405, 3, 1)),
                config = cfg, schedule = null,
                days = emptyList(), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        assertEquals(6, res.taxTable.brackets.size)
        assertTrue(res.taxTable.totalTaxMinorUnits > 0L)
        assertTrue(res.warnings.any { it.contains("پیش‌فرض") })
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
        assertEquals(
            "Overtime must include 480m holiday work plus 160m weekday overtime",
            640,
            res.entity.overtimeMinutes
        )
        assertTrue("Overtime pay (including holiday work) must NOT be wiped by holiday", res.entity.overtimePayMinorUnits > 0L)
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
        assertEquals(60, res.entity.overtimeMinutes)
    }

    @Test
    fun nonWorkingFridayWorkCountsAsOvertimeAndFridayPremium() {
        val tz = TimeZone.getTimeZone("UTC")
        val day = SimpleDate(2026, 4, 10) // Friday
        assertEquals(6, JalaliCalendarEngine.persianDayOfWeekIndex(day))
        val jalali = JalaliCalendarEngine.fromGregorian(day)
        val schedule = WorkScheduleEntity(
            id = "ws_fri", companyId = "c1", name = "Friday Off",
            effectiveFromIso = "2020-01-01",
            workingDaysBitmask = 0b0111111,
            fridayIsWorkingDay = false,
            defaultStartMinuteOfDay = 8 * 60,
            defaultEndMinuteOfDay = 16 * 60,
            defaultRequiredDailyMinutes = 440,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val cfg = PayrollConfigurationEntity(
            id = "cfg_fri", employeeId = "e1", companyId = "c1", name = "Friday",
            effectiveFromIso = "2020-01-01",
            salaryBasis = SalaryBasis.MONTHLY,
            baseSalaryMinorUnits = 132_000_000L, // 10,000/min
            standardMonthlyDivisorMinutes = 13_200,
            standardDailyMinutes = 440,
            overtimeMultiplierBps = 14000,
            overtimeMultiplierMode = MultiplierMode.TOTAL_COMPENSATION,
            fridayMultiplierBps = 4000,
            fridayMultiplierMode = MultiplierMode.ADDITIONAL_PREMIUM,
            employeeInsuranceRateBps = 0,
            insuranceTaxExemptionNumerator = 0,
            createdAtEpochMillis = 0, updatedAtEpochMillis = 0
        )
        val att = AttendanceDayWithSessions(
            AttendanceDayEntity(
                "df", "e1", "c1", day.toIsoString(), "1405/01/21", schedule.id, null,
                DayStatus.PRESENT, 0,
                createdAtEpochMillis = 0, updatedAtEpochMillis = 0
            ),
            listOf(
                WorkSessionEntity(
                    "sf", "df", "e1",
                    SimpleDate.toEpochMillis(day, 8 * 60, tz),
                    SimpleDate.toEpochMillis(day, 16 * 60, tz),
                    createdAtEpochMillis = 0, updatedAtEpochMillis = 0
                )
            ),
            emptyList()
        )
        val res = PayrollEngine.calculate(
            PayrollInput(
                employeeId = "e1", companyId = "c1",
                jalaliYear = jalali.year, jalaliMonth = jalali.month,
                cutoffDate = day, config = cfg, schedule = schedule,
                days = listOf(att), leaves = emptyList(), absences = emptyList(), missions = emptyList(),
                holidays = emptyList(), activeLoans = emptyList(), monthAdvances = emptyList(),
                allowances = emptyList(), deductions = emptyList()
            )
        )
        // 480 min * 10,000/min * 40% = 1,920,000 Friday premium
        assertEquals(1_920_000L, res.entity.fridayPremiumMinorUnits)
        assertEquals("Non-working Friday work must count as overtime minutes", 480, res.entity.overtimeMinutes)
        assertTrue("Non-working Friday work must also earn overtime pay", res.entity.overtimePayMinorUnits > 0L)
    }

    @Test
    fun repositoryManualSessionEditValidationBreakAndAudit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MyTimeSalaryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AppRepository(db)
            val now = 1_700_000_000_000L
            db.organizationDao().upsertCompany(
                CompanyEntity(id = "c1", name = "Company", defaultCurrency = "IRR", createdAtEpochMillis = now, updatedAtEpochMillis = now)
            )
            val employee = EmployeeEntity(
                id = "e1", companyId = "c1", fullName = "Test Employee", employeeNumber = "1",
                position = "Developer", employmentStartDateIso = "2025-01-01",
                createdAtEpochMillis = now, updatedAtEpochMillis = now
            )
            db.organizationDao().upsertEmployee(employee)

            val date = SimpleDate(2026, 4, 10)
            val nextDate = date.plusDays(1)

            // 1) Manual break with minutes must be inside the shift, not at shift start.
            repo.addManualSession(employee, date, 8 * 60, 16 * 60, 60, "initial").getOrThrow()
            val day = db.attendanceDao().getDayByDate("e1", date.toIsoString())!!
            val first = day.sessions.single()
            val initialBreak = day.breaks.single()
            assertNotEquals(first.startEpochMillis, initialBreak.startEpochMillis)
            assertTrue(initialBreak.startEpochMillis > first.startEpochMillis)
            assertTrue(initialBreak.endEpochMillis!! < first.endEpochMillis!!)
            assertEquals(60, ((initialBreak.endEpochMillis!! - initialBreak.startEpochMillis) / 60_000L).toInt())

            // 2) Overlapping shift rejected; non-overlapping second shift accepted.
            assertTrue(repo.addManualSession(employee, date, 15 * 60, 18 * 60, 0, "overlap").isFailure)
            repo.addManualSession(employee, date, 17 * 60, 19 * 60, 0, "evening").getOrThrow()
            assertEquals(2, db.attendanceDao().getSessionsForDay(day.day.id).size)

            // 3) Edit first session, move it to next day as overnight with real break window.
            repo.updateManualSession(
                employee = employee,
                sessionId = first.id,
                date = nextDate,
                entryMinuteOfDay = 22 * 60,
                exitMinuteOfDay = 6 * 60,
                breakMinutes = 0,
                notes = "edited",
                breakStartMinuteOfDay = 60,
                breakEndMinuteOfDay = 90
            ).getOrThrow()
            val updated = db.attendanceDao().getSessionById(first.id)!!
            assertEquals(SimpleDate.toEpochMillis(nextDate, 22 * 60), updated.startEpochMillis)
            assertEquals(SimpleDate.toEpochMillis(nextDate.plusDays(1), 6 * 60), updated.endEpochMillis)
            assertTrue(updated.crossesMidnight)
            assertEquals("edited", updated.notes)
            assertNotEquals(day.day.id, updated.attendanceDayId)
            val movedDayId = updated.attendanceDayId
            val movedBreaks = db.attendanceDao().getBreaksForSession(first.id)
            assertEquals(1, movedBreaks.size)
            assertEquals(SimpleDate.toEpochMillis(nextDate.plusDays(1), 60), movedBreaks.single().startEpochMillis)
            assertEquals(SimpleDate.toEpochMillis(nextDate.plusDays(1), 90), movedBreaks.single().endEpochMillis)

            // Old day still has the evening session so it must remain active.
            val oldSessions = db.attendanceDao().getSessionsForDay(day.day.id)
            assertEquals(1, oldSessions.size)
            assertFalse(db.attendanceDao().getDayById(day.day.id)!!.isArchived)

            // 4) Audit trail stores old and new values.
            val audits = db.settingsAuditDao().getAllAuditLogsRaw()
            val updateLog = audits.firstOrNull { it.entityId == first.id && it.action == "UPDATE" }
            assertNotNull(updateLog)
            assertTrue(updateLog!!.reason!!.contains("old["))
            assertTrue(updateLog.reason!!.contains("new["))
            assertTrue(updateLog.reason!!.contains("notes(edited)"))

            // 5) Archive removes breaks and archives the day when its last session is removed.
            repo.archiveSession(oldSessions.single())
            repo.archiveSession(updated)
            assertTrue(db.attendanceDao().getBreaksForSession(first.id).isEmpty())
            assertTrue(db.attendanceDao().getDayById(day.day.id)!!.isArchived)
            assertTrue(db.attendanceDao().getDayById(movedDayId)!!.isArchived)
        } finally {
            db.close()
        }
    }
}
