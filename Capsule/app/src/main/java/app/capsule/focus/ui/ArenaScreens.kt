package app.capsule.focus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsule.focus.CapsuleViewModel
import app.capsule.focus.Screen
import app.capsule.focus.data.DailySnapshot
import app.capsule.focus.data.Outcome
import app.capsule.focus.data.Target
import app.capsule.focus.data.read
import app.capsule.focus.domain.ArenaDayStatus
import app.capsule.focus.domain.CalendarCellState
import app.capsule.focus.domain.ClockSample
import app.capsule.focus.domain.GoalTargetInput
import app.capsule.focus.domain.MINUTE_MS
import app.capsule.focus.domain.SessionSample
import app.capsule.focus.domain.WeekDayState
import app.capsule.focus.domain.WorkDay
import app.capsule.focus.domain.buildStreakCalendar
import app.capsule.focus.domain.buildWeekBars
import app.capsule.focus.domain.computeArenaScore
import app.capsule.focus.domain.computeGoalHealth
import app.capsule.focus.domain.computePowerHours
import app.capsule.focus.domain.findWeeklyLeak
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

private val shortDateFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val dayNameFormat = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

private fun DailySnapshot.workDays(): List<WorkDay> =
    plans.map { WorkDay(LocalDate.parse(it.date), it.minimumMs, it.rest) }

private fun DailySnapshot.powerHourLabel(): String? {
    val samples = recentSessions.map {
        SessionSample(
            endedAtMs = it.endedAt,
            durationMs = it.durationMs,
            meaningful = it.outcome == Outcome.PROGRESS.name || it.outcome == Outcome.DONE.name,
        )
    }
    return computePowerHours(samples, ZoneId.systemDefault())?.label
}

private fun DailySnapshot.overallGoalHealth(): Int? {
    val inputs = targets.map { GoalTargetInput(it.plannedMinutes, it.done) }
    return computeGoalHealth(inputs)
}

private fun DailySnapshot.todayRoundCount(): Int {
    val zone = ZoneId.systemDefault()
    return recentSessions.count {
        Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == date
    }
}

private fun DailySnapshot.goalTitleFor(target: Target?): String? =
    target?.goalId?.let { gid -> goals.firstOrNull { it.id == gid }?.title }

private fun DailySnapshot.suggestedBlockMinutes(remainingWorkMs: Long, behind: Boolean): Int {
    val defaultMinutes = nextTarget?.plannedMinutes ?: 25
    val budget = (remainingWorkMs / MINUTE_MS).toInt()
    return if (behind && budget > 0) minOf(defaultMinutes, budget, 25).coerceAtLeast(1) else defaultMinutes
}

