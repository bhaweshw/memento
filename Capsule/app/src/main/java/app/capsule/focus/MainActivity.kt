package app.capsule.focus

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import app.capsule.focus.data.CapsuleRepository
import app.capsule.focus.data.DailySnapshot
import app.capsule.focus.data.Outcome
import app.capsule.focus.data.PlanSettings
import app.capsule.focus.data.Target
import app.capsule.focus.data.read
import app.capsule.focus.ui.CapsuleApp
import app.capsule.focus.widgets.refreshWidgets
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val OPEN_SCREEN = "app.capsule.focus.OPEN_SCREEN"

enum class Screen(val label: String, val inNav: Boolean = true) {
    TODAY("Today"),
    DUEL("Duel"),
    GOALS("Goals"),
    RANKS("Ranks"),
    INSIGHTS("Insights"),
    FOCUS("Round", inNav = false),
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<CapsuleViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ink = android.graphics.Color.rgb(10, 10, 11)
        enableEdgeToEdge(SystemBarStyle.dark(ink), SystemBarStyle.dark(ink))
        route(intent)
        setContent { CapsuleApp(model) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.refresh()
                while (true) {
                    model.tick()
                    delay(1_000)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route(intent)
        model.refresh()
    }

    private fun route(intent: Intent) {
        val screen = Screen.entries.firstOrNull { it.name == intent.getStringExtra(OPEN_SCREEN) }
        if (screen != null) model.navigate(screen)
    }
}

class CapsuleViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CapsuleRepository(application)
    private val lock = Mutex()
    private val _snapshot = MutableStateFlow<DailySnapshot?>(null)
    private val _clock = MutableStateFlow(repository.clock())
    private val _screen = MutableStateFlow(Screen.TODAY)
    private val _error = MutableStateFlow<String?>(null)
    private var refreshedAtExpiry: String? = null
    val snapshot = _snapshot.asStateFlow()
    val clock = _clock.asStateFlow()
    val screen = _screen.asStateFlow()
    val error = _error.asStateFlow()

    fun navigate(screen: Screen) { _screen.value = screen }
    fun clearError() { _error.value = null }

    fun tick() {
        val now = repository.clock()
        _clock.value = now
        val current = _snapshot.value ?: return
        val date = Instant.ofEpochMilli(now.wallMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val active = current.active
        if (date != current.date) refresh()
        else if (active != null && active.read(now).expired && refreshedAtExpiry != active.sessionId) {
            refreshedAtExpiry = active.sessionId
            refresh()
        }
    }

    fun refresh() = change { }
    fun saveSettings(settings: PlanSettings) = change { saveSettings(settings) }
    fun addGoal(title: String, dueDate: String?) = change { addGoal(title, dueDate) }
    fun addTarget(title: String, goalId: String?, minutes: Int, highStakes: Boolean, dueDate: String?) =
        change { addTarget(title, goalId, minutes, highStakes, dueDate) }
    fun markDone(target: Target) = change { markTarget(target.id, !target.done) }

    fun start(target: Target?, minutes: Int?) {
        navigate(Screen.FOCUS)
        change { start(target?.id, minutes) }
    }

    fun pause() = change { pause() }
    fun resume() = change { resume() }
    fun finish(outcome: Outcome) = change { finish(outcome) }
    fun discard() = change { discard() }

    private fun change(action: suspend CapsuleRepository.() -> Unit) = viewModelScope.launch {
        lock.withLock {
            try {
                repository.action()
                val now = repository.clock()
                val state = repository.snapshot(now)
                _clock.value = now
                _snapshot.value = state
                refreshWidgets(getApplication(), state, now)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("Capsule", "Could not update local focus data", error)
                _error.value = "Capsule couldn’t update. Please try again."
            }
        }
    }
}
