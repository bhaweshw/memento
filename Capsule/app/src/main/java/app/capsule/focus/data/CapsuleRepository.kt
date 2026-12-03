package app.capsule.focus.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.room.withTransaction
import app.capsule.focus.domain.ClockSample
import app.capsule.focus.domain.DailyProgress
import app.capsule.focus.domain.MINUTE_MS
import app.capsule.focus.domain.TimerAnchor
import app.capsule.focus.domain.WorkDay
import app.capsule.focus.domain.WorkPlan
import app.capsule.focus.domain.activeDuration
import app.capsule.focus.domain.chooseTarget
import app.capsule.focus.domain.computePace
import app.capsule.focus.domain.qualityStreak
import app.capsule.focus.domain.splitByDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

enum class Outcome(val label: String) {
    PROGRESS("Made progress"),
    DONE("Target finished"),
    BLOCKED("Blocked"),
    TIME_ONLY("Time only"),
}

data class TimerReading(
    val recordedMs: Long,
    val unconfirmedMs: Long?,
    val limitMs: Long?,
    val interrupted: Boolean,
) {
    val totalMs: Long get() = recordedMs + (unconfirmedMs ?: 0)
    val expired: Boolean get() = limitMs != null && totalMs >= limitMs
    val displayMs: Long get() = limitMs?.let { (it - totalMs).coerceAtLeast(0) } ?: totalMs
}

data class DailySnapshot(
    val date: LocalDate,
    val settings: PlanSettings,
    val plan: DayPlan?,
    val plans: List<DayPlan> = emptyList(),
    val work: Map<LocalDate, DailyProgress>,
    val streak: Int,
    val goals: List<Goal>,
    val targets: List<Target>,
    val active: ActiveFocus?,
    val activePreviouslyLoggedTodayMs: Long,
    val recentSessions: List<FocusSession>,
) {
    val workedMs: Long get() = work[date]?.workedMs ?: 0
    val nextTarget: Target? get() = targets.firstOrNull { !it.done }
    val activeTarget: Target? get() = targets.firstOrNull { it.id == active?.targetId }

    fun pace(now: ClockSample) = plan?.let {
        val time = Instant.ofEpochMilli(now.wallMs).atZone(ZoneId.systemDefault())
        computePace(settings.workPlan(), date, time.hour * 60 + time.minute, it.minimumMs, workedMs)
    }

    fun liveToday(now: ClockSample): Long {
        val focus = active ?: return 0
        val zone = ZoneId.of(focus.zoneId)
        val live = if (focus.startedWallMs == null) 0 else {
            splitByDate(focus.startedWallMs, focus.duration(now) ?: 0, zone)
                .firstOrNull { it.date == date }?.durationMs ?: 0
        }
        return activePreviouslyLoggedTodayMs + live
    }
}

fun PlanSettings.workPlan() = WorkPlan(manualMinutes, startMinute, endMinute, restMask)

fun ActiveFocus.duration(now: ClockSample): Long? {
    val elapsed = startedElapsedMs ?: return null
    val wall = startedWallMs ?: return null
    return activeDuration(TimerAnchor(elapsed, wall, bootCount), now, plannedMs?.minus(bankedMs))
}

fun ActiveFocus.read(now: ClockSample): TimerReading {
    val duration = duration(now)
    return TimerReading(bankedMs, duration, plannedMs, startedElapsedMs != null && duration == null)
}

class CapsuleRepository(context: Context) {
    private val app = context.applicationContext
    private val db = CapsuleDatabase.get(app)
    private val dao = db.capsule()
    private val bootCount = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun clock() = ClockSample(SystemClock.elapsedRealtime(), System.currentTimeMillis(), bootCount)

    private fun today(now: ClockSample): LocalDate =
        Instant.ofEpochMilli(now.wallMs).atZone(ZoneId.systemDefault()).toLocalDate()

    suspend fun snapshot(now: ClockSample = clock()): DailySnapshot = db.withTransaction {
        val date = today(now)
        val settings = dao.settings() ?: PlanSettings()
        val work = dao.workByDay().associate { total ->
            val day = LocalDate.parse(total.date)
            day to DailyProgress(day, total.workedMs, total.meaningful)
        }
        val plans = if (settings.setupComplete) ensureDays(date, settings, work) else emptyList()
        val currentPlan = plans.lastOrNull { it.date == date.toString() }
        val active = dao.active()
        val staged = active?.let { focus ->
            dao.segments(focus.sessionId).sumOf { segment ->
                splitByDate(segment.startWallMs, segment.durationMs, ZoneId.of(segment.zoneId))
                    .filter { it.date == date }.sumOf { it.durationMs }
            }
        } ?: 0
        DailySnapshot(
            date = date,
            settings = settings,
            plan = currentPlan,
            plans = plans,
            work = work,
            streak = qualityStreak(today(now), plans.map {
                WorkDay(LocalDate.parse(it.date), it.minimumMs, it.rest)
            }, work),
            goals = dao.goals(),
            targets = dao.targets(),
            active = active,
            activePreviouslyLoggedTodayMs = staged,
            recentSessions = dao.recentSessions(),
        )
    }