@Composable
internal fun TodayScreen(state: DailySnapshot, clock: ClockSample, model: CapsuleViewModel) {
    val plan = state.plan ?: return
    val pace = state.pace(clock)
    val live = state.liveToday(clock)
    val score = computeArenaScore(
        workedMs = state.workedMs,
        minimumMs = plan.minimumMs,
        scaleMs = plan.scaleMs,
        remainingWorkMs = pace?.remainingWorkMs ?: 0L,
        rest = plan.rest,
    )
    val target = state.nextTarget
    val suggested = state.suggestedBlockMinutes(pace?.remainingWorkMs ?: 0L, pace?.isBehind == true)
    val powerWindow = state.powerHourLabel()
    val goalHealth = state.overallGoalHealth()

    // 1. Hero gap headline
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArenaLabel(state.date.format(shortDateFormat))
        val (heroLead, heroAccent, heroAccentColor) = when {
            plan.rest -> Triple("REST ", "DAY.", ArenaVolt)
            score.status == ArenaDayStatus.QUALIFIED -> Triple("LINE ", "CLEARED.", ArenaVolt)
            score.status == ArenaDayStatus.OUT_OF_REACH -> Triple("OUT OF ", "REACH.", ArenaAttack)
            pace?.isBehind == true -> Triple("${durationLabel(pace.gapMs).uppercase()}\n", "BEHIND.", ArenaAttack)
            pace != null && !pace.isWorkWindow && pace.remainingWorkMs > 0 ->
                Triple("OPENS ", "${scheduleLabel(state.settings.startMinute)}.", ArenaVolt)
            else -> Triple("ON ", "PACE.", ArenaVolt)
        }
        Text(
            text = buildAnnotatedString {
                append(heroLead)
                withStyle(SpanStyle(color = heroAccentColor)) { append(heroAccent) }
            },
            style = MaterialTheme.typography.displayLarge,
            color = ArenaText,
        )
        val subline = when {
            plan.rest -> "Pace checks are paused today. Your streak holds."
            score.status == ArenaDayStatus.QUALIFIED ->
                if (state.work[state.date]?.meaningful == true) "Daily minimum and meaningful work locked."
                else "Minutes reached. Finish one session with real progress to qualify."
            score.status == ArenaDayStatus.OUT_OF_REACH ->
                "Minimum needs ${durationLabel(score.gapToMinimumMs)}, window has ${durationLabel(pace?.remainingWorkMs ?: 0L)}. Keep minutes honest with one block."
            pace != null && pace.remainingWorkMs > 0L ->
                "You have ${durationLabel(pace.remainingWorkMs)} to find ${durationLabel(score.gapToMinimumMs)} of focus."
            else -> "Today's planned work window has closed."
        }
        Text(subline, style = MaterialTheme.typography.bodyMedium, color = ArenaMuted)
    }

    // 2. Focus score & daily pace bar
    ArenaBox {
        val scoreHeading = if (plan.rest) "REST DAY · PACE PAUSED"
        else "FOCUS SCORE: ${score.percentOfMinimum}% OF MINIMUM"
        Text(scoreHeading, style = MaterialTheme.typography.titleLarge, color = ArenaText)

        if (!plan.rest) {
            val desc = "${durationLabel(state.workedMs)} done. Minimum ${durationLabel(plan.minimumMs)}. Reference ${durationLabel(plan.scaleMs)}."
            ArenaPaceBar(
                confirmedMs = state.workedMs,
                pendingMs = live,
                scaleMs = plan.scaleMs,
                minimumMs = plan.minimumMs,
                description = desc,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PaceStatColumn(
                label = "You, done",
                value = durationPaddedLabel(state.workedMs),
                sub = if (live > 0L) "+${durationLabel(live)} live" else null,
                valueColor = ArenaText,
            )
            PaceStatColumn(
                label = "Minimum (red line)",
                value = if (plan.rest) "Rest" else durationPaddedLabel(plan.minimumMs),
                valueColor = if (plan.rest) ArenaVolt else ArenaAttack,
            )
            PaceStatColumn(
                label = if (plan.referenceDate == null) "Capsule scale" else "Weekly best",
                value = durationPaddedLabel(plan.scaleMs),
                valueColor = ArenaText,
            )
        }
    }

    // 3. Single cut-corner primary action card
    ArenaBox(tone = ArenaBoxTone.Attack, cutCorner = true) {
        val eyebrow = when {
            state.active != null -> "ROUND LIVE"
            target?.highStakes == true -> "NEXT FIGHT · HIGH STAKES"
            else -> "NEXT FIGHT"
        }
        ArenaLabel(eyebrow, color = ArenaInk)
        Text(
            text = (target?.title ?: "START A FOCUS BLOCK").uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            color = ArenaInk,
        )
        val meta = buildList {
            state.goalTitleFor(target)?.let { add(it) }
            add("${suggested}m target")
            target?.dueDate?.let { add("due ${LocalDate.parse(it).format(shortDateFormat)}") }
        }.joinToString(" · ")
        Text(meta, style = MaterialTheme.typography.bodyMedium, color = ArenaInk)

        ArenaButton(
            text = if (state.active == null) "Attack: $suggested minutes" else "Open active round",
            onClick = {
                if (state.active == null) model.start(target, suggested) else model.navigate(Screen.FOCUS)
            },
            tone = ArenaButtonTone.Dark,
            trailingIcon = ArenaIcons.ArrowRight,
            large = true,
            block = true,
        )
    }

    // 4. Contextual alert
    when {
        state.active != null -> ArenaAlert(
            title = "Round in progress",
            detail = "${durationLabel(live)} logged so far. Finish and call your outcome to lock it.",
            tone = ArenaAlertTone.Warn,
            icon = ArenaIcons.Clock,
        )
        plan.rest -> ArenaAlert(
            title = "Rest day active",
            detail = "Optional rounds still count toward your daily focus total.",
            tone = ArenaAlertTone.Win,
            icon = ArenaIcons.Success,
        )
        score.status == ArenaDayStatus.QUALIFIED -> ArenaAlert(
            title = "Minimum cleared",
            detail = "Daily line beaten. Extra blocks widen your lead.",
            tone = ArenaAlertTone.Win,
            icon = ArenaIcons.Success,
        )
        score.status == ArenaDayStatus.OUT_OF_REACH -> ArenaAlert(
            title = "Minimum out of reach",
            detail = "Take one honest ${minOf(suggested, 25)}m block on the highest-stakes target.",
            tone = ArenaAlertTone.Loss,
            icon = ArenaIcons.Alert,
        )
        pace?.isBehind == true -> ArenaAlert(
            title = "Comeback is alive",
            detail = "One ${minOf(suggested, 25)}m block cuts the gap.",
            tone = ArenaAlertTone.Win,
            icon = ArenaIcons.Bolt,
        )
        else -> ArenaAlert(
            title = "Window ready",
            detail = "${score.blocksNeeded.coerceAtLeast(1)} block${if (score.blocksNeeded == 1) "" else "s"} to reach the line.",
            tone = ArenaAlertTone.Warn,
            icon = ArenaIcons.Target,
        )
    }

    // 5. Today's target queue
    if (state.targets.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (task in state.targets.take(4)) {
                ArenaTaskRow(
                    title = task.title,
                    done = task.done,
                    highStakes = task.highStakes,
                    plannedMinutes = task.plannedMinutes,
                    onToggleDone = { model.markDone(task) },
                    onStart = if (!task.done) {
                        {
                            if (state.active != null) model.navigate(Screen.FOCUS)
                            else model.start(task, task.plannedMinutes)
                        }
                    } else null,
                )
            }
        }
    } else {
        ArenaEmptyState(
            icon = ArenaIcons.Target,
            title = "No target. No fight.",
            subtitle = "Add one small target to pin your next block.",
            actionText = "Open Goals",
            onAction = { model.navigate(Screen.GOALS) },
        )
    }

    // 6. 2x2 Stat grid
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaStatCard(
                label = "Day streak",
                value = state.streak.toString(),
                tone = if (state.streak > 0) ArenaStatTone.Up else ArenaStatTone.Neutral,
                modifier = Modifier.weight(1f),
            )
            ArenaStatCard(
                label = if (pace?.isBehind == true) "Behind pace" else "Gap to line",
                value = when {
                    plan.rest -> "Rest"
                    pace?.isBehind == true -> durationLabel(pace.gapMs)
                    score.gapToMinimumMs == 0L -> "0m"
                    else -> durationLabel(score.gapToMinimumMs)
                },
                tone = if (pace?.isBehind == true) ArenaStatTone.Down else ArenaStatTone.Neutral,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaStatCard(
                label = "Goal health",
                value = goalHealth?.let { "$it%" } ?: "—",
                tone = when {
                    goalHealth == null -> ArenaStatTone.Neutral
                    goalHealth >= 70 -> ArenaStatTone.Up
                    else -> ArenaStatTone.Down
                },
                modifier = Modifier.weight(1f),
            )
            ArenaStatCard(
                label = "Power hours",
                value = powerWindow ?: "—",
                tone = ArenaStatTone.Neutral,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PaceStatColumn(
    label: String,
    value: String,
    valueColor: Color,
    sub: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
        Text(value.uppercase(), style = MaterialTheme.typography.titleLarge, color = valueColor)
        if (sub != null) {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = ArenaVolt)
        }
    }
}

