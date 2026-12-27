@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.gymfit.app.data.food.EnergyDay
import com.gymfit.app.data.food.Nutrients
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.food.StepStatus
import com.gymfit.app.data.food.energy
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.data.methods.WorkoutMethods
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BrandRow
import com.gymfit.app.ui.components.EmptyState
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.ProgressSegments
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.TrainingCover
import com.gymfit.app.ui.components.rememberToday
import com.gymfit.app.ui.components.weekday
import com.gymfit.app.ui.food.TrackSection
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import com.gymfit.app.update.UpdateStatus
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** "Chest · Shoulders · Triceps" for a day's focus muscles. */
fun focusSummary(focus: List<String>): String {
    val muscles = focus.mapNotNull(Muscle::fromId)
    val names = muscles.map { m ->
        when (m) {
            Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS -> "Shoulders"
            Muscle.LATS, Muscle.UPPER_BACK, Muscle.LOWER_BACK, Muscle.TRAPS -> "Back"
            Muscle.ABS, Muscle.OBLIQUES -> "Core"
            Muscle.ADDUCTORS, Muscle.ABDUCTORS -> "Hips"
            else -> m.label
        }
    }.distinct()
    if (names.isEmpty()) return "Any muscles"
    if (names.size <= 4) return names.joinToString(" · ")
    val groups = muscles.map { it.group }.distinct()
    return if (groups.size > 4) "Whole body" else groups.joinToString(" · ") { it.label }
}

@Composable
fun HomeScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val state by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val update by container.updater.status.collectAsStateWithLifecycle()
    val plan = state.current
    val c = GymFit.colors
    val savedLog by container.log.state.collectAsStateWithLifecycle(initialValue = null)
    val log = savedLog ?: LogState()
    val today = rememberToday()
    val food by container.food.state.collectAsStateWithLifecycle(initialValue = null)
    val steps by container.steps.history.collectAsStateWithLifecycle(initialValue = StepHistory())
    val stepStatus by container.steps.status.collectAsStateWithLifecycle()
    val drive by container.drive.state.collectAsStateWithLifecycle(initialValue = null)
    val stepsToday = steps.on(today).takeIf { it > 0 || stepStatus == StepStatus.COUNTING }

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { BrandRow(nav::settings) { IconAction(Icons.Outlined.CalendarMonth, "Workout calendar", onClick = nav::calendar) } }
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

        val day = plan?.let { log.nextDay(it, today) }
        if (plan != null && day != null) {
            // Until the log is read, the next day is not known yet.
            if (savedLog != null) item {
                val marks = log.week(plan.id, day, today)
                WorkoutHero(plan, day, day.exercises.count { it.id in marks.done }, weekDone = marks.finished) {
                    if (day.exercises.isEmpty()) nav.picker(plan.id, day.id) else nav.plan(plan.id, day.id)
                }
            }
            item { food?.let { FoodSummary(it.energy(today, steps, log, state.plans), it.eaten(today), stepsToday, steps.stopped, it.cardioOn(today).sumOf { session -> session.minutes }, nav::track) } }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your split", style = GymFitType.title, color = c.ink, modifier = Modifier.weight(1f))
                    TextAction("View plan ↗", onClick = { nav.plan(plan.id) }, color = c.ink)
                }
            }
            items(plan.days.size, key = { plan.days[it].id }) { index ->
                val d = plan.days[index]
                val finishedOn = log.week(plan.id, d, today).finishedOn
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { nav.plan(plan.id, d.id) }
                    .heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text((index + 1).toString().padStart(2, '0'), style = GymFitType.meta,
                        color = if (d.id == day.id) c.accentText else c.inkMuted, modifier = Modifier.width(36.dp))
                    Text(d.name, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
                    if (finishedOn != null) {
                        Text(weekday(finishedOn, short = true), style = GymFitType.meta, color = c.accentText)
                        Icon(Icons.Filled.Check, "Completed", tint = c.accentText, modifier = Modifier.padding(start = 6.dp))
                    } else Text(if (d.exercises.size == 1) "1 exercise" else "${d.exercises.size} exercises",
                        style = GymFitType.meta, color = c.inkMuted)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.ink)
                }
                Hairline(Modifier.padding(horizontal = 20.dp))
            }
        } else {
            item { food?.let { FoodSummary(it.energy(today, steps, log, state.plans), it.eaten(today), stepsToday, steps.stopped, it.cardioOn(today).sumOf { session -> session.minutes }, nav::track) } }
            item {
                EmptyState(
                    Icons.Outlined.CalendarMonth,
                    "Build your training plan",
                    "Pick a method like Push Pull Legs, choose exercises for every day, and see how to do each one and which muscles it trains.",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    PrimaryButton("Create a plan", onClick = { nav.methods() }, modifier = Modifier.fillMaxWidth())
                    SecondaryButton("Let the AI coach build one", onClick = { nav.buildPlanWithCoach() }, modifier = Modifier.fillMaxWidth(), height = 52.dp, radius = 16.dp)
                    if (drive?.on == false) TextAction("Used GymFit before? Get your data back", onClick = { nav.settings() })
                }
            }
        }

        item { Overline("Explore", Modifier.padding(start = 24.dp, top = 24.dp, bottom = 10.dp)) }
        item {
            // Every card reserves the same number of lines, so all three are the same height.
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ExploreCard(Icons.Outlined.Accessibility, c.musclePrimary, "Muscle map", "Tap a muscle, see what trains it") { nav.muscleExplorer() } }
                item { ExploreCard(Icons.Outlined.AutoAwesome, c.accentText, "AI coach", "Let ChatGPT, Claude or Gemini build a plan") { nav.buildPlanWithCoach() } }
                item { ExploreCard(Icons.Outlined.GridView, c.ink, "Methods", "${WorkoutMethods.all.size} ways to split your week") { nav.methods() } }
            }
        }
    }
}

