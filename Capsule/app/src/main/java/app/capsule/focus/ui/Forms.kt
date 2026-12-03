package app.capsule.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.capsule.focus.data.Goal
import app.capsule.focus.data.PlanSettings
import app.capsule.focus.domain.DAY_MINUTES
import java.time.LocalDate
import java.time.format.DateTimeParseException

@Composable
internal fun SetupContent(settings: PlanSettings, onSave: (PlanSettings) -> Unit) {
    Heading("Set your work plan", "Start with a daily focus target. Your tracked work builds the weekly reference.")
    SectionCard { PlanForm(settings, onSave) }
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextField(minutes, { if (it.length <= 4) minutes = it }, "First-week target in minutes", numeric = true)
        TextField(from, { if (it.length <= 5) from = it }, "Work starts (HH:mm)")
        TextField(to, { if (it.length <= 5) to = it }, "Work ends (HH:mm)")
        Text("Rest days", style = MaterialTheme.typography.titleMedium)
        val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        for (start in listOf(0, 4)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (index in start until minOf(start + 4, days.size)) {
                    val bit = 1 shl index
                    FilterChip(
                        selected = restMask and bit != 0,
                        onClick = { restMask = restMask xor bit },
                        label = { Text(days[index]) },
                    )
                }
            }
        }
        if (!valid) Text("Enter a target of 1–1440 minutes and a work window that ends later the same day.", color = Peach)
        Button(
            onClick = {
                if (target != null && parsedFrom != null && parsedTo != null) {
                    onSave(settings.copy(manualMinutes = target, startMinute = parsedFrom, endMinute = parsedTo, restMask = restMask))
                }
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (settings.setupComplete) "Save work plan" else "Open my capsule") }
    }
}

@Composable
internal fun GoalEditor(onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    val date = parsedDate(due)
    val valid = title.isNotBlank() && (due.isBlank() || date != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a big goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(title, { if (it.length <= 100) title = it }, "Goal name")
                TextField(due, { if (it.length <= 10) due = it }, "Optional deadline (YYYY-MM-DD)")
            }
        },
        confirmButton = { Button(onClick = { onSave(title, date) }, enabled = valid) { Text("Add goal") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a small target") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(title, { if (it.length <= 100) title = it }, "What will you do?")
                TextField(minutes, { if (it.length <= 3) minutes = it }, "Estimated minutes (1–480)", numeric = true)
                TextField(due, { if (it.length <= 10) due = it }, "Optional deadline (YYYY-MM-DD)")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("High stakes")
                    Switch(checked = stakes, onCheckedChange = { stakes = it })
                }
                if (goals.isNotEmpty()) {
                    TextButton(onClick = { pickGoal = true }) { Text(goal?.title ?: "Attach to a goal") }
                    DropdownMenu(expanded = pickGoal, onDismissRequest = { pickGoal = false }) {
                        DropdownMenuItem(text = { Text("Standalone") }, onClick = {
                            goal = null
                            pickGoal = false
                        })
                        for (item in goals) DropdownMenuItem(text = { Text(item.title) }, onClick = {
                            goal = item
                            pickGoal = false
                        })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { duration?.let { onSave(title, goal?.id, it, stakes, date) } }, enabled = valid) { Text("Add target") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextField(value: String, onChange: (String) -> Unit, label: String, numeric: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
    )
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