@Composable
internal fun DuelScreen(state: DailySnapshot, clock: ClockSample, model: CapsuleViewModel) {
    val plan = state.plan ?: return
    val pace = state.pace(clock)
    val roundNumber = state.todayRoundCount() + 1
    val target = state.nextTarget
    val suggested = state.suggestedBlockMinutes(pace?.remainingWorkMs ?: 0L, pace?.isBehind == true)
    val powerWindow = state.powerHourLabel()
    val scale = plan.scaleMs.coerceAtLeast(1L).toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArenaLabel("Round $roundNumber")
        Text(
            text = buildAnnotatedString {
                append("DESTROY\n")
                withStyle(SpanStyle(color = ArenaAttack)) { append("YESTERDAY.") }
            },
            style = MaterialTheme.typography.headlineLarge,
            color = ArenaText,
        )
    }

    // Versus split: YOU (Volt) vs THE LINE (Attack)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArenaBox(tone = ArenaBoxTone.Volt, modifier = Modifier.weight(1f), padding = 16.dp) {
                Text("YOU", style = MaterialTheme.typography.titleLarge, color = ArenaInk)
                Text(
                    text = colonDurationLabel(state.workedMs),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp, lineHeight = 46.sp),
                    color = ArenaInk,
                )
                Text("hours focused", style = MaterialTheme.typography.bodySmall, color = ArenaInk)
            }
            Text(
                text = "VS",
                style = ArenaDisplayStyle.copy(fontSize = 26.sp, lineHeight = 26.sp),
                color = ArenaText,
            )
            ArenaBox(tone = ArenaBoxTone.Attack, modifier = Modifier.weight(1f), padding = 16.dp) {
                Text("THE LINE", style = MaterialTheme.typography.titleLarge, color = ArenaInk)
                Text(
                    text = if (plan.rest) "REST" else colonDurationLabel(plan.minimumMs),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp, lineHeight = 46.sp),
                    color = ArenaInk,
                )
                Text(
                    text = if (plan.rest) "optional day" else "minimum to qualify",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaInk,
                )
            }
        }
    }

    // Ghost race against your own real benchmarks
    ArenaBox {
        Text("GHOST RACE", style = MaterialTheme.typography.titleLarge, color = ArenaText)
        GhostLane(
            name = "You",
            fraction = state.workedMs / scale,
            label = durationPaddedLabel(state.workedMs),
            attackTone = false,
        )
        if (!plan.rest) {
            GhostLane(
                name = "The line",
                fraction = plan.minimumMs / scale,
                label = durationPaddedLabel(plan.minimumMs),
                attackTone = true,
            )
        }
        GhostLane(
            name = if (plan.referenceDate == null) "Scale" else "Your best",
            fraction = 1f,
            label = durationPaddedLabel(plan.scaleMs),
            attackTone = true,
        )
    }

    // Primary attack card
    ArenaBox(tone = ArenaBoxTone.Attack, cutCorner = true) {
        ArenaLabel(
            if (target?.highStakes == true) "Next fight · High stakes" else "Next fight",
            color = ArenaInk,
        )
        Text(
            text = (target?.title ?: "OPEN FOCUS ROUND").uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            color = ArenaInk,
        )
        val meta = buildList {
            state.goalTitleFor(target)?.let { add(it) }
            add("${suggested}m target")
            target?.dueDate?.let { add("due ${LocalDate.parse(it).format(shortDateFormat)}") }
        }.joinToString(" · ")
        Text(meta, style = MaterialTheme.typography.bodyMedium, color = ArenaInk)
        ArenaButton(
            text = if (state.active == null) "Attack: $suggested minutes" else "Open active round",
            onClick = {
                if (state.active == null) model.start(target, suggested) else model.navigate(Screen.FOCUS)
            },
            tone = ArenaButtonTone.Dark,
            trailingIcon = ArenaIcons.ArrowRight,
            large = true,
            block = true,
        )
    }

    if (state.active == null) {
        ArenaButton(
            text = "Start open count-up round",
            onClick = { model.start(target, null) },
            tone = ArenaButtonTone.Outline,
            icon = ArenaIcons.Clock,
            block = true,
        )
    }

    // Remaining work window split-flap + power hours
    ArenaBox {
        val remMin = ((pace?.remainingWorkMs ?: 0L) / MINUTE_MS).toInt()
        ArenaLabel("Work window remaining")
        ArenaSplitFlap(hours = remMin / 60, minutes = remMin % 60)
        HorizontalDivider(color = ArenaLine, thickness = 2.dp)
        if (powerWindow != null) {
            Text("$powerWindow IS YOUR KILL ZONE", style = MaterialTheme.typography.titleLarge, color = ArenaVolt)
            Text(
                "Your meaningful sessions cluster here. Point high-stakes targets into this window.",
                style = MaterialTheme.typography.bodyMedium,
                color = ArenaMuted,
            )
        } else {
            Text("BUILD YOUR POWER-HOUR MAP", style = MaterialTheme.typography.titleLarge, color = ArenaText)
            Text(
                "Finish meaningful sessions to reveal your strongest 2-hour window.",
                style = MaterialTheme.typography.bodyMedium,
                color = ArenaMuted,
            )
        }
    }
}