@Composable
private fun WorkoutHero(plan: Plan, day: PlanDay, done: Int, weekDone: Boolean, open: () -> Unit) {
    val total = day.exercises.size
    TrainingCover(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), press = true) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.padding(start = 6.dp, top = 20.dp, bottom = 22.dp)) {
                Overline(plan.name, color = Color.White)
                Text(day.name, style = GymFitType.display, color = Color.White, modifier = Modifier.padding(vertical = 6.dp))
                Text(focusSummary(day.focus), style = GymFitType.body, color = Color.White)
                ProgressSegments(total, done, Modifier.widthIn(max = 154.dp).padding(top = 18.dp), Color.White.copy(.35f))
                Text(when {
                    weekDone -> "Every workout done this week"
                    total > 0 -> "$done of $total done"
                    else -> "No exercises yet"
                }, style = GymFitType.meta,
                    color = Color.White, modifier = Modifier.padding(top = 6.dp))
            }
            PrimaryButton(when {
                total == 0 -> "Add exercises"
                done == total -> "Review workout"
                done > 0 -> "Continue workout"
                else -> "Open workout"
            }, open, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.ArrowForward)
        }
    }
}

/** Each number opens the relevant tab for today. */
@Composable
private fun FoodSummary(
    energy: EnergyDay?, eaten: Nutrients, steps: Int?, stopped: Boolean, cardio: Int, open: (TrackSection) -> Unit,
) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), padding = PaddingValues(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun stat(value: String, label: String, section: TrackSection) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { open(section) }
                    .padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val icon = when (section) {
                        TrackSection.CARDIO -> Icons.Outlined.MonitorHeart
                        TrackSection.STEPS -> Icons.AutoMirrored.Filled.DirectionsWalk
                        TrackSection.FOOD -> Icons.Outlined.Restaurant
                    }
                    Icon(icon, null, tint = c.accentText, modifier = Modifier.padding(bottom = 4.dp).size(19.dp))
                    Text(value, style = GymFitType.stat, color = c.ink)
                    Text(label, style = GymFitType.meta, color = c.inkMuted)
                }
            }
            stat("%,d".format(energy?.left?.let { abs(it) } ?: eaten.kcal.roundToInt()), when {
                energy == null -> "kcal eaten"
                energy.left < 0 -> "kcal over"
                else -> "kcal left"
            }, TrackSection.FOOD)
            stat(steps?.let { "%,d".format(it) } ?: "–", if (stopped) "steps paused" else "steps", TrackSection.STEPS)
            stat("$cardio min", "cardio", TrackSection.CARDIO)
        }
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
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today", style = GymFitType.display, color = c.ink, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.LocalFireDepartment, null, tint = c.accentText)
            Text(if (info.current == 1) "1 day" else "${info.current} days", style = GymFitType.bodyStrong,
                color = c.ink, modifier = Modifier.padding(start = 6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M","T","W","T","F","S","S").forEachIndexed { i, label ->
                val date = monday.plusDays(i.toLong())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = GymFitType.meta, color = c.inkMuted)
                    Box(Modifier.padding(top = 4.dp).size(34.dp).clip(CircleShape).then(when {
                        date == today -> Modifier.background(c.accent)
                        date in workouts -> Modifier.border(1.5.dp, c.accent, CircleShape)
                        else -> Modifier
                    }), contentAlignment = Alignment.Center) {
                        Text(date.dayOfMonth.toString(), style = GymFitType.bodyStrong,
                            color = if (date == today) c.onAccent else c.ink)
                    }
                }
            }
        }
    }
}
