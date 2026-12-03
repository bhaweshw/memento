package app.capsule.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capsule.focus.CapsuleViewModel
import app.capsule.focus.Screen
import app.capsule.focus.data.DailySnapshot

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
        containerColor = ArenaBg,
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    shape = RectangleShape,
                    containerColor = ArenaVolt,
                    contentColor = ArenaInk,
                ) {
                    Text(
                        text = data.visuals.message,
                        fontWeight = FontWeight.Bold,
                        color = ArenaInk,
                    )
                }
            }
        },
        topBar = {
            val current = state
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ArenaBg)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append("CAPSULE")
                            withStyle(SpanStyle(color = ArenaAttack)) { append("//") }
                            append("ARENA")
                        },
                        style = ArenaDisplayStyle.copy(fontSize = 24.sp, lineHeight = 24.sp),
                        color = ArenaText,
                        modifier = Modifier.clickable {
                            if (current?.settings?.setupComplete == true) model.navigate(Screen.TODAY)
                        },
                    )
                    if (current?.settings?.setupComplete == true) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArenaBadge(
                                text = "${current.streak}d streak",
                                tone = ArenaBoxTone.Volt,
                                icon = ArenaIcons.Streak,
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .border(2.dp, ArenaLineStrong)
                                    .clickable { showPlan = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ArenaIcons.Settings,
                                    contentDescription = "Work plan",
                                    tint = ArenaText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = ArenaLine, thickness = 2.dp)
            }
        },
        bottomBar = {
            if (state?.settings?.setupComplete == true) {
                ArenaNavBar(
                    current = if (screen == Screen.FOCUS) Screen.DUEL else screen,
                    onSelect = { model.navigate(it) },
                )
            }
        },
    ) { padding ->
        val current = state
        if (current == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                if (error == null) {
                    CircularProgressIndicator(color = ArenaVolt)
                } else {
                    ArenaButton(text = "Retry", onClick = { model.refresh() })
                }
            }
        } else {
            key(screen) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (!current.settings.setupComplete) {
                        SetupContent(current.settings) { model.saveSettings(it) }
                    } else {
                        ActiveRouteContent(screen, current, clock, model)
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            if (showPlan) {
                ArenaModalDialog(title = "Work plan", onDismiss = { showPlan = false }) {
                    PlanForm(current.settings) {
                        model.saveSettings(it)
                        showPlan = false
                    }
                    ArenaButton(
                        text = "Close",
                        onClick = { showPlan = false },
                        tone = ArenaButtonTone.Ghost,
                        small = true,
                        block = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveRouteContent(
    screen: Screen,
    current: DailySnapshot,
    clock: app.capsule.focus.domain.ClockSample,
    model: CapsuleViewModel,
) {
    when (screen) {
        Screen.TODAY -> TodayScreen(current, clock, model)
        Screen.DUEL -> DuelScreen(current, clock, model)
        Screen.GOALS -> GoalsScreen(current, model)
        Screen.RANKS -> RanksScreen(current)
        Screen.INSIGHTS -> InsightsScreen(current, clock)
        Screen.FOCUS -> FocusScreen(current, clock, model)
    }
}

@Composable
private fun ArenaNavBar(
    current: Screen,
    onSelect: (Screen) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ArenaSurface)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = ArenaLine, thickness = 2.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (item in Screen.entries.filter { it.inNav }) {
                val active = item == current
                val icon = when (item) {
                    Screen.TODAY -> ArenaIcons.Today
                    Screen.DUEL -> ArenaIcons.Duel
                    Screen.GOALS -> ArenaIcons.Goals
                    Screen.RANKS -> ArenaIcons.Leaderboard
                    Screen.INSIGHTS -> ArenaIcons.Insights
                    Screen.FOCUS -> ArenaIcons.Duel
                }
                val fg = if (active) ArenaInk else ArenaText
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .background(if (active) ArenaAttack else ArenaSurface)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.label.uppercase(),
                        color = fg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
