package app.capsule.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capsule.focus.CapsuleViewModel
import app.capsule.focus.Screen
import app.capsule.focus.data.DailySnapshot
import app.capsule.focus.data.Outcome
import app.capsule.focus.data.Target
import app.capsule.focus.data.read
import app.capsule.focus.domain.ClockSample
import app.capsule.focus.domain.MINUTE_MS
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM")

@Composable
fun CapsuleApp(model: CapsuleViewModel) = CapsuleTheme {
    val state by model.snapshot.collectAsStateWithLifecycle()
    val clock by model.clock.collectAsStateWithLifecycle()
    val screen by model.screen.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showPlan by remember { mutableStateOf(false) }
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            model.clearError()
        }
    }

    Scaffold(
        containerColor = Ink,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (state?.settings?.setupComplete == true) {
                Surface(color = Panel) {
                    Box(Modifier.navigationBarsPadding()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            for (item in Screen.entries) {
                                TextButton(onClick = { model.navigate(item) }) {
                                    Text(item.label, color = if (item == screen) Peach else Muted)
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        val current = state
        if (current == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (error == null) CircularProgressIndicator()
                else Button(onClick = { model.refresh() }) { Text("Retry") }
            }
        } else {
            key(screen) {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Capsule", style = MaterialTheme.typography.headlineSmall)
                        if (current.settings.setupComplete) TextButton(onClick = { showPlan = true }) { Text("Plan") }
                    }
                    if (!current.settings.setupComplete) {
                        SetupContent(current.settings) { model.saveSettings(it) }
                    } else {
                        when (screen) {
                            Screen.TODAY -> TodayScreen(current, clock, model)
                            Screen.FOCUS -> FocusScreen(current, clock, model)
                            Screen.GOALS -> GoalsScreen(current, model)
                            Screen.INSIGHTS -> InsightsScreen(current, clock)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            if (showPlan) {
                AlertDialog(
                    onDismissRequest = { showPlan = false },
                    title = { Text("Work plan") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            PlanForm(current.settings) {
                                model.saveSettings(it)
                                showPlan = false
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { showPlan = false }) { Text("Close") } },
                )
            }
        }
    }
}

@Composable
internal fun SectionCard(
    modifier: Modifier = Modifier,
    color: Color = Panel,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), color = color, shape = RoundedCornerShape(24.dp)) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun Caption(text: String, color: Color = Muted) {
    Text(text, color = color, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun Heading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        subtitle?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun TodayScreen(state: DailySnapshot, clock: ClockSample, model: CapsuleViewModel) {
    val plan = state.plan ?: return
    val pace = state.pace(clock)
    val live = state.liveToday(clock)
    val reached = state.workedMs >= plan.minimumMs
    Heading("Today", state.date.format(dateFormat))

    SectionCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Daily capsule", style = MaterialTheme.typography.titleLarge)
            if (state.streak > 0) Caption("${state.streak} day streak", Lime)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            CapsuleMeter(state.workedMs, live, plan.scaleMs, plan.minimumMs)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(durationLabel(state.workedMs), style = MaterialTheme.typography.displayLarge)
                Caption(if (live > 0) "+ ${durationLabel(live)} in current session" else "CONFIRMED FOCUS")
                Spacer(Modifier.height(5.dp))
                Text(
                    if (plan.rest) "Rest day" else "${durationLabel(plan.minimumMs)} minimum",
                    color = Lime, style = MaterialTheme.typography.titleMedium,
                )
                if (!plan.rest) {
                    Text(
                        if (plan.referenceDate == null) "Your first-week target"
                        else "90% of ${durationLabel(plan.scaleMs)} · best on ${LocalDate.parse(plan.referenceDate).format(dateFormat)}",
                        color = Muted, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        HorizontalDivider(color = Stroke)
        val message = when {
            plan.rest -> "Rest days pause pace checks and preserve your streak."
            reached -> "Daily minimum reached."
            pace == null -> ""
            state.active != null -> "Session underway. Save the outcome to confirm your focus time."
            pace.remainingWorkMs == 0L -> "Today’s planned work window has ended."
            !pace.isWorkWindow -> "Work window starts at ${scheduleLabel(state.settings.startMinute)}."
            plan.minimumMs - state.workedMs > pace.remainingWorkMs -> "The minimum is out of reach in this work window. Pick the most important next target."
            pace.isBehind -> "${durationLabel(pace.gapMs)} behind your planned pace."
            else -> "On pace for your daily minimum."
        }
        Text(message, color = if (reached) Lime else Paper)
    }

    SectionCard(color = Raised) {
        val target = state.nextTarget
        Caption(if (target?.highStakes == true) "HIGH STAKES" else "NEXT ACTION", Peach)
        Text(target?.title ?: "Start a focus block", style = MaterialTheme.typography.titleLarge)
        if (target?.dueDate != null) Text("Due ${LocalDate.parse(target.dueDate).format(dateFormat)}", color = Muted)
        val windowBudget = pace?.remainingWorkMs?.div(MINUTE_MS)?.toInt() ?: 0
        val defaultMinutes = target?.plannedMinutes ?: 25
        val suggested = if (pace?.isBehind == true && windowBudget > 0) minOf(defaultMinutes, windowBudget, 25)
        else defaultMinutes
        Button(
            onClick = {
                if (state.active == null) model.start(target, suggested) else model.navigate(Screen.FOCUS)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.active == null) "Start ${suggested}m" else "Open timer") }
        if (target == null && state.active == null) {
            TextButton(onClick = { model.navigate(Screen.GOALS) }) { Text("Add a small target") }
        }
    }
}

@Composable
private fun CapsuleMeter(confirmedMs: Long, pendingMs: Long, scaleMs: Long, minimumMs: Long) {
    val confirmed = (confirmedMs.toDouble() / scaleMs).toFloat().coerceIn(0f, 1f)
    val total = ((confirmedMs + pendingMs).toDouble() / scaleMs).toFloat().coerceIn(0f, 1f)
    val marker = (minimumMs.toDouble() / scaleMs).toFloat().coerceIn(0f, 1f)
    val shape = RoundedCornerShape(24.dp)
    val description = "${durationLabel(confirmedMs)} confirmed. Minimum ${durationLabel(minimumMs)}."
    BoxWithConstraints(
        Modifier.width(66.dp).height(150.dp).semantics { contentDescription = description },
    ) {
        Box(
            Modifier.align(Alignment.Center).width(54.dp).fillMaxHeight().clip(shape)
                .background(Ink).border(1.dp, Stroke, shape),
        ) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(total).background(Peach.copy(alpha = .30f)))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(confirmed).background(Peach))
        }
        Box(Modifier.offset(y = maxHeight * (1 - marker)).fillMaxWidth().height(2.dp).background(Lime))
    }
}

@Composable
private fun FocusScreen(state: DailySnapshot, clock: ClockSample, model: CapsuleViewModel) {
    var choosingOutcome by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val focus = state.active
    val target = if (focus != null) state.activeTarget else state.nextTarget
    Heading("Focus", target?.title ?: "Open focus")
    if (focus == null) {
        SectionCard {
            Text("Choose a session", style = MaterialTheme.typography.titleLarge)
            if (target?.highStakes == true) Caption("HIGH STAKES", Peach)
            val suggested = target?.plannedMinutes ?: 25
            Button(onClick = { model.start(target, suggested) }, modifier = Modifier.fillMaxWidth()) {
                Text("Start ${suggested}m countdown")
            }
            FilledTonalButton(onClick = { model.start(target, null) }, modifier = Modifier.fillMaxWidth()) {
                Text("Start an open timer")
            }
        }
    } else {
        val reading = focus.read(clock)
        val paused = focus.startedElapsedMs == null || reading.interrupted
        val timerState = when {
            reading.interrupted -> "INTERRUPTED"
            reading.expired -> "TIME IS UP"
            paused -> "PAUSED"
            focus.plannedMs != null -> "TIME REMAINING"
            else -> "ELAPSED"
        }
        SectionCard {
            Caption(timerState, if (reading.expired) Lime else Peach)
            Text(
                timerLabel(reading.displayMs, focus.plannedMs != null),
                style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Monospace, fontSize = 52.sp),
            )
            if (reading.interrupted) {
                Text("The timer was interrupted. You can resume or save the time recorded before the interruption.")
            }
            if (focus.plannedMs != null) {
                val progress = (reading.totalMs.toFloat() / focus.plannedMs).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), trackColor = Stroke)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!reading.expired) {
                    FilledTonalButton(onClick = { if (paused) model.resume() else model.pause() }, modifier = Modifier.weight(1f)) {
                        Text(if (paused) "Resume" else "Pause")
                    }
                }
                Button(
                    onClick = {
                        if (!paused) model.pause()
                        choosingOutcome = true
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Finish") }
            }
            TextButton(onClick = { confirmDiscard = true }) { Text("Discard session", color = Muted) }
        }
    }
    if (choosingOutcome) {
        AlertDialog(
            onDismissRequest = { choosingOutcome = false },
            title = { Text("What moved forward?") },
            text = {
                Column {
                    for (outcome in Outcome.entries.filter { it != Outcome.DONE || target != null }) {
                        TextButton(onClick = {
                            choosingOutcome = false
                            model.finish(outcome)
                        }) { Text(outcome.label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosingOutcome = false }) { Text("Back to timer") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this session?") },
            text = { Text("This session’s time won’t be added to your capsule.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    model.discard()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep session") } },
        )
    }
}

@Composable
private fun GoalsScreen(state: DailySnapshot, model: CapsuleViewModel) {
    var addGoal by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf(false) }
    Heading("Goals", "Turn a big goal into a small target you can start.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { addTarget = true }) { Text("Add target") }
        FilledTonalButton(onClick = { addGoal = true }) { Text("Add goal") }
    }
    if (state.goals.isEmpty() && state.targets.isEmpty()) {
        SectionCard { Text("Add one goal, then create its first target.") }
    }
    for (goal in state.goals) {
        val tasks = state.targets.filter { it.goalId == goal.id }
        SectionCard {
            Text(goal.title, style = MaterialTheme.typography.titleLarge)
            Caption("${tasks.count { it.done }} of ${tasks.size} targets done" +
                (goal.dueDate?.let { " · Due ${LocalDate.parse(it).format(dateFormat)}" } ?: ""))
            for (task in tasks) TargetRow(task, state.active != null, model)
        }
    }
    val standalone = state.targets.filter { it.goalId == null }
    if (standalone.isNotEmpty()) {
        SectionCard {
            Text("Standalone targets", style = MaterialTheme.typography.titleLarge)
            for (task in standalone) TargetRow(task, state.active != null, model)
        }
    }
    if (addGoal) GoalEditor(onDismiss = { addGoal = false }) { title, date ->
        model.addGoal(title, date)
        addGoal = false
    }
    if (addTarget) TargetEditor(state.goals, onDismiss = { addTarget = false }) { title, goal, minutes, stakes, date ->
        model.addTarget(title, goal, minutes, stakes, date)
        addTarget = false
    }
}

@Composable
private fun TargetRow(task: Target, hasActive: Boolean, model: CapsuleViewModel) {
    HorizontalDivider(color = Stroke)
    Text(task.title, style = MaterialTheme.typography.titleMedium)
    Caption(
        buildString {
            append(if (task.done) "DONE" else "${task.plannedMinutes}m")
            if (task.highStakes) append(" · HIGH STAKES")
            task.dueDate?.let { append(" · Due ${LocalDate.parse(it).format(dateFormat)}") }
        },
        if (task.done) Lime else Muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!task.done) {
            TextButton(onClick = {
                if (hasActive) model.navigate(Screen.FOCUS) else model.start(task, task.plannedMinutes)
            }) { Text(if (hasActive) "Open timer" else "Start") }
        }
        TextButton(onClick = { model.markDone(task) }) { Text(if (task.done) "Reopen" else "Mark done") }
    }
}

@Composable
private fun InsightsScreen(state: DailySnapshot, clock: ClockSample) {
    Heading("Insights", "Your focus time and target for today.")
    val plan = state.plan ?: return
    val pace = state.pace(clock)
    SectionCard {
        Text("Today’s pace", style = MaterialTheme.typography.titleLarge)
        Text("${durationLabel(state.workedMs)} confirmed · ${durationLabel(plan.minimumMs)} minimum")
        if (pace != null && !plan.rest) {
            Text("${durationLabel(pace.expectedMs)} expected by now")
            Caption("Work window · ${scheduleLabel(state.settings.startMinute)}–${scheduleLabel(state.settings.endMinute)}")
        } else Caption("REST DAY", Lime)
        Text("Quality streak · ${state.streak} days", color = Lime)
        Text("Qualify by reaching the daily minimum and recording meaningful progress in a session.", color = Muted)
    }
    SectionCard {
        Text("Last seven days", style = MaterialTheme.typography.titleLarge)
        for (offset in 6 downTo 0) {
            val date = state.date.minusDays(offset.toLong())
            val entry = state.work[date]
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(date.format(dateFormat), color = Muted)
                Text(entry?.let { durationLabel(it.workedMs) } ?: "—")
            }
        }
    }
    if (state.recentSessions.isNotEmpty()) {
        SectionCard {
            Text("Recent sessions", style = MaterialTheme.typography.titleLarge)
            for (session in state.recentSessions) {
                val title = state.targets.firstOrNull { it.id == session.targetId }?.title ?: "Open focus"
                val outcome = Outcome.entries.firstOrNull { it.name == session.outcome }?.label
                Text(title, style = MaterialTheme.typography.titleMedium)
                Caption("${durationLabel(session.durationMs)} · ${outcome ?: "Saved"}")
            }
        }
    }
}
