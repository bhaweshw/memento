package app.capsule.focus.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil

const val MINUTE_MS = 60_000L
const val DAY_MINUTES = 1_440

data class WorkPlan(
    val manualMinutes: Int,
    val startMinute: Int,
    val endMinute: Int,
    val restMask: Int,
) {
    init {
        require(manualMinutes in 1..DAY_MINUTES)
        require(startMinute in 0 until endMinute && endMinute <= DAY_MINUTES)
    }

    fun isRest(date: LocalDate): Boolean = (restMask and (1 shl (date.dayOfWeek.value - 1))) != 0
}

data class WorkDay(val date: LocalDate, val minimumMs: Long, val rest: Boolean)
data class DailyProgress(val date: LocalDate, val workedMs: Long, val meaningful: Boolean)
data class CapsuleTarget(val scaleMs: Long, val minimumMs: Long, val referenceDay: LocalDate?)
data class Pace(val expectedMs: Long, val gapMs: Long, val remainingWorkMs: Long, val isWorkWindow: Boolean) {
    val isBehind: Boolean get() = isWorkWindow && gapMs >= 20 * MINUTE_MS
}

fun chooseTarget(date: LocalDate, manualMinutes: Int, eligibleDays: Collection<DailyProgress>): CapsuleTarget {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val eligible = eligibleDays.filter { it.date < date && it.workedMs > 0 }
    val earlierThisWeek = eligible.filter { it.date >= monday }
    val previousWeek = eligible.maxOfOrNull { it.date }
        ?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val candidates = earlierThisWeek.ifEmpty {
        if (previousWeek == null) emptyList()
        else eligible.filter { it.date >= previousWeek && it.date < previousWeek.plusDays(7) }
    }
    val best = candidates.maxWithOrNull(compareBy<DailyProgress> { it.workedMs }.thenBy { it.date })
    if (best == null) {
        val fallbackMs = manualMinutes * MINUTE_MS
        return CapsuleTarget(ceil(fallbackMs / 0.9).toLong(), fallbackMs, null)
    }
    return CapsuleTarget(best.workedMs, (best.workedMs * 9 + 9) / 10, best.date)
}

fun computePace(plan: WorkPlan, date: LocalDate, localMinute: Int, minimumMs: Long, workedMs: Long): Pace {
    val elapsedMinutes = (localMinute - plan.startMinute).coerceIn(0, plan.endMinute - plan.startMinute)
    val availableMinutes = (plan.endMinute - maxOf(plan.startMinute, localMinute)).coerceAtLeast(0)
    val expectedMs = if (plan.isRest(date)) 0L
        else minimumMs * elapsedMinutes / (plan.endMinute - plan.startMinute)
    return Pace(
        expectedMs = expectedMs,
        gapMs = (expectedMs - workedMs).coerceAtLeast(0),
        remainingWorkMs = if (plan.isRest(date)) 0 else availableMinutes * MINUTE_MS,
        isWorkWindow = !plan.isRest(date) && localMinute in plan.startMinute until plan.endMinute,
    )
}

fun qualityStreak(today: LocalDate, plans: Collection<WorkDay>, progress: Map<LocalDate, DailyProgress>): Int {
    val byDay = plans.associateBy { it.date }
    val earliest = plans.minOfOrNull { it.date } ?: return 0
    var current = today
    var streak = 0
    while (current >= earliest) {
        val plan = byDay[current] ?: break
        if (!plan.rest) {
            val day = progress[current]
            val qualifies = day != null && day.workedMs >= plan.minimumMs && day.meaningful
            if (qualifies) streak++
            else if (current != today) break
        }
        current = current.minusDays(1)
    }
    return streak
}

data class WorkSlice(val date: LocalDate, val durationMs: Long)

fun splitByDate(startWallMs: Long, durationMs: Long, zone: ZoneId): List<WorkSlice> {
    if (durationMs <= 0) return emptyList()
    var cursor = startWallMs
    val end = startWallMs + durationMs
    return buildList {
        while (cursor < end) {
            val date = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
            val midnight = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val sliceEnd = minOf(end, midnight)
            add(WorkSlice(date, sliceEnd - cursor))
            cursor = sliceEnd
        }
    }
}

data class TimerAnchor(
    val startedElapsedMs: Long,
    val startedWallMs: Long,
    val bootCount: Int,
)

data class ClockSample(val elapsedMs: Long, val wallMs: Long, val bootCount: Int)

fun activeDuration(anchor: TimerAnchor, now: ClockSample, remainingMs: Long?): Long? {
    val elapsed = now.elapsedMs - anchor.startedElapsedMs
    // The elapsed clock restarts after a reboot. Its difference is safe only inside this boot.
    if (now.bootCount != anchor.bootCount || elapsed < 0) return null
    // When the boot marker is unavailable, require the two clocks to agree reasonably closely.
    if (now.bootCount < 0 && kotlin.math.abs(now.wallMs - anchor.startedWallMs - elapsed) > 5 * MINUTE_MS) {
        return null
    }
    return remainingMs?.let { elapsed.coerceAtMost(it.coerceAtLeast(0)) } ?: elapsed
}
