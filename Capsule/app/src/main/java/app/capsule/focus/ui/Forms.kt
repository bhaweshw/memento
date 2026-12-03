package app.capsule.focus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.capsule.focus.data.Goal
import app.capsule.focus.data.PlanSettings
import app.capsule.focus.domain.DAY_MINUTES
import app.capsule.focus.domain.MINUTE_MS
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.ceil

@Composable
internal fun SetupContent(settings: PlanSettings, onSave: (PlanSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArenaLabel("First run")
        Row {
            Text(
                text = "SET YOUR ",
                style = MaterialTheme.typography.headlineLarge,
                color = ArenaText,
            )
            Text(
                text = "LINE.",
                style = MaterialTheme.typography.headlineLarge,
                color = ArenaAttack,
            )
        }
        Text(
            text = "Start with a daily focus target and work window. Your tracked days build the 90% weekly reference.",
            style = MaterialTheme.typography.bodyMedium,
            color = ArenaMuted,
        )
    }
    ArenaBox {
        PlanForm(settings, onSave)
    }
}

@Composable
internal fun PlanForm(settings: PlanSettings, onSave: (PlanSettings) -> Unit) {
    var minutes by remember { mutableStateOf(settings.manualMinutes.toString()) }
    var from by remember { mutableStateOf(scheduleLabel(settings.startMinute)) }
    var to by remember { mutableStateOf(scheduleLabel(settings.endMinute)) }
    var restMask by remember { mutableStateOf(settings.restMask) }
    val parsedFrom = parseMinute(from)
    val parsedTo = parseMinute(to)
    val target = minutes.toIntOrNull()
    val valid = target != null && target in 1..DAY_MINUTES && parsedFrom != null && parsedTo != null && parsedFrom < parsedTo

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ArenaTextField(
            value = minutes,
            onChange = { if (it.length <= 4) minutes = it },
            label = "First-week daily minimum (minutes)",
            numeric = true,
            isError = target == null || target !in 1..DAY_MINUTES,
            hint = target?.let {
                val scale = ceil(it / 0.9).toLong() * MINUTE_MS
                "Daily minimum: ${durationPaddedLabel(it * MINUTE_MS)} · Full capsule scale: ${durationPaddedLabel(scale)}"
            },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaTextField(
                value = from,
                onChange = { if (it.length <= 5) from = it },
                label = "Window starts (HH:mm)",
                isError = parsedFrom == null,
                modifier = Modifier.weight(1f),
            )
            ArenaTextField(
                value = to,
                onChange = { if (it.length <= 5) to = it },
                label = "Window ends (HH:mm)",
                isError = parsedTo == null || (parsedFrom != null && parsedFrom >= parsedTo),
                modifier = Modifier.weight(1f),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ArenaLabel("Rest days")
            val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            for (start in listOf(0, 4)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (index in start until minOf(start + 4, days.size)) {
                        val bit = 1 shl index
                        val selected = (restMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .background(if (selected) ArenaVolt else ArenaSurface2)
                                .border(2.dp, if (selected) ArenaVolt else ArenaLineStrong)
                                .clickable { restMask = restMask xor bit },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = days[index].uppercase(),
                                color = if (selected) ArenaInk else ArenaText,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    if (start == 4) Spacer(Modifier.weight(1f))
                }
            }
            Text(
                text = "Rest days pause pace alerts and preserve your streak.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaMuted,
            )
        }

        if (!valid) {
            Text(
                text = "Enter 1–1440 minutes and a same-day window where end > start.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaAttack,
            )
        }

        ArenaButton(
            text = if (settings.setupComplete) "Save work plan" else "Enter the arena",
            onClick = {
                if (target != null && parsedFrom != null && parsedTo != null) {
                    onSave(settings.copy(manualMinutes = target, startMinute = parsedFrom, endMinute = parsedTo, restMask = restMask))
                }
            },
            tone = ArenaButtonTone.Attack,
            trailingIcon = ArenaIcons.ArrowRight,
            large = !settings.setupComplete,
            block = true,
            enabled = valid,
        )
    }
}

@Composable
internal fun ArenaModalDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RectangleShape,
            color = ArenaSurface,
            contentColor = ArenaText,
            border = BorderStroke(3.dp, ArenaAttack),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ArenaText,
                )
                content()
            }
        }
    }
}

