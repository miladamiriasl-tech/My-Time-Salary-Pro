package com.example.domain.engine

import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.SimpleDate
import com.example.core.database.entity.BreakEntity
import com.example.core.database.entity.WorkScheduleEntity
import com.example.core.database.entity.WorkSessionEntity
import java.util.Calendar
import java.util.TimeZone

enum class AttendanceIssueSeverity { WARNING, ERROR }

data class AttendanceValidationIssue(
    val severity: AttendanceIssueSeverity,
    val code: String,
    val messageFa: String,
    val messageEn: String
)

data class DayWorkBreakdown(
    val grossSessionMinutes: Int,
    val unpaidBreakMinutes: Int,
    val paidBreakMinutes: Int,
    val autoBreakAppliedMinutes: Int,
    val netWorkMinutes: Int,
    val nightWorkMinutes: Int,
    val earliestEntryMinute: Int?,
    val latestExitMinute: Int?,
    val hasOpenSession: Boolean,
    val hasOvernightSession: Boolean,
    val issues: List<AttendanceValidationIssue>
)

object AttendanceCalculator {
    private const val MAX_REASONABLE_SESSION_MINUTES = 16 * 60
    private const val MINUTE_MILLIS = 60_000L

    fun calculateDay(
        sessions: List<WorkSessionEntity>,
        breaks: List<BreakEntity>,
        schedule: WorkScheduleEntity?,
        nightStartMinuteOfDay: Int = 22 * 60,
        nightEndMinuteOfDay: Int = 6 * 60,
        nowEpochMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DayWorkBreakdown {
        val activeSessions = sessions.filter { !it.isArchived }.sortedBy { it.startEpochMillis }
        val activeBreaks = breaks.filter { !it.isArchived }.sortedBy { it.startEpochMillis }
        val issues = mutableListOf<AttendanceValidationIssue>()

        val openSessions = activeSessions.filter { it.isOpen || it.endEpochMillis == null }
        if (openSessions.size > 1) {
            issues.add(
                AttendanceValidationIssue(
                    AttendanceIssueSeverity.ERROR,
                    "DUPLICATE_OPEN_SESSION",
                    "بیش از یک شیفت باز در این روز ثبت شده است.",
                    "Multiple open sessions detected on this day."
                )
            )
        }

        // Convert sessions into closed intervals [start, end)
        val intervals = mutableListOf<Pair<Long, Long>>()
        var hasOvernight = false
        var hasOpen = false
        var earliestEntryEpoch: Long? = null
        var earliestEntry: Int? = null
        var latestExitEpoch: Long? = null
        var latestExit: Int? = null

        for (s in activeSessions) {
            val end = if (s.isOpen || s.endEpochMillis == null) {
                hasOpen = true
                nowEpochMillis.coerceAtLeast(s.startEpochMillis)
            } else {
                s.endEpochMillis
            }
            if (end < s.startEpochMillis) {
                issues.add(
                    AttendanceValidationIssue(
                        AttendanceIssueSeverity.ERROR,
                        "NEGATIVE_DURATION",
                        "زمان خروج قبل از زمان ورود ثبت شده است.",
                        "Exit time is before entry time."
                    )
                )
                continue
            }
            val durationMin = ((end - s.startEpochMillis) / MINUTE_MILLIS).toInt()
            if (durationMin > MAX_REASONABLE_SESSION_MINUTES) {
                issues.add(
                    AttendanceValidationIssue(
                        AttendanceIssueSeverity.WARNING,
                        "EXCESSIVELY_LONG_SESSION",
                        "مدت شیفت بیش از ۱۶ ساعت است؛ لطفاً بررسی کنید.",
                        "Session exceeds 16 hours; please verify."
                    )
                )
            }
            if (s.crossesMidnight || SimpleDate.fromEpochMillis(s.startEpochMillis, timeZone) != SimpleDate.fromEpochMillis(end, timeZone)) {
                hasOvernight = true
            }
            val entryMin = SimpleDate.minuteOfDayFromEpoch(s.startEpochMillis, timeZone)
            val exitMin = SimpleDate.minuteOfDayFromEpoch(end, timeZone)
            if (earliestEntryEpoch == null || s.startEpochMillis < earliestEntryEpoch) {
                earliestEntryEpoch = s.startEpochMillis
                earliestEntry = entryMin
            }
            if (!s.isOpen && s.endEpochMillis != null) {
                if (latestExitEpoch == null || end > latestExitEpoch) {
                    latestExitEpoch = end
                    latestExit = exitMin
                }
            }
            intervals.add(s.startEpochMillis to end)
        }

        // Detect duplicates and overlaps
        for (i in 0 until activeSessions.size) {
            for (j in i + 1 until activeSessions.size) {
                val a = activeSessions[i]
                val b = activeSessions[j]
                val aEnd = a.endEpochMillis ?: nowEpochMillis
                val bEnd = b.endEpochMillis ?: nowEpochMillis
                if (a.startEpochMillis == b.startEpochMillis && a.endEpochMillis == b.endEpochMillis) {
                    issues.add(
                        AttendanceValidationIssue(
                            AttendanceIssueSeverity.WARNING,
                            "DUPLICATE_SESSION",
                            "شیفت تکراری شناسایی شد.",
                            "Duplicate session detected."
                        )
                    )
                } else if (a.startEpochMillis < bEnd && b.startEpochMillis < aEnd) {
                    issues.add(
                        AttendanceValidationIssue(
                            AttendanceIssueSeverity.ERROR,
                            "OVERLAPPING_SESSION",
                            "هم‌پوشانی بین دو شیفت کاری وجود دارد.",
                            "Overlapping work sessions detected."
                        )
                    )
                }
            }
        }

        if (hasOpen) {
            issues.add(
                AttendanceValidationIssue(
                    AttendanceIssueSeverity.WARNING,
                    "MISSING_EXIT",
                    "شیفت هنوز بسته نشده است (خروج ثبت نشده).",
                    "Session is currently open (exit missing)."
                )
            )
        }

        // Merge overlapping intervals so actual work duration is NEVER double counted
        val mergedWork = mergeIntervals(intervals)
        val grossMinutes = mergedWork.sumOf { ((it.second - it.first) / MINUTE_MILLIS).toInt() }

        // Breaks
        val unpaidBreakIntervals = mutableListOf<Pair<Long, Long>>()
        var paidBreakMinutes = 0
        for (b in activeBreaks) {
            val bEnd = if (b.isOpen || b.endEpochMillis == null) {
                nowEpochMillis.coerceAtLeast(b.startEpochMillis)
            } else {
                b.endEpochMillis
            }
            if (bEnd <= b.startEpochMillis) continue
            val dur = ((bEnd - b.startEpochMillis) / MINUTE_MILLIS).toInt()
            if (b.isPaidBreak) {
                paidBreakMinutes += dur
            } else {
                unpaidBreakIntervals.add(b.startEpochMillis to bEnd)
            }
        }
        val mergedUnpaidBreaks = mergeIntervals(unpaidBreakIntervals)
        val manualUnpaidBreakMin = mergedUnpaidBreaks.sumOf { ((it.second - it.first) / MINUTE_MILLIS).toInt() }

        // Subtract unpaid breaks from merged work intervals accurately
        val netWorkIntervals = subtractIntervals(mergedWork, mergedUnpaidBreaks)
        var netWorkMinutes = netWorkIntervals.sumOf { ((it.second - it.first) / MINUTE_MILLIS).toInt() }

        // Apply automatic break if configured and no manual unpaid break already recorded.
        // IMPORTANT: trim the work intervals too so night-work minutes never include the auto break.
        var autoBreakApplied = 0
        var adjustedWorkIntervals = netWorkIntervals
        if (schedule != null &&
            schedule.autoBreakMinutes > 0 &&
            !schedule.isAutoBreakPaid &&
            manualUnpaidBreakMin == 0 &&
            grossMinutes >= schedule.autoBreakThresholdMinutes
        ) {
            autoBreakApplied = schedule.autoBreakMinutes.coerceAtMost(netWorkMinutes)
            netWorkMinutes = (netWorkMinutes - autoBreakApplied).coerceAtLeast(0)
            adjustedWorkIntervals = subtractMinutesCentered(netWorkIntervals, autoBreakApplied)
        }

        // Split net work intervals across midnight and night-work window accurately
        val nightWorkMinutes = calculateNightMinutes(
            adjustedWorkIntervals,
            nightStartMinuteOfDay,
            nightEndMinuteOfDay,
            timeZone
        )

        return DayWorkBreakdown(
            grossSessionMinutes = grossMinutes,
            unpaidBreakMinutes = manualUnpaidBreakMin + autoBreakApplied,
            paidBreakMinutes = paidBreakMinutes,
            autoBreakAppliedMinutes = autoBreakApplied,
            netWorkMinutes = netWorkMinutes,
            nightWorkMinutes = nightWorkMinutes,
            earliestEntryMinute = earliestEntry,
            latestExitMinute = latestExit,
            hasOpenSession = hasOpen,
            hasOvernightSession = hasOvernight,
            issues = issues
        )
    }

    fun requiredMinutesForDate(
        date: SimpleDate,
        schedule: WorkScheduleEntity?,
        fallbackMinutes: Int = 440
    ): Int {
        if (schedule == null) return fallbackMinutes
        val dowIndex = JalaliCalendarEngine.persianDayOfWeekIndex(date) // 0=Sat .. 6=Fri
        if (dowIndex == 6) {
            return if (schedule.fridayIsWorkingDay) schedule.defaultRequiredDailyMinutes else 0
        }
        val bitSet = (schedule.workingDaysBitmask and (1 shl dowIndex)) != 0
        if (!bitSet) return 0
        // Thursday short-day override if configured
        if (dowIndex == 5 && schedule.thursdayEndMinuteOfDay != null) {
            return (schedule.thursdayEndMinuteOfDay - schedule.defaultStartMinuteOfDay).coerceAtLeast(0)
        }
        return schedule.defaultRequiredDailyMinutes
    }

    fun mergeIntervals(raw: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        if (raw.isEmpty()) return emptyList()
        val sorted = raw.filter { it.second > it.first }.sortedBy { it.first }
        if (sorted.isEmpty()) return emptyList()
        val result = mutableListOf<Pair<Long, Long>>()
        var curStart = sorted[0].first
        var curEnd = sorted[0].second
        for (i in 1 until sorted.size) {
            val (s, e) = sorted[i]
            if (s <= curEnd) {
                curEnd = maxOf(curEnd, e)
            } else {
                result.add(curStart to curEnd)
                curStart = s
                curEnd = e
            }
        }
        result.add(curStart to curEnd)
        return result
    }

    fun subtractIntervals(
        work: List<Pair<Long, Long>>,
        breaks: List<Pair<Long, Long>>
    ): List<Pair<Long, Long>> {
        if (work.isEmpty()) return emptyList()
        if (breaks.isEmpty()) return work
        val remaining = mutableListOf<Pair<Long, Long>>()
        for ((wStart, wEnd) in work) {
            var segments = mutableListOf(wStart to wEnd)
            for ((bStart, bEnd) in breaks) {
                val next = mutableListOf<Pair<Long, Long>>()
                for ((s, e) in segments) {
                    if (bEnd <= s || bStart >= e) {
                        next.add(s to e)
                    } else {
                        if (bStart > s) next.add(s to bStart)
                        if (bEnd < e) next.add(bEnd to e)
                    }
                }
                segments = next
            }
            remaining.addAll(segments)
        }
        return remaining
    }

    /**
     * Removes [minutesToRemove] from the middle of the concatenated work timeline so an
     * unpaid automatic break is taken around the midpoint of the worked period.
     * The returned intervals are still real epoch-millisecond ranges, so night-window
     * intersection remains exact.
     */
    fun subtractMinutesCentered(
        intervals: List<Pair<Long, Long>>,
        minutesToRemove: Int
    ): List<Pair<Long, Long>> {
        if (minutesToRemove <= 0 || intervals.isEmpty()) return intervals
        val totalMs = intervals.sumOf { (it.second - it.first).coerceAtLeast(0L) }
        if (totalMs <= 0L) return intervals
        val removeMs = minOf(minutesToRemove * MINUTE_MILLIS, totalMs)
        val cutStart = (totalMs - removeMs) / 2L
        val cutEnd = cutStart + removeMs
        val result = mutableListOf<Pair<Long, Long>>()
        var position = 0L
        for ((start, end) in intervals) {
            val length = (end - start).coerceAtLeast(0L)
            val localStart = position
            val localEnd = position + length
            position = localEnd
            if (length <= 0L) continue
            if (localEnd <= cutStart || localStart >= cutEnd) {
                result.add(start to end)
            } else {
                if (cutStart > localStart) {
                    val leftEnd = start + (cutStart - localStart)
                    if (leftEnd > start) result.add(start to leftEnd)
                }
                if (cutEnd < localEnd) {
                    val rightStart = start + (cutEnd - localStart)
                    if (end > rightStart) result.add(rightStart to end)
                }
            }
        }
        return result
    }

    /**
     * Exact minute-level night-window overlap across midnight and multi-day spans.
     */
    fun calculateNightMinutes(
        intervals: List<Pair<Long, Long>>,
        nightStartMin: Int,
        nightEndMin: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        if (intervals.isEmpty() || nightStartMin == nightEndMin) return 0
        var totalNightMinutes = 0
        val cal = Calendar.getInstance(timeZone)

        for ((startMs, endMs) in intervals) {
            val startMinEpoch = startMs / MINUTE_MILLIS
            val endMinEpoch = endMs / MINUTE_MILLIS
            if (endMinEpoch <= startMinEpoch) continue

            // Step through each calendar minute only via fast day-segment intersection
            var cursor = startMs
            while (cursor < endMs) {
                cal.timeInMillis = cursor
                val dayStartCal = Calendar.getInstance(timeZone).apply {
                    set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val dayStartMs = dayStartCal.timeInMillis
                val nextDayMs = dayStartCal.apply { add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
                val segEnd = minOf(endMs, nextDayMs)

                val nightWindows = if (nightStartMin > nightEndMin) {
                    // Crosses midnight: [00:00, nightEnd) and [nightStart, 24:00)
                    listOf(
                        dayStartMs to (dayStartMs + nightEndMin * MINUTE_MILLIS),
                        (dayStartMs + nightStartMin * MINUTE_MILLIS) to nextDayMs
                    )
                } else {
                    listOf(
                        (dayStartMs + nightStartMin * MINUTE_MILLIS) to (dayStartMs + nightEndMin * MINUTE_MILLIS)
                    )
                }

                for ((nwStart, nwEnd) in nightWindows) {
                    val overlapStart = maxOf(cursor, nwStart)
                    val overlapEnd = minOf(segEnd, nwEnd)
                    if (overlapEnd > overlapStart) {
                        totalNightMinutes += ((overlapEnd - overlapStart) / MINUTE_MILLIS).toInt()
                    }
                }
                cursor = segEnd
            }
        }
        return totalNightMinutes
    }
}
