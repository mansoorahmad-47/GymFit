@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.navigation.CoachRoute
import com.gymfit.app.ui.navigation.LibraryRoute
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.UpdateStatus
import java.time.LocalDate

/** "Chest · Shoulders · Triceps" for a day's focus muscles. */
fun focusSummary(focus: List<String>): String {
    val names = focus.mapNotNull { Muscle.fromId(it) }.map { m ->
        when (m) {
            Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS -> "Shoulders"
            Muscle.LATS, Muscle.UPPER_BACK, Muscle.LOWER_BACK, Muscle.TRAPS -> "Back"
            Muscle.ABS, Muscle.OBLIQUES -> "Core"
            Muscle.ADDUCTORS, Muscle.ABDUCTORS -> "Hips"
            else -> m.label
        }
    }.distinct()
    return when {
        names.isEmpty() -> "Any muscles"
        names.size > 5 -> "Whole body"
        else -> names.joinToString(" · ")
    }
}

@Composable
fun HomeScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val update by container.updater.status.collectAsStateWithLifecycle()
    val plan = state.plans.firstOrNull { it.id == state.activePlanId } ?: state.plans.maxByOrNull { it.updatedAt }
    val c = GymFit.colors
    val log by container.log.state.collectAsStateWithLifecycle(initialValue = LogState())
    val today = remember { LocalDate.now() }

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Spacer(Modifier.statusBarsPadding().padding(top = 12.dp)) }
        val u = update
        val updateVersion = (u as? UpdateStatus.Available)?.release?.version ?: (u as? UpdateStatus.ReadyToInstall)?.release?.version
        if (updateVersion != null) {
            item {
                GfCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), onClick = nav::update, padding = PaddingValues(horizontal = 14.dp, vertical = 14.dp), radius = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Download, contentDescription = null, tint = c.accentText, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "GymFit $updateVersion " + if (u is UpdateStatus.ReadyToInstall) "is ready to install" else "is available",
                            Modifier.weight(1f), style = GymFitType.body, color = c.ink,
                        )
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
                    }
                }
            }
        }

        item { StreakCard(log.workoutDates, today, onClick = nav::calendar) }

        if (plan != null) {
            item { PlanHeader(plan) }
            val lastOpened = state.lastOpenedDays[plan.id] ?: plan.days.firstOrNull()?.id
            val rows = plan.days.withIndex().chunked(2)
            items(rows.size) { r ->
                // Both tiles in a row take the height of the taller one, and every tile reserves the same lines.
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows[r].forEach { (i, day) ->
                        val doneToday = day.exercises.isNotEmpty() &&
                            log.dayLog(today, plan.id, day.id)?.done?.containsAll(day.exercises.map { it.id }) == true
                        DayTile(day, i, last = day.id == lastOpened, doneToday = doneToday, Modifier.weight(1f).fillMaxHeight()) { nav.plan(plan.id, day.id) }
                    }
                    if (rows[r].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            item {
                EmptyState(
                    Icons.Outlined.CalendarMonth,
                    "Build your training plan",
                    "Pick a method like Push Pull Legs, choose exercises for every day, and see how to do each one and which muscles it trains.",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    PrimaryButton("Create a plan", onClick = { nav.methods() }, modifier = Modifier.fillMaxWidth())
                    SecondaryButton("Let the AI coach build one", onClick = { nav.tab(CoachRoute) }, modifier = Modifier.fillMaxWidth(), height = 52.dp, radius = 16.dp)
                }
            }
        }

        item { Overline("Explore", Modifier.padding(start = 24.dp, top = 24.dp, bottom = 10.dp)) }
        item {
            // Every card reserves the same number of lines, so all three are the same height.
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ExploreCard(Icons.Outlined.Accessibility, c.musclePrimary, "Muscle map", "Tap a muscle, see what trains it") { nav.tab(LibraryRoute) } }
                item { ExploreCard(Icons.Outlined.AutoAwesome, c.accentText, "AI coach", "Let ChatGPT, Claude or Gemini build a plan") { nav.tab(CoachRoute) } }
                item { ExploreCard(Icons.Outlined.GridView, c.ink, "Methods", "${WorkoutMethods.all.size} ways to split your week") { nav.methods() } }
            }
        }
    }
}

@Composable
private fun PlanHeader(plan: Plan) {
    val c = GymFit.colors
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp)) {
        Overline("Your plan")
        Text(plan.name, style = GymFitType.heading.copy(fontSize = GymFitType.heading.fontSize * 1.14f), color = c.ink, modifier = Modifier.padding(top = 6.dp))
        Text(
            "${plan.days.size} days · ${plan.days.sumOf { it.exercises.size }} exercises",
            style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun DayTile(day: PlanDay, index: Int, last: Boolean, doneToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(c.surface)
            .border(if (last) 2.dp else 1.dp, if (last) c.accent else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Overline(
            when {
                doneToday -> "Done today ✓"
                last -> "Last opened"
                else -> "Day ${index + 1}"
            },
            color = if (doneToday || last) c.accentText else c.inkSubtle,
        )
        Text(day.name, style = GymFitType.title.copy(fontSize = GymFitType.titleSm.fontSize * 1.1f), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(focusSummary(day.focus), style = GymFitType.caption, color = c.inkMuted, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        Text(
            if (day.exercises.isEmpty()) "No exercises yet" else "${day.exercises.size} exercises",
            style = GymFitType.caption, color = if (day.exercises.isEmpty()) c.accentText else c.ink,
            modifier = Modifier.padding(top = 4.dp), maxLines = 1,
        )
    }
}

@Composable
private fun ExploreCard(icon: ImageVector, tint: Color, title: String, note: String, onClick: () -> Unit) {
    val c = GymFit.colors
    GfCard(Modifier.width(156.dp), onClick = onClick, padding = PaddingValues(14.dp), radius = 16.dp) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(title, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(note, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp), minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Streak at a glance, with this week's days; opens the calendar. */
@Composable
private fun StreakCard(workouts: Set<LocalDate>, today: LocalDate, onClick: () -> Unit) {
    val c = GymFit.colors
    val info = Streaks.info(workouts, today)
    val monday = Streaks.weekStart(today)
    GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), onClick = onClick, padding = PaddingValues(14.dp), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = if (info.current > 0) c.accent else c.inkSubtle, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (info.current > 0) "${info.current}-day streak" else "Start a streak", style = GymFitType.bodyStrong, color = c.ink)
                Text("This week ${info.thisWeek} of ${Streaks.WEEKLY_TARGET} · Sunday off", style = GymFitType.caption, color = c.inkMuted)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open calendar", tint = c.inkSubtle)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, label ->
                val date = monday.plusDays(i.toLong())
                val done = date in workouts
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .then(
                                when {
                                    done -> Modifier.background(c.accent)
                                    date == today -> Modifier.border(1.5.dp, c.ink, CircleShape)
                                    else -> Modifier.background(c.surfaceRaised)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) { if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(16.dp)) }
                    Text(label, style = GymFitType.caption, color = if (i == 6) c.inkSubtle else c.inkMuted, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}