@Composable
internal fun GoalEditor(onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    val date = parsedDate(due)
    val valid = title.isNotBlank() && (due.isBlank() || date != null)
    ArenaModalDialog(title = "New big goal", onDismiss = onDismiss) {
        ArenaTextField(
            value = title,
            onChange = { if (it.length <= 100) title = it },
            label = "Goal name",
            isError = title.isBlank(),
        )
        ArenaTextField(
            value = due,
            onChange = { if (it.length <= 10) due = it },
            label = "Optional deadline (YYYY-MM-DD)",
            isError = due.isNotBlank() && date == null,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaButton(
                text = "Add goal",
                onClick = { onSave(title, date) },
                enabled = valid,
                small = true,
                modifier = Modifier.weight(1f),
            )
            ArenaButton(
                text = "Cancel",
                onClick = onDismiss,
                tone = ArenaButtonTone.Ghost,
                small = true,
            )
        }
    }
}

@Composable
internal fun TargetEditor(
    goals: List<Goal>,
    onDismiss: () -> Unit,
    onSave: (String, String?, Int, Boolean, String?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("25") }
    var due by remember { mutableStateOf("") }
    var stakes by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf<Goal?>(null) }
    var pickGoal by remember { mutableStateOf(false) }
    val duration = minutes.toIntOrNull()?.takeIf { it in 1..480 }
    val date = parsedDate(due)
    val valid = title.isNotBlank() && duration != null && (due.isBlank() || date != null)

    ArenaModalDialog(title = "New target", onDismiss = onDismiss) {
        ArenaTextField(
            value = title,
            onChange = { if (it.length <= 100) title = it },
            label = "What are you taking down?",
        )
        ArenaTextField(
            value = minutes,
            onChange = { if (it.length <= 3) minutes = it },
            label = "Block minutes (1–480)",
            numeric = true,
            isError = duration == null,
        )
        ArenaTextField(
            value = due,
            onChange = { if (it.length <= 10) due = it },
            label = "Optional deadline (YYYY-MM-DD)",
            isError = due.isNotBlank() && date == null,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { stakes = !stakes }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("High stakes", style = MaterialTheme.typography.titleMedium)
                Text("Pins this fight to the front of Today.", style = MaterialTheme.typography.bodySmall)
            }
            ArenaSwitch(checked = stakes)
        }

        if (goals.isNotEmpty()) {
            Box {
                ArenaButton(
                    text = goal?.title ?: "Attach to a goal (optional)",
                    onClick = { pickGoal = true },
                    tone = ArenaButtonTone.Outline,
                    small = true,
                    block = true,
                )
                DropdownMenu(
                    expanded = pickGoal,
                    onDismissRequest = { pickGoal = false },
                    modifier = Modifier.background(ArenaSurface2),
                ) {
                    DropdownMenuItem(
                        text = { Text("Standalone", color = ArenaText) },
                        onClick = {
                            goal = null
                            pickGoal = false
                        },
                    )
                    for (item in goals) {
                        DropdownMenuItem(
                            text = { Text(item.title, color = ArenaText) },
                            onClick = {
                                goal = item
                                pickGoal = false
                            },
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArenaButton(
                text = "Add target",
                onClick = { duration?.let { onSave(title, goal?.id, it, stakes, date) } },
                enabled = valid,
                small = true,
                modifier = Modifier.weight(1f),
            )
            ArenaButton(
                text = "Cancel",
                onClick = onDismiss,
                tone = ArenaButtonTone.Ghost,
                small = true,
            )
        }
    }
}

@Composable
internal fun ArenaSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = 56.dp, height = 30.dp)
            .background(if (checked) ArenaVolt else ArenaSurface2)
            .border(2.dp, if (checked) ArenaVolt else ArenaLineStrong)
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .background(if (checked) ArenaInk else ArenaMuted),
        )
    }
}

@Composable
private fun ArenaTextField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    numeric: Boolean = false,
    isError: Boolean = false,
    hint: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = ArenaText,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RectangleShape,
            isError = isError,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ArenaBg,
                unfocusedContainerColor = ArenaBg,
                errorContainerColor = ArenaBg,
                focusedTextColor = ArenaText,
                unfocusedTextColor = ArenaText,
                focusedBorderColor = ArenaVolt,
                unfocusedBorderColor = ArenaLineStrong,
                errorBorderColor = ArenaAttack,
                cursorColor = ArenaVolt,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        )
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = ArenaMuted)
        }
    }
}

private fun parseMinute(value: String): Int? {
    val parts = value.trim().split(':')
    if (parts.size != 2 || parts[1].length != 2) return null
    val hours = parts[0].toIntOrNull() ?: return null
    val minutes = parts[1].toIntOrNull() ?: return null
    return when {
        hours == 24 && minutes == 0 -> DAY_MINUTES
        hours in 0..23 && minutes in 0..59 -> hours * 60 + minutes
        else -> null
    }
}

private fun parsedDate(value: String): String? = try {
    LocalDate.parse(value.trim()).takeIf { it.year in 1900..9999 }?.toString()
} catch (_: DateTimeParseException) {
    null
}
