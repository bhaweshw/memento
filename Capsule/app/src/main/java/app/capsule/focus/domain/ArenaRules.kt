package app.capsule.focus.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class ArenaDayStatus { QUALIFIED, REACHABLE, OUT_OF_REACH, REST }

data class ArenaScore(
    val minimumMs: Long,
    val gapToMinimumMs: Long,
    val percentOfMinimum: Int,
    val percentOfBest: Int,
    val blocksNeeded: Int,
    val completedBlocks: Int,
    val totalBlocks: Int,
    val status: ArenaDayStatus,
)

fun computeArenaScore(
    workedMs: Long,
    minimumMs: Long,
    scaleMs: Long,
    remainingWorkMs: Long,
    rest: Boolean,
    blockMinutes: Int = 25,
): ArenaScore {
    val blockMs = (blockMinutes.coerceAtLeast(1)) * MINUTE_MS
    val gap = (minimumMs - workedMs).coerceAtLeast(0L)
    val pctMin = if (minimumMs > 0L) ((workedMs * 100.0) / minimumMs).roundToInt() else 0
    val pctBest = if (scaleMs > 0L) ((workedMs * 100.0) / scaleMs).roundToInt() else 0
    val totalBlocks = if (minimumMs > 0L) ceil(minimumMs.toDouble() / blockMs).toInt().coerceAtLeast(1) else 1
    val completedBlocks = (workedMs / blockMs).toInt().coerceIn(0, totalBlocks)
    val blocksNeeded = if (gap == 0L) 0 else ceil(gap.toDouble() / blockMs).toInt()
    val status = when {
        rest -> ArenaDayStatus.REST
        gap == 0L -> ArenaDayStatus.QUALIFIED
        gap <= remainingWorkMs -> ArenaDayStatus.REACHABLE
        else -> ArenaDayStatus.OUT_OF_REACH
    }
    return ArenaScore(
        minimumMs = minimumMs,
        gapToMinimumMs = gap,
        percentOfMinimum = pctMin,
        percentOfBest = pctBest,
        blocksNeeded = blocksNeeded,
        completedBlocks = completedBlocks,
        totalBlocks = totalBlocks,
        status = status,
    )
}

enum class CalendarCellState { HIT, MISS, REST, TODAY, UPCOMING, EMPTY }

data class CalendarCell(val date: LocalDate, val state: CalendarCellState)

fun buildStreakCalendar(
    today: LocalDate,
    plans: Collection<WorkDay>,
    progress: Map<LocalDate, DailyProgress>,
    days: Int = 28,
): List<CalendarCell> {
    val byDay = plans.associateBy { it.date }
    val start = today.minusDays((days - 5).toLong().coerceAtLeast(0L))
    return (0 until days).map { offset ->
        val date = start.plusDays(offset.toLong())
        val plan = byDay[date]
        val day = progress[date]
        val qualified = plan != null && !plan.rest && day != null && day.workedMs >= plan.minimumMs && day.meaningful
        val state = when {
            date > today -> CalendarCellState.UPCOMING
            date == today -> if (qualified) CalendarCellState.HIT else CalendarCellState.TODAY
            plan == null -> CalendarCellState.EMPTY
            plan.rest -> CalendarCellState.REST
            qualified -> CalendarCellState.HIT
            else -> CalendarCellState.MISS
        }
        CalendarCell(date, state)
    }
}

enum class WeekDayState { HIT, MISS, NOW, REST, EMPTY }

data class WeekBarDay(
    val date: LocalDate,
    val workedMs: Long,
    val minimumMs: Long,
    val percentOfPeak: Int,
    val state: WeekDayState,
)

