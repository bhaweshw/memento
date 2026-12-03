package app.capsule.focus.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.capsule.focus.MainActivity
import app.capsule.focus.OPEN_SCREEN
import app.capsule.focus.R
import app.capsule.focus.Screen
import app.capsule.focus.data.CapsuleRepository
import app.capsule.focus.data.DailySnapshot
import app.capsule.focus.data.read
import app.capsule.focus.domain.ClockSample
import app.capsule.focus.domain.MINUTE_MS
import app.capsule.focus.ui.durationLabel
import app.capsule.focus.ui.timerLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val START = "app.capsule.focus.widget.START"
private const val PAUSE = "app.capsule.focus.widget.PAUSE"
private const val RESUME = "app.capsule.focus.widget.RESUME"

abstract class CapsuleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAsync(context) { }
    }

    protected fun updateAsync(context: Context, update: suspend CapsuleRepository.() -> Unit) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = CapsuleRepository(app)
                repo.update()
                val clock = repo.clock()
                refreshWidgets(app, repo.snapshot(clock), clock)
            } catch (error: Exception) {
                Log.w("CapsuleWidgets", "Widget refresh failed", error)
            } finally {
                pending.finish()
            }
        }
    }
}

class TimerWidget : CapsuleWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            START -> updateAsync(context) {
                val state = snapshot()
                val target = state.nextTarget
                start(target?.id, target?.plannedMinutes ?: 25)
            }
            PAUSE -> updateAsync(context) { pause() }
            RESUME -> updateAsync(context) { resume() }
            else -> super.onReceive(context, intent)
        }
    }
}

class CapsuleWidget : CapsuleWidgetProvider()
class ReminderWidget : CapsuleWidgetProvider()

fun refreshWidgets(context: Context, state: DailySnapshot, now: ClockSample) {
    val manager = AppWidgetManager.getInstance(context)
    val timerIds = manager.getAppWidgetIds(ComponentName(context, TimerWidget::class.java))
    if (timerIds.isNotEmpty()) manager.updateAppWidget(timerIds, timerView(context, state, now))
    val capsuleIds = manager.getAppWidgetIds(ComponentName(context, CapsuleWidget::class.java))
    if (capsuleIds.isNotEmpty()) manager.updateAppWidget(capsuleIds, capsuleView(context, state))
    val reminderIds = manager.getAppWidgetIds(ComponentName(context, ReminderWidget::class.java))
    if (reminderIds.isNotEmpty()) manager.updateAppWidget(reminderIds, reminderView(context, state, now))
}

private fun timerView(context: Context, state: DailySnapshot, now: ClockSample): RemoteViews {
    val focus = state.active
    val reading = focus?.read(now)
    val running = focus?.startedElapsedMs != null && reading?.interrupted == false && !reading.expired
    val liveDisplay = running && focus?.plannedMs == null
    val openTimer = activity(context, Screen.FOCUS)
    return views(context, "Focus timer").apply {
        setOnClickPendingIntent(R.id.widget_root, openTimer)
        if (reading == null) {
            setTextViewText(R.id.widget_value, if (!state.settings.setupComplete) "Set up Capsule" else "Ready to focus")
            setTextViewText(R.id.widget_detail, if (state.settings.setupComplete) "Start your next target" else "Choose a work plan")
            bindButton(this, "Start", if (state.settings.setupComplete) action(context, START) else openTimer)
        } else {
            setViewVisibility(R.id.widget_chronometer, if (liveDisplay) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.widget_value, if (liveDisplay) View.GONE else View.VISIBLE)
            if (liveDisplay) {
                setChronometer(R.id.widget_chronometer, now.elapsedMs - reading.totalMs, null, true)
            } else {
                val value = if (running) {
                    val end = Instant.ofEpochMilli(now.wallMs + reading.displayMs).atZone(ZoneId.systemDefault())
                    "Ends ${end.format(DateTimeFormatter.ofPattern("HH:mm"))}"
                } else timerLabel(reading.displayMs, reading.limitMs != null)
                setTextViewText(R.id.widget_value, value)
            }
            val detail = when {
                reading.interrupted -> "Interrupted"
                reading.expired -> "Ready to finish"
                running -> "Running"
                else -> "Paused"
            }
            setTextViewText(R.id.widget_detail, detail)
            when {
                reading.expired -> bindButton(this, "Open", openTimer)
                running -> bindButton(this, "Pause", action(context, PAUSE))
                else -> bindButton(this, "Resume", action(context, RESUME))
            }
        }
    }
}

private fun capsuleView(context: Context, state: DailySnapshot): RemoteViews {
    val openToday = activity(context, Screen.TODAY)
    return views(context, "Daily capsule").apply {
        setOnClickPendingIntent(R.id.widget_root, openToday)
        val plan = state.plan
        setTextViewText(R.id.widget_value, if (plan == null) "Set up Capsule" else durationLabel(state.workedMs))
        setTextViewText(
            R.id.widget_detail,
            when {
                plan == null -> "Choose a work plan"
                plan.rest -> "Rest day"
                else -> "${durationLabel(plan.minimumMs)} daily minimum"
            },
        )
        if (plan != null && !plan.rest) {
            setViewVisibility(R.id.widget_progress, View.VISIBLE)
            val percent = (100.0 * state.workedMs / plan.minimumMs).toInt().coerceIn(0, 100)
            setProgressBar(R.id.widget_progress, 100, percent, false)
        }
        bindButton(this, "Open", openToday)
    }
}

private fun reminderView(context: Context, state: DailySnapshot, now: ClockSample): RemoteViews {
    val openToday = activity(context, Screen.TODAY)
    val pace = state.pace(now)
    val target = state.nextTarget
    val behind = pace?.isBehind == true && state.active == null
    return views(context, "Next action").apply {
        setOnClickPendingIntent(R.id.widget_root, openToday)
        setTextViewText(
            R.id.widget_value,
            when {
                !state.settings.setupComplete -> "Set up Capsule"
                state.active != null -> "Session underway"
                state.plan?.rest == true -> "Rest day"
                behind -> "${durationLabel(pace?.gapMs ?: 0)} behind pace"
                target?.highStakes == true -> "High-stakes target"
                else -> "Ready when you are"
            },
        )
        val detail = when {
            state.active != null -> "Open your focus timer"
            state.plan?.rest == true -> "Pace checks are paused"
            behind && (pace?.remainingWorkMs ?: 0) >= MINUTE_MS -> "Pick a focus block that fits"
            target != null -> "${target.plannedMinutes}m next target"
            else -> "See your plan"
        }
        setTextViewText(R.id.widget_detail, detail)
        bindButton(this, "Review", if (state.active != null) activity(context, Screen.FOCUS) else openToday)
    }
}

private fun views(context: Context, title: String) =
    RemoteViews(context.packageName, R.layout.capsule_widget).apply {
        setTextViewText(R.id.widget_title, title)
        setViewVisibility(R.id.widget_chronometer, View.GONE)
        setViewVisibility(R.id.widget_progress, View.GONE)
    }

private fun bindButton(views: RemoteViews, label: String, intent: PendingIntent) {
    views.setTextViewText(R.id.widget_button, label)
    views.setOnClickPendingIntent(R.id.widget_button, intent)
}

private fun activity(context: Context, screen: Screen): PendingIntent = PendingIntent.getActivity(
    context,
    screen.ordinal,
    Intent(context, MainActivity::class.java).putExtra(OPEN_SCREEN, screen.name)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

private fun action(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
    context,
    0,
    Intent(context, TimerWidget::class.java).setAction(action),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
