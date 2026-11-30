package com.example.util

import com.example.data.DutyRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class DutyInterval(
    val startMs: Long,
    val endMs: Long,
    val isOngoing: Boolean
) {
    val durationMillis: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class DutyHoursSnapshot(
    val todayMillis: Long = 0L,
    val monthMillis: Long = 0L,
    val currentShiftElapsedMillis: Long = 0L,
    val isOngoing: Boolean = false,
    val activeShiftStartMs: Long? = null
) {
    val todayMinutes: Long get() = todayMillis / 60_000L
    val monthMinutes: Long get() = monthMillis / 60_000L
    val currentShiftMinutes: Long get() = currentShiftElapsedMillis / 60_000L
}

object DutyHoursCalculator {

    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    /**
     * Pairs chronological ON_DUTY and OFF_DUTY records across day boundaries,
     * preserving ongoing shifts up to [nowMs] and accounting for any orphan
     * explicit-duration OFF_DUTY entries.
     */
    fun extractIntervals(
        records: List<DutyRecord>,
        nowMs: Long = System.currentTimeMillis(),
        isOfficiallyOnDuty: Boolean? = null
    ): List<DutyInterval> {
        if (records.isEmpty()) return emptyList()
        val sorted = records.sortedBy { it.timestamp }
        val intervals = mutableListOf<DutyInterval>()
        var openOnDutyStartMs: Long? = null

        for (record in sorted) {
            when (record.type) {
                "ON_DUTY" -> {
                    openOnDutyStartMs = record.timestamp
                }
                "OFF_DUTY" -> {
                    val start = openOnDutyStartMs
                    if (start != null && record.timestamp >= start) {
                        val rawEnd = record.timestamp
                        val explicitMillis = if (record.dutyDurationMinutes > 0L) {
                            record.dutyDurationMinutes * 60_000L
                        } else {
                            0L
                        }
                        // Use real elapsed timestamp difference; if explicit minutes matches closely or rawEnd==start, prefer best non-zero
                        val end = if (rawEnd > start) {
                            rawEnd
                        } else if (explicitMillis > 0L) {
                            start + explicitMillis
                        } else {
                            start
                        }
                        if (end > start) {
                            intervals.add(DutyInterval(startMs = start, endMs = end, isOngoing = false))
                        }
                        openOnDutyStartMs = null
                    } else if (start == null && record.dutyDurationMinutes > 0L) {
                        // Orphan OFF_DUTY with recorded shift length (e.g., ON_DUTY occurred before loaded range)
                        val durMs = record.dutyDurationMinutes * 60_000L
                        val synthStart = (record.timestamp - durMs).coerceAtLeast(0L)
                        if (record.timestamp > synthStart) {
                            intervals.add(DutyInterval(startMs = synthStart, endMs = record.timestamp, isOngoing = false))
                        }
                    }
                }
            }
        }

        val activeStart = openOnDutyStartMs
        if (activeStart != null && isOfficiallyOnDuty != false && nowMs >= activeStart) {
            intervals.add(DutyInterval(startMs = activeStart, endMs = nowMs, isOngoing = true))
        }
        return intervals
    }

    fun computeOverlapMillis(
        intervals: List<DutyInterval>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Long {
        if (intervals.isEmpty() || windowEndMs <= windowStartMs) return 0L
        var total = 0L
        for (interval in intervals) {
            val s = max(interval.startMs, windowStartMs)
            val e = min(interval.endMs, windowEndMs)
            if (e > s) {
                total += (e - s)
            }
        }
        return total
    }

    fun getDayWindowMillis(dateKey: String): Pair<Long, Long>? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
                isLenient = false
            }
            val parsed = sdf.parse(dateKey.trim()) ?: return null
            val cal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            val end = cal.timeInMillis
            Pair(start, end)
        } catch (_: Exception) {
            null
        }
    }

    fun getTodayWindowMillis(nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val end = min(cal.timeInMillis, nowMs.coerceAtLeast(start))
        return Pair(start, end)
    }

    fun getCurrentMonthWindowMillis(nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = min(cal.timeInMillis, nowMs.coerceAtLeast(start))
        return Pair(start, end)
    }

    fun computeDutyMinutesForDateKey(
        allRecords: List<DutyRecord>,
        dateKey: String,
        nowMs: Long = System.currentTimeMillis(),
        isOfficiallyOnDuty: Boolean? = null
    ): Long {
        val (dayStart, rawDayEnd) = getDayWindowMillis(dateKey) ?: return 0L
        val effectiveEnd = min(rawDayEnd, nowMs)
        if (effectiveEnd <= dayStart) return 0L
        val intervals = extractIntervals(allRecords, nowMs = nowMs, isOfficiallyOnDuty = isOfficiallyOnDuty)
        val overlapMs = computeOverlapMillis(intervals, dayStart, effectiveEnd)
        return overlapMs / 60_000L
    }

    fun computeSnapshot(
        allRecords: List<DutyRecord>,
        nowMs: Long = System.currentTimeMillis(),
        isOfficiallyOnDuty: Boolean? = null
    ): DutyHoursSnapshot {
        val intervals = extractIntervals(
            records = allRecords,
            nowMs = nowMs,
            isOfficiallyOnDuty = isOfficiallyOnDuty
        )
        val (todayStart, todayEnd) = getTodayWindowMillis(nowMs)
        val (monthStart, monthEnd) = getCurrentMonthWindowMillis(nowMs)

        val todayMs = computeOverlapMillis(intervals, todayStart, todayEnd)
        val monthMs = computeOverlapMillis(intervals, monthStart, monthEnd)
        val activeInterval = intervals.lastOrNull { it.isOngoing }
        val activeElapsedMs = activeInterval?.durationMillis ?: 0L

        return DutyHoursSnapshot(
            todayMillis = todayMs,
            monthMillis = monthMs,
            currentShiftElapsedMillis = activeElapsedMs,
            isOngoing = activeInterval != null,
            activeShiftStartMs = activeInterval?.startMs
        )
    }

    fun computeTotalDutyMillisInRange(
        allRecords: List<DutyRecord>,
        startDateKey: String,
        endDateKey: String,
        nowMs: Long = System.currentTimeMillis(),
        isOfficiallyOnDuty: Boolean? = null
    ): Long {
        val startMs = getDayWindowMillis(startDateKey)?.first ?: 0L
        val rawEndMs = getDayWindowMillis(endDateKey)?.second ?: Long.MAX_VALUE
        val effectiveEndMs = min(rawEndMs, nowMs)
        if (effectiveEndMs <= startMs) return 0L
        val intervals = extractIntervals(allRecords, nowMs = nowMs, isOfficiallyOnDuty = isOfficiallyOnDuty)
        return computeOverlapMillis(intervals, startMs, effectiveEndMs)
    }

    fun formatHoursMinutesSinhala(totalMinutes: Long): String {
        val safeMins = totalMinutes.coerceAtLeast(0L)
        val hours = safeMins / 60L
        val mins = safeMins % 60L
        return if (hours > 0L) {
            "${hours}h ${mins}m ($hours පැය $mins මිනි)"
        } else {
            "${mins}m ($mins මිනි)"
        }
    }

    fun formatLiveStopwatchHms(elapsedMillis: Long): String {
        val totalSec = (elapsedMillis / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }
}
