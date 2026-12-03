package app.capsule.focus.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusRulesTest {
    private val wed = LocalDate.of(2026, 12, 2)

    @Test fun usesCurrentWeekBestWithoutCountingTodayOrFutureDays() {
        val days = listOf(
            day(wed.minusDays(4), 450), day(wed.minusDays(2), 360),
            day(wed.minusDays(1), 300), day(wed, 480), day(wed.plusDays(1), 500),
        )
        val result = chooseTarget(wed, 120, days)
        assertEquals(wed.minusDays(2), result.referenceDay)
        assertEquals(360 * MINUTE_MS, result.scaleMs)
        assertEquals(324 * MINUTE_MS, result.minimumMs)
    }

    @Test fun fallsBackToMostRecentTrackedWeekThenManualTarget() {
        val monday = wed.minusDays(2)
        val days = listOf(day(monday.minusDays(10), 500), day(monday.minusDays(2), 240))
        assertEquals(216 * MINUTE_MS, chooseTarget(monday, 120, days).minimumMs)
        assertEquals(120 * MINUTE_MS, chooseTarget(monday, 120, emptyList()).minimumMs)
        assertNull(chooseTarget(monday, 120, emptyList()).referenceDay)
    }

    @Test fun paceUsesOnlyTheWorkWindowAndPausesOnRestDays() {
        val work = WorkPlan(120, 9 * 60, 13 * 60, 1 shl 2)
        val working = wed.minusDays(1)
        val pace = computePace(work, working, 11 * 60, 120 * MINUTE_MS, 20 * MINUTE_MS)
        assertEquals(60 * MINUTE_MS, pace.expectedMs)
        assertEquals(40 * MINUTE_MS, pace.gapMs)
        assertTrue(pace.isBehind)
        assertFalse(computePace(work, wed, 11 * 60, 120 * MINUTE_MS, 0).isBehind)
        assertEquals(0L, computePace(work, working, 14 * 60, 120 * MINUTE_MS, 0).remainingWorkMs)
    }

    @Test fun ongoingDayAndRestDayPreserveStreakButTimeOnlyDoesNotQualify() {
        val mon = wed.minusDays(2)
        val tue = wed.minusDays(1)
        val plans = listOf(WorkDay(mon, 120 * MINUTE_MS, false), WorkDay(tue, 120 * MINUTE_MS, true),
            WorkDay(wed, 120 * MINUTE_MS, false))
        val progress = listOf(day(mon, 120), day(wed, 140, meaningful = false)).associateBy { it.date }
        assertEquals(1, qualityStreak(wed, plans, progress))
        assertEquals(0, qualityStreak(wed.plusDays(1), plans + WorkDay(wed.plusDays(1), 120 * MINUTE_MS, false), progress))
    }

    @Test fun timerCapsCountdownAndRejectsBootChanges() {
        val anchor = TimerAnchor(1_000, 1_000_000, 7)
        assertEquals(2_000L, activeDuration(anchor, ClockSample(3_600, 1_002_600, 7), 2_000))
        assertEquals(2_600L, activeDuration(anchor, ClockSample(3_600, 1_100_000, 7), null))
        assertNull(activeDuration(anchor, ClockSample(3_600, 1_002_600, 8), null))
        assertNull(activeDuration(anchor, ClockSample(900, 1_002_600, 7), null))
    }

    @Test fun splitsWorkAtMidnightInItsOwnTimeZone() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = Instant.parse("2026-12-02T18:20:00Z").toEpochMilli()
        val slices = splitByDate(start, 20 * MINUTE_MS, zone)
        assertEquals(listOf(WorkSlice(wed, 10 * MINUTE_MS), WorkSlice(wed.plusDays(1), 10 * MINUTE_MS)), slices)
    }

    @Test fun splitsAWholeShortDayAcrossDaylightSavingBoundary() {
        val zone = ZoneId.of("America/New_York")
        val start = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli()
        val slices = splitByDate(start, 24 * 60 * MINUTE_MS, zone)
        assertEquals(23 * 60 * MINUTE_MS, slices.first().durationMs)
        assertEquals(60 * MINUTE_MS, slices.last().durationMs)
    }

    @Test fun arenaScoreRounds170Of324To52PercentAndDetectsReachability() {
        val score = computeArenaScore(
            workedMs = 170 * MINUTE_MS,
            minimumMs = 324 * MINUTE_MS,
            scaleMs = 360 * MINUTE_MS,
            remainingWorkMs = 180 * MINUTE_MS,
            rest = false,
        )
        assertEquals(52, score.percentOfMinimum)
        assertEquals(47, score.percentOfBest)
        assertEquals(154 * MINUTE_MS, score.gapToMinimumMs)
        assertEquals(7, score.blocksNeeded)
        assertEquals(ArenaDayStatus.REACHABLE, score.status)

        val outOfReach = computeArenaScore(
            workedMs = 170 * MINUTE_MS,
            minimumMs = 324 * MINUTE_MS,
            scaleMs = 360 * MINUTE_MS,
            remainingWorkMs = 90 * MINUTE_MS,
            rest = false,
        )
        assertEquals(ArenaDayStatus.OUT_OF_REACH, outOfReach.status)
    }

    @Test fun goalHealthPowerHoursAndWeeklyLeakUseRealHistory() {
        assertNull(computeGoalHealth(emptyList()))
        assertEquals(67, computeGoalHealth(listOf(GoalTargetInput(50, true), GoalTargetInput(25, false))))

        val zone = ZoneId.of("UTC")
        val twoPm = Instant.parse("2026-12-02T14:30:00Z").toEpochMilli()
        val tenAm = Instant.parse("2026-12-02T10:30:00Z").toEpochMilli()
        val power = computePowerHours(
            listOf(
                SessionSample(twoPm, 45 * MINUTE_MS, meaningful = true),
                SessionSample(tenAm, 60 * MINUTE_MS, meaningful = false),
            ),
            zone,
        )
        assertEquals("12 PM–2 PM", power?.label)

        val mon = wed.minusDays(2)
        val tue = wed.minusDays(1)
        val plans = listOf(
            WorkDay(mon, 200 * MINUTE_MS, false),
            WorkDay(tue, 200 * MINUTE_MS, false),
        )
        val progress = mapOf(
            mon to day(mon, 210),
            tue to day(tue, 120),
        )
        val leak = findWeeklyLeak(wed, plans, progress)
        assertEquals(tue, leak?.date)
        assertEquals(80 * MINUTE_MS, leak?.shortfallMs)
    }

    private fun day(date: LocalDate, minutes: Int, meaningful: Boolean = true) =
        DailyProgress(date, minutes * MINUTE_MS, meaningful)
}