@Composable
internal fun GhostLane(
    name: String,
    fraction: Float,
    label: String,
    attackTone: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = ArenaText,
            modifier = Modifier.width(78.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ArenaProgressBar(
            fraction = fraction,
            description = "$name: $label",
            attackTone = attackTone,
            height = 26.dp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = ArenaText),
            modifier = Modifier.width(62.dp),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
internal fun FocusScreen(state: DailySnapshot, clock: ClockSample, model: CapsuleViewModel) {
    var choosingOutcome by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val focus = state.active
    val target = if (focus != null) state.activeTarget else state.nextTarget
    val plan = state.plan
    val pace = state.pace(clock)
    val roundNumber = state.todayRoundCount() + 1

    if (focus == null) {
        val suggested = state.suggestedBlockMinutes(pace?.remainingWorkMs ?: 0L, pace?.isBehind == true)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArenaLabel("Round $roundNumber")
            Text((target?.title ?: "OPEN FOCUS").uppercase(), style = MaterialTheme.typography.headlineLarge)
        }
        ArenaBox {
            ArenaLabel("Choose your clock")
            if (target?.highStakes == true) {
                ArenaBadge("High stakes", tone = ArenaBoxTone.Attack)
            }
            ArenaButton(
                text = "Attack: $suggested minutes",
                onClick = { model.start(target, suggested) },
                tone = ArenaButtonTone.Attack,
                icon = ArenaIcons.Play,
                large = true,
                block = true,
            )
            ArenaButton(
                text = "Start open count-up timer",
                onClick = { model.start(target, null) },
                tone = ArenaButtonTone.Outline,
                icon = ArenaIcons.Clock,
                block = true,
            )
        }
        return
    }

    val reading = focus.read(clock)
    val paused = focus.startedElapsedMs == null || reading.interrupted
    val finalWarning = focus.plannedMs != null && !reading.expired && reading.displayMs <= MINUTE_MS

    if (choosingOutcome) {
        // Result template (result.html)
        var selectedOutcome by remember(target != null) {
            mutableStateOf(if (target != null) Outcome.DONE else Outcome.PROGRESS)
        }
        val sessionAddedMs = reading.totalMs
        val newTotalMs = state.workedMs + sessionAddedMs
        val remainingToLine = ((plan?.minimumMs ?: 0L) - newTotalMs).coerceAtLeast(0L)

        ArenaBox(tone = ArenaBoxTone.Volt) {
            ArenaLabel("Round $roundNumber taken", color = ArenaInk)
            Text(
                text = "+${durationLabel(sessionAddedMs).uppercase()}.\nNOW AGAIN.",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 48.sp, lineHeight = 46.sp),
                color = ArenaInk,
            )
            Text(
                text = when {
                    plan?.rest == true -> "Rest-day minutes banked."
                    remainingToLine == 0L -> "You cleared today's line."
                    else -> "You're still ${durationPaddedLabel(remainingToLine)} short of qualifying."
                },
                style = MaterialTheme.typography.titleMedium,
                color = ArenaInk,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "CALL YOUR OUTCOME. NO LYING.",
                style = MaterialTheme.typography.titleLarge,
                color = ArenaText,
            )
            val outcomes = Outcome.entries.filter { it != Outcome.DONE || target != null }
            for (outcome in outcomes) {
                val selected = selectedOutcome == outcome
                val subtitle = when (outcome) {
                    Outcome.DONE -> "Best for meaningful progress & closes target"
                    Outcome.PROGRESS -> "Keep the streak alive"
                    Outcome.BLOCKED -> "Credit minutes; mark work blocked"
                    Outcome.TIME_ONLY -> "Credit minutes, no outcome claim"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ArenaSurface)
                        .border(3.dp, if (selected) ArenaVolt else ArenaLine)
                        .clickable { selectedOutcome = outcome }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(2.dp, if (selected) ArenaVolt else ArenaLineStrong)
                            .padding(4.dp),
                    ) {
                        if (selected) {
                            Box(Modifier.fillMaxSize().background(ArenaVolt))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(outcome.label.uppercase(), style = MaterialTheme.typography.titleLarge, color = ArenaText)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
                    }
                }
            }
            ArenaButton(
                text = "Lock outcome",
                onClick = {
                    choosingOutcome = false
                    model.finish(selectedOutcome)
                },
                tone = ArenaButtonTone.Volt,
                icon = ArenaIcons.Check,
                large = true,
                block = true,
            )
        }

        ArenaBox(tone = ArenaBoxTone.Outline) {
            ArenaLabel("Up next · Optional")
            Text("KEEP THE RUN GOING.", style = MaterialTheme.typography.headlineSmall, color = ArenaText)
            Text("A small win keeps tomorrow easier.", style = MaterialTheme.typography.bodyMedium, color = ArenaMuted)
            ArenaButton(
                text = "Back to timer",
                onClick = { choosingOutcome = false },
                tone = ArenaButtonTone.Outline,
                block = true,
            )
        }
        return
    }

    // Round template (round.html)
    val subtitle = buildList {
        add("Round $roundNumber")
        state.goalTitleFor(target)?.let { add(it) }
    }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArenaLabel(subtitle)
        Text((target?.title ?: "OPEN FOCUS ROUND").uppercase(), style = MaterialTheme.typography.headlineLarge)
    }

    ArenaBox {
        val stateLabel = when {
            reading.interrupted -> "INTERRUPTED"
            reading.expired -> "ROUND COMPLETE"
            paused -> "PAUSED"
            finalWarning -> "FINAL 60 SECONDS"
            focus.plannedMs != null -> "COUNTDOWN LIVE"
            else -> "OPEN ROUND LIVE"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArenaBadge(
                text = stateLabel,
                tone = if (reading.expired) ArenaBoxTone.Volt else ArenaBoxTone.Surface,
                warn = finalWarning || reading.interrupted,
            )
            if (target?.highStakes == true) {
                ArenaBadge("High stakes", tone = ArenaBoxTone.Attack)
            }
        }

        val ringProgress = focus.plannedMs?.let { total ->
            if (total <= 0L) 0f else (reading.displayMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
        ArenaRingClock(
            timeText = timerLabel(reading.displayMs, focus.plannedMs != null),
            progressFraction = ringProgress,
            finalWarning = finalWarning,
            doneOrExpired = reading.expired,
        )

        if (reading.interrupted) {
            ArenaAlert(
                title = "Timer interrupted",
                detail = "Your banked time is safe. Resume or finish and save your outcome.",
                tone = ArenaAlertTone.Warn,
                icon = ArenaIcons.Alert,
            )
        }

        if (reading.expired) {
            ArenaAlert(
                title = "Round taken",
                detail = "Call your outcome to credit these minutes.",
                tone = ArenaAlertTone.Win,
                icon = ArenaIcons.Success,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!reading.expired) {
                ArenaButton(
                    text = if (paused) "Resume" else "Pause",
                    onClick = { if (paused) model.resume() else model.pause() },
                    tone = if (paused) ArenaButtonTone.Attack else ArenaButtonTone.Outline,
                    icon = if (paused) ArenaIcons.Play else ArenaIcons.Pause,
                    modifier = Modifier.weight(1f),
                )
            }
            ArenaButton(
                text = if (reading.expired) "Call outcome" else "Finish",
                onClick = {
                    if (!paused) model.pause()
                    choosingOutcome = true
                },
                tone = ArenaButtonTone.Volt,
                icon = ArenaIcons.Check,
                modifier = Modifier.weight(1f),
            )
        }

        ArenaButton(
            text = "Forfeit round",
            onClick = { confirmDiscard = true },
            tone = ArenaButtonTone.Danger,
            icon = ArenaIcons.Trash,
            small = true,
            block = true,
        )
    }

    if (plan != null && !plan.rest) {
        val score = computeArenaScore(
            workedMs = state.workedMs + reading.totalMs,
            minimumMs = plan.minimumMs,
            scaleMs = plan.scaleMs,
            remainingWorkMs = pace?.remainingWorkMs ?: 0L,
            rest = false,
        )
        ArenaBox {
            ArenaLabel("Blocks to qualify: ${score.completedBlocks} of ${score.totalBlocks}")
            ArenaBlockSegments(
                completedBlocks = score.completedBlocks,
                hasActive = !paused && !reading.expired,
                totalBlocks = score.totalBlocks,
            )
        }
    }

    if (confirmDiscard) {
        ArenaModalDialog(title = "Quit this round?", onDismiss = { confirmDiscard = false }) {
            Text(
                "This round's unconfirmed time won't be added to your daily focus.",
                style = MaterialTheme.typography.bodyMedium,
                color = ArenaMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ArenaButton(
                    text = "Keep fighting",
                    onClick = { confirmDiscard = false },
                    tone = ArenaButtonTone.Attack,
                    small = true,
                    modifier = Modifier.weight(1f),
                )
                ArenaButton(
                    text = "Quit round",
                    onClick = {
                        confirmDiscard = false
                        model.discard()
                    },
                    tone = ArenaButtonTone.Ghost,
                    small = true,
                )
            }
        }
    }
}

@Composable
internal fun GoalsScreen(state: DailySnapshot, model: CapsuleViewModel) {
    var addGoal by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TARGETS ON THE BOARD.", style = MaterialTheme.typography.headlineLarge, color = ArenaText)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaButton(
                text = "New target",
                onClick = { addTarget = true },
                tone = ArenaButtonTone.Attack,
                icon = ArenaIcons.Plus,
                modifier = Modifier.weight(1f),
            )
            ArenaButton(
                text = "New goal",
                onClick = { addGoal = true },
                tone = ArenaButtonTone.Outline,
                icon = ArenaIcons.Goals,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (state.goals.isEmpty() && state.targets.isEmpty()) {
        ArenaEmptyState(
            icon = ArenaIcons.Target,
            title = "No target. No fight.",
            subtitle = "Add a big goal and a small target you can attack right now.",
            actionText = "New target",
            onAction = { addTarget = true },
        )
    }

    // Goal health overview (computed strictly from real Goal -> Targets)
    if (state.goals.isNotEmpty()) {
        ArenaBox {
            Text("GOAL HEALTH", style = MaterialTheme.typography.titleLarge, color = ArenaText)
            for (goal in state.goals) {
                val tasks = state.targets.filter { it.goalId == goal.id }
                val health = computeGoalHealth(tasks.map { GoalTargetInput(it.plannedMinutes, it.done) })
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(goal.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(
                            text = health?.let { "$it%" } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            color = if ((health ?: 0) >= 60) ArenaVolt else ArenaAttack,
                        )
                    }
                    ArenaProgressBar(
                        fraction = (health ?: 0) / 100f,
                        description = "${goal.title} health ${health ?: 0}%",
                        attackTone = health != null && health < 50,
                        height = 14.dp,
                    )
                    val meta = buildList {
                        add("${tasks.count { it.done }} of ${tasks.size} targets done")
                        goal.dueDate?.let { add("Due ${LocalDate.parse(it).format(shortDateFormat)}") }
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
                }
                if (goal != state.goals.last()) HorizontalDivider(color = ArenaLine, thickness = 2.dp)
            }
        }
    }

    // Grouped targets per goal
    for (goal in state.goals) {
        val tasks = state.targets.filter { it.goalId == goal.id }
        if (tasks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ArenaLabel(goal.title, color = ArenaMuted, modifier = Modifier.padding(vertical = 4.dp))
                for (task in tasks) {
                    ArenaTaskRow(
                        title = task.title,
                        done = task.done,
                        highStakes = task.highStakes,
                        plannedMinutes = task.plannedMinutes,
                        onToggleDone = { model.markDone(task) },
                        onStart = if (!task.done) {
                            {
                                if (state.active != null) model.navigate(Screen.FOCUS)
                                else model.start(task, task.plannedMinutes)
                            }
                        } else null,
                    )
                }
            }
        }
    }

    val standalone = state.targets.filter { it.goalId == null }
    if (standalone.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ArenaLabel("Standalone targets", color = ArenaMuted, modifier = Modifier.padding(vertical = 4.dp))
            for (task in standalone) {
                ArenaTaskRow(
                    title = task.title,
                    done = task.done,
                    highStakes = task.highStakes,
                    plannedMinutes = task.plannedMinutes,
                    onToggleDone = { model.markDone(task) },
                    onStart = if (!task.done) {
                        {
                            if (state.active != null) model.navigate(Screen.FOCUS)
                            else model.start(task, task.plannedMinutes)
                        }
                    } else null,
                )
            }
        }
    }

    // 28-day Streak Calendar (.ca-heat)
    val cells = buildStreakCalendar(state.date, state.workDays(), state.work, days = 28)
    ArenaBox {
        Text("STREAK CALENDAR", style = MaterialTheme.typography.titleLarge, color = ArenaText)
        for (rowIdx in 0 until 4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (colIdx in 0 until 7) {
                    val cell = cells[rowIdx * 7 + colIdx]
                    val bg = when (cell.state) {
                        CalendarCellState.HIT -> ArenaVolt
                        CalendarCellState.MISS -> ArenaBg
                        else -> ArenaSurface2
                    }
                    val borderColor = when (cell.state) {
                        CalendarCellState.TODAY -> ArenaText
                        CalendarCellState.MISS -> ArenaAttack
                        CalendarCellState.HIT -> ArenaVolt
                        else -> Color.Transparent
                    }
                    val borderWidth = if (cell.state == CalendarCellState.TODAY) 3.dp else 2.dp
                    val fg = when (cell.state) {
                        CalendarCellState.HIT -> ArenaInk
                        CalendarCellState.MISS -> ArenaAttack
                        CalendarCellState.UPCOMING, CalendarCellState.EMPTY -> ArenaMuted
                        else -> ArenaText
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .background(bg)
                            .then(if (borderColor != Color.Transparent) Modifier.border(borderWidth, borderColor) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cell.date.dayOfMonth.toString(),
                            color = fg,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                textDecoration = if (cell.state == CalendarCellState.MISS) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                        )
                    }
                }
            }
        }
        Text(
            "Volt = qualified. Red struck = missed. White frame = today.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaMuted,
        )
    }

    if (addGoal) {
        GoalEditor(onDismiss = { addGoal = false }) { title, date ->
            model.addGoal(title, date)
            addGoal = false
        }
    }
    if (addTarget) {
        TargetEditor(state.goals, onDismiss = { addTarget = false }) { title, goal, minutes, stakes, date ->
            model.addTarget(title, goal, minutes, stakes, date)
            addTarget = false
        }
    }
}