    private suspend fun ensureDays(
        date: LocalDate,
        settings: PlanSettings,
        work: Map<LocalDate, DailyProgress>,
    ): List<DayPlan> {
        val plans = dao.plansThrough(date.toString()).toMutableList()
        val earliestBackfill = date.minusDays(31)
        var next = plans.lastOrNull()?.let { LocalDate.parse(it.date).plusDays(1) } ?: date
        next = maxOf(next, earliestBackfill)
        val eligible = work.values.filter { value -> plans.any { it.date == value.date.toString() && !it.rest } }
        while (next <= date) {
            val target = chooseTarget(next, settings.manualMinutes, eligible)
            val plan = DayPlan(
                next.toString(), target.minimumMs, target.scaleMs, target.referenceDay?.toString(),
                settings.workPlan().isRest(next),
            )
            dao.putPlan(plan)
            plans.add(plan)
            next = next.plusDays(1)
        }
        return plans
    }

    suspend fun saveSettings(settings: PlanSettings) = db.withTransaction {
        val settingsWithSetup = settings.copy(setupComplete = true)
        settingsWithSetup.workPlan()
        val previousSettings = dao.settings()
        dao.putSettings(settingsWithSetup)

        val date = today(clock())
        val saved = dao.planFor(date.toString())
        if (saved != null) {
            val rest = settingsWithSetup.workPlan().isRest(date)
            val revised = if (saved.referenceDate == null && previousSettings?.manualMinutes != settings.manualMinutes) {
                val manual = chooseTarget(date, settings.manualMinutes, emptyList())
                saved.copy(minimumMs = manual.minimumMs, scaleMs = manual.scaleMs, rest = rest)
            } else saved.copy(rest = rest)
            dao.putPlan(revised)
        }
    }

    suspend fun addGoal(title: String, due: String?) {
        require(title.isNotBlank() && title.length <= 100)
        dao.addGoal(Goal(UUID.randomUUID().toString(), title.trim(), due))
    }

    suspend fun addTarget(title: String, goalId: String?, minutes: Int, highStakes: Boolean, due: String?) {
        require(title.isNotBlank() && title.length <= 100 && minutes in 1..480)
        dao.addTarget(Target(UUID.randomUUID().toString(), title.trim(), goalId, minutes, highStakes, due, clock().wallMs))
    }

    suspend fun markTarget(id: String, done: Boolean) = dao.markTarget(id, done)

    suspend fun start(targetId: String?, minutes: Int?) = db.withTransaction {
        if (dao.active() != null || dao.settings()?.setupComplete != true) return@withTransaction
        if (targetId != null && dao.target(targetId)?.done != false) return@withTransaction
        require(minutes == null || minutes in 1..480)
        val now = clock()
        dao.putActive(
            ActiveFocus(
                sessionId = UUID.randomUUID().toString(),
                targetId = targetId,
                plannedMs = minutes?.times(MINUTE_MS),
                bankedMs = 0,
                startedElapsedMs = now.elapsedMs,
                startedWallMs = now.wallMs,
                bootCount = now.bootCount,
                zoneId = ZoneId.systemDefault().id,
            ),
        )
    }

    suspend fun pause() = db.withTransaction {
        val focus = dao.active() ?: return@withTransaction
        dao.putActive(closeSegment(focus, clock()))
    }

    suspend fun resume() = db.withTransaction {
        val focus = dao.active() ?: return@withTransaction
        val now = clock()
        val reading = focus.read(now)
        if (reading.expired || (focus.startedElapsedMs != null && !reading.interrupted)) return@withTransaction
        dao.putActive(
            focus.copy(
                startedElapsedMs = now.elapsedMs,
                startedWallMs = now.wallMs,
                bootCount = now.bootCount,
                zoneId = ZoneId.systemDefault().id,
            ),
        )
    }

    private suspend fun closeSegment(focus: ActiveFocus, now: ClockSample): ActiveFocus {
        val duration = focus.duration(now) ?: 0
        val startedWall = focus.startedWallMs
        if (duration > 0 && startedWall != null) {
            dao.addSegment(
                FocusSegment(
                    sessionId = focus.sessionId, startWallMs = startedWall,
                    durationMs = duration, zoneId = focus.zoneId,
                ),
            )
        }
        return focus.copy(bankedMs = focus.bankedMs + duration, startedElapsedMs = null, startedWallMs = null)
    }

    suspend fun finish(outcome: Outcome) = db.withTransaction {
        val original = dao.active() ?: return@withTransaction
        val now = clock()
        val focus = closeSegment(original, now)
        val totals = dao.segments(focus.sessionId)
            .flatMap { splitByDate(it.startWallMs, it.durationMs, ZoneId.of(it.zoneId)) }
            .groupBy { it.date }
        val lastDate = totals.keys.maxOrNull()
        if (lastDate != null) {
            dao.addSession(FocusSession(focus.sessionId, focus.targetId, now.wallMs, focus.bankedMs, outcome.name))
            val meaningful = outcome == Outcome.PROGRESS || outcome == Outcome.DONE
            dao.addCredits(totals.entries.map { (date, slices) ->
                WorkCredit(focus.sessionId, date.toString(), slices.sumOf { it.durationMs }, meaningful && date == lastDate)
            })
        }
        if (outcome == Outcome.DONE) focus.targetId?.let { dao.markTarget(it, true) }
        dao.clearSegments(focus.sessionId)
        dao.clearActive()
    }

    suspend fun discard() = db.withTransaction {
        val focus = dao.active() ?: return@withTransaction
        dao.clearSegments(focus.sessionId)
        dao.clearActive()
    }
}