fun buildWeekBars(
    today: LocalDate,
    plans: Collection<WorkDay>,
    progress: Map<LocalDate, DailyProgress>,
    fallbackScaleMs: Long,
): List<WeekBarDay> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val byDay = plans.associateBy { it.date }
    val days = (0L..6L).map { monday.plusDays(it) }
    val peakMs = maxOf(
        fallbackScaleMs,
        days.maxOfOrNull { progress[it]?.workedMs ?: 0L } ?: 0L,
        1L,
    )
    return days.map { date ->
        val plan = byDay[date]
        val day = progress[date]
        val worked = day?.workedMs ?: 0L
        val qualified = plan != null && !plan.rest && day != null && worked >= plan.minimumMs && day.meaningful
        val state = when {
            date > today -> WeekDayState.EMPTY
            date == today -> when {
                plan?.rest == true -> WeekDayState.REST
                qualified -> WeekDayState.HIT
                else -> WeekDayState.NOW
            }
            plan?.rest == true -> WeekDayState.REST
            qualified -> WeekDayState.HIT
            plan != null -> WeekDayState.MISS
            else -> WeekDayState.EMPTY
        }
        WeekBarDay(
            date = date,
            workedMs = worked,
            minimumMs = plan?.minimumMs ?: 0L,
            percentOfPeak = ((worked * 100.0) / peakMs).roundToInt().coerceIn(0, 100),
            state = state,
        )
    }
}

data class WeeklyLeak(val date: LocalDate, val shortfallMs: Long)

fun findWeeklyLeak(
    today: LocalDate,
    plans: Collection<WorkDay>,
    progress: Map<LocalDate, DailyProgress>,
): WeeklyLeak? {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val byDay = plans.associateBy { it.date }
    var worst: WeeklyLeak? = null
    var cursor = monday
    while (cursor < today) {
        val plan = byDay[cursor]
        if (plan != null && !plan.rest) {
            val day = progress[cursor]
            val worked = day?.workedMs ?: 0L
            val qualified = day != null && worked >= plan.minimumMs && day.meaningful
            if (!qualified) {
                val shortfall = (plan.minimumMs - worked).coerceAtLeast(0L)
                if (worst == null || shortfall > worst.shortfallMs) {
                    worst = WeeklyLeak(cursor, shortfall)
                }
            }
        }
        cursor = cursor.plusDays(1)
    }
    return worst
}

data class SessionSample(
    val endedAtMs: Long,
    val durationMs: Long,
    val meaningful: Boolean,
)

data class PowerHourWindow(val startHour: Int, val endHour: Int, val label: String)

fun computePowerHours(sessions: Collection<SessionSample>, zone: ZoneId): PowerHourWindow? {
    val buckets = LongArray(12) // 2-hour buckets: [0..2), [2..4), ..., [22..24)
    var hasMeaningful = false
    for (session in sessions) {
        if (!session.meaningful || session.durationMs <= 0L) continue
        val startMs = (session.endedAtMs - session.durationMs).coerceAtLeast(0L)
        val hour = Instant.ofEpochMilli(startMs).atZone(zone).hour
        buckets[hour / 2] += session.durationMs
        hasMeaningful = true
    }
    if (!hasMeaningful) return null
    var bestIdx = 0
    for (i in 1 until buckets.size) {
        if (buckets[i] > buckets[bestIdx]) bestIdx = i
    }
    if (buckets[bestIdx] <= 0L) return null
    val startHour = bestIdx * 2
    val endHour = startHour + 2
    return PowerHourWindow(startHour, endHour, "${formatHour(startHour)}–${formatHour(endHour)}")
}

private fun formatHour(hour24: Int): String {
    val normalized = ((hour24 % 24) + 24) % 24
    val suffix = if (normalized < 12) "AM" else "PM"
    val hour12 = when (normalized % 12) {
        0 -> 12
        else -> normalized % 12
    }
    return "$hour12 $suffix"
}

data class GoalTargetInput(val plannedMinutes: Int, val done: Boolean)

fun computeGoalHealth(targets: Collection<GoalTargetInput>): Int? {
    if (targets.isEmpty()) return null
    val totalMinutes = targets.sumOf { it.plannedMinutes.coerceAtLeast(1) }
    val doneMinutes = targets.filter { it.done }.sumOf { it.plannedMinutes.coerceAtLeast(1) }
    return ((doneMinutes * 100.0) / totalMinutes).roundToInt().coerceIn(0, 100)
}