private data class ArenaRankEntry(
    val title: String,
    val workedMs: Long,
    val meaningful: Boolean,
    val isToday: Boolean,
    val isLine: Boolean,
)

@Composable
internal fun RanksScreen(state: DailySnapshot) {
    val plan = state.plan ?: return
    val scale = plan.scaleMs.coerceAtLeast(1L).toFloat()

    // Rank only real tracked days from local Room history (+ today + The line benchmark)
    val historyEntries = state.work.values
        .filter { it.workedMs > 0L || it.date == state.date }
        .map {
            ArenaRankEntry(
                title = if (it.date == state.date) "Today (You)" else it.date.format(shortDateFormat),
                workedMs = it.workedMs,
                meaningful = it.meaningful,
                isToday = it.date == state.date,
                isLine = false,
            )
        }
        .toMutableList()
    if (historyEntries.none { it.isToday }) {
        historyEntries.add(ArenaRankEntry("Today (You)", state.workedMs, false, isToday = true, isLine = false))
    }
    if (!plan.rest) {
        historyEntries.add(ArenaRankEntry("The line (90%)", plan.minimumMs, true, isToday = false, isLine = true))
    }
    val ranked = historyEntries.sortedWith(
        compareByDescending<ArenaRankEntry> { it.workedMs }.thenByDescending { it.isToday },
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArenaLabel("Personal arena · real history")
        Text(
            text = buildAnnotatedString {
                append("BEAT YOUR ")
                withStyle(SpanStyle(color = ArenaAttack)) { append("BEST.") }
            },
            style = MaterialTheme.typography.headlineLarge,
            color = ArenaText,
        )
    }

    // Podium for top 3 entries (2nd, 1st, 3rd visual layout matching .ca-podium)
    val top3 = ranked.take(3)
    if (top3.isNotEmpty()) {
        val ordered = listOfNotNull(
            top3.getOrNull(1)?.let { 2 to it },
            top3.getOrNull(0)?.let { 1 to it },
            top3.getOrNull(2)?.let { 3 to it },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for ((place, entry) in ordered) {
                val stepHeight = when (place) {
                    1 -> 140.dp
                    2 -> 92.dp
                    else -> 64.dp
                }
                val stepBg = when {
                    entry.isToday -> ArenaVolt
                    entry.isLine -> ArenaAttack
                    place == 1 -> ArenaVolt
                    place == 3 -> ArenaWarn
                    else -> ArenaMuted
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                when {
                                    entry.isToday -> ArenaVolt
                                    entry.isLine -> ArenaAttack
                                    else -> ArenaSurface2
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when {
                                entry.isToday -> "U"
                                entry.isLine -> "L"
                                else -> "#$place"
                            },
                            style = ArenaDisplayStyle.copy(fontSize = 18.sp),
                            color = if (entry.isToday || entry.isLine) ArenaInk else ArenaText,
                        )
                    }
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = ArenaText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(durationPaddedLabel(entry.workedMs), style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(stepHeight)
                            .background(stepBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = place.toString(),
                            style = ArenaDisplayStyle.copy(fontSize = 44.sp, lineHeight = 44.sp),
                            color = ArenaInk,
                        )
                    }
                }
            }
        }
    }

    // Ranked table
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ArenaLabel("Rank / Day")
            ArenaLabel("Focus")
        }
        ranked.take(8).forEachIndexed { index, entry ->
            val bg = when {
                entry.isToday -> ArenaVolt
                entry.isLine -> ArenaAttack
                else -> ArenaSurface
            }
            val fg = if (entry.isToday || entry.isLine) ArenaInk else ArenaText
            val sub = if (entry.isToday || entry.isLine) ArenaInk else ArenaMuted
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "${index + 1}",
                        style = ArenaDisplayStyle.copy(fontSize = 26.sp, lineHeight = 26.sp),
                        color = fg,
                        modifier = Modifier.width(34.dp),
                    )
                    Column {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = when {
                                entry.isLine -> "Daily qualifying benchmark"
                                entry.meaningful -> "Meaningful work logged"
                                else -> "Time logged"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = sub,
                        )
                    }
                }
                Text(
                    text = durationPaddedLabel(entry.workedMs),
                    style = MaterialTheme.typography.titleMedium,
                    color = fg,
                )
            }
        }
    }

    // Ghost race comparison
    ArenaBox {
        Text("GHOST RACE", style = MaterialTheme.typography.titleLarge, color = ArenaText)
        GhostLane("Today", state.workedMs / scale, durationPaddedLabel(state.workedMs), attackTone = false)
        if (!plan.rest) {
            GhostLane("The line", plan.minimumMs / scale, durationPaddedLabel(plan.minimumMs), attackTone = true)
        }
        GhostLane("Best", 1f, durationPaddedLabel(plan.scaleMs), attackTone = true)
    }

    ArenaAlert(
        title = "Offline personal standings",
        detail = "Only your real local days and daily line are ranked here. Friend rooms and weekly leagues join once sync is enabled.",
        tone = ArenaAlertTone.Warn,
        icon = ArenaIcons.Friends,
    )
}

@Composable
internal fun InsightsScreen(state: DailySnapshot, clock: ClockSample) {
    val plan = state.plan ?: return
    val workDays = state.workDays()
    val weekBars = buildWeekBars(state.date, workDays, state.work, plan.scaleMs)
    val weekNum = state.date.get(WeekFields.ISO.weekOfWeekBasedYear())
    val powerWindow = state.powerHourLabel()
    val leak = findWeeklyLeak(state.date, workDays, state.work)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArenaLabel("Week $weekNum")
        Text(
            text = buildAnnotatedString {
                append("KNOW YOUR\n")
                withStyle(SpanStyle(color = ArenaAttack)) { append("WEAK SPOTS.") }
            },
            style = MaterialTheme.typography.headlineLarge,
            color = ArenaText,
        )
    }

    // 7-day Focus This Week vertical chart (.ca-week)
    ArenaBox {
        Text("FOCUS THIS WEEK", style = MaterialTheme.typography.titleLarge, color = ArenaText)
        Row(
            modifier = Modifier.fillMaxWidth().height(190.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (bar in weekBars) {
                val frac = (bar.percentOfPeak / 100f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = if (bar.workedMs > 0L) durationLabel(bar.workedMs) else "—",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = ArenaText,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val barFraction = if (bar.workedMs > 0L) frac.coerceAtLeast(0.08f) else 0.04f
                        when (bar.state) {
                            WeekDayState.NOW -> Canvas(
                                modifier = Modifier.fillMaxWidth().fillMaxHeight(barFraction),
                            ) {
                                drawRect(color = ArenaBg)
                                clipRect {
                                    val step = 8.dp.toPx()
                                    val stroke = 4.dp.toPx()
                                    var y = -size.width
                                    while (y < size.height + size.width) {
                                        drawLine(
                                            color = ArenaVolt,
                                            start = Offset(0f, y + size.width * 0.6f),
                                            end = Offset(size.width, y),
                                            strokeWidth = stroke,
                                        )
                                        y += step
                                    }
                                }
                            }
                            else -> {
                                val fillColor = when (bar.state) {
                                    WeekDayState.HIT -> ArenaVolt
                                    WeekDayState.MISS -> ArenaAttack
                                    else -> ArenaLineStrong
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(barFraction)
                                        .background(fillColor),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bar.date.format(dayNameFormat),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (bar.date == state.date) ArenaText else ArenaMuted,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            "Volt = qualified. Red = missed. Striped = today in progress.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaMuted,
        )
    }

    // 3 diagnostic cards
    ArenaBox {
        Text("STRONGEST WINDOW", style = MaterialTheme.typography.titleLarge, color = ArenaText)
        Text(
            text = powerWindow ?: "NO DATA YET",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 42.sp, lineHeight = 42.sp),
            color = if (powerWindow != null) ArenaVolt else ArenaMuted,
        )
        Text(
            text = if (powerWindow != null) "Put the hardest high-stakes target here."
            else "Finish meaningful sessions to map your strongest 2-hour window.",
            style = MaterialTheme.typography.bodyMedium,
            color = ArenaMuted,
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ArenaBox(modifier = Modifier.weight(1f), padding = 16.dp) {
            Text("WEEKLY BEST", style = MaterialTheme.typography.titleLarge, color = ArenaText)
            Text(
                text = durationPaddedLabel(plan.scaleMs),
                style = ArenaDisplayStyle.copy(fontSize = 36.sp, lineHeight = 36.sp),
                color = ArenaText,
            )
            Text(
                text = if (plan.rest) "Today is a rest day."
                else "Line is 90%: ${durationPaddedLabel(plan.minimumMs)}.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaMuted,
            )
        }
        ArenaBox(modifier = Modifier.weight(1f), padding = 16.dp) {
            Text("LEAK", style = MaterialTheme.typography.titleLarge, color = ArenaText)
            Text(
                text = leak?.date?.format(dayNameFormat)?.uppercase() ?: "NONE",
                style = ArenaDisplayStyle.copy(fontSize = 36.sp, lineHeight = 36.sp),
                color = if (leak != null) ArenaAttack else ArenaVolt,
            )
            Text(
                text = if (leak != null) "Missed the line by ${durationPaddedLabel(leak.shortfallMs)}."
                else "No missed workdays this week.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaMuted,
            )
        }
    }

    // Recent sessions log
    if (state.recentSessions.isNotEmpty()) {
        ArenaBox {
            Text("RECENT ROUNDS", style = MaterialTheme.typography.titleLarge, color = ArenaText)
            for (session in state.recentSessions) {
                val title = state.targets.firstOrNull { it.id == session.targetId }?.title ?: "Open focus"
                val outcome = Outcome.entries.firstOrNull { it.name == session.outcome }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(durationPaddedLabel(session.durationMs), style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    ArenaBadge(
                        text = outcome?.label ?: "Saved",
                        tone = when (outcome) {
                            Outcome.DONE, Outcome.PROGRESS -> ArenaBoxTone.Volt
                            Outcome.BLOCKED -> ArenaBoxTone.Attack
                            else -> ArenaBoxTone.Surface
                        },
                    )
                }
                if (session != state.recentSessions.last()) HorizontalDivider(color = ArenaLine, thickness = 2.dp)
            }
        }
    }
}
