package com.gymfit.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.log.DayLog
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.ProgressSegments
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.rememberToday
import com.gymfit.app.ui.components.weekday
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** Built when used, so a language change while the app runs is picked up. */
private fun monthFormat() = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private fun dayFormat() = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
private val WEEKDAYS = listOf("M", "T", "W", "T", "F", "S", "S")

/** Streak and a month calendar of workout days. */
@Composable
fun CalendarScreen(nav: AppNavigator) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val log by container.log.state.collectAsStateWithLifecycle(initialValue = LogState())
    val plans by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val today = rememberToday()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    val ym = YearMonth.parse(month)
    val workouts = log.workoutDates
    val info = Streaks.info(workouts, today)

    Column(Modifier.fillMaxSize().background(c.bg)) {
        GfTopBar(onBack = nav::back, title = "Workout calendar")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            item { StreakCard(info) }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", onClick = { month = ym.minusMonths(1).toString() })
                    Text(ym.format(monthFormat()), style = GymFitType.titleSm, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    val canNext = ym.isBefore(YearMonth.from(today))
                    IconAction(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month",
                        onClick = { if (canNext) month = ym.plusMonths(1).toString() },
                        tint = if (canNext) c.ink else c.hairline,
                    )
                }
            }
            item { MonthGrid(ym, today, workouts, log.partialDates, onPick = { picked = it }) }
            item { Legend() }
            val recent = log.days.filter { YearMonth.from(it.localDate) == ym && (it.done.isNotEmpty() || it.counts) }
                .sortedByDescending { it.date }.take(3)
            if (recent.isNotEmpty()) item {
                Text("Recent workouts", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(vertical = 14.dp))
                recent.forEach { day ->
                    Row(Modifier.fillMaxWidth().clickable { picked = day.localDate }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day.dayName.ifBlank { "Workout" }, style = GymFitType.bodyStrong, color = c.ink)
                            Text(day.localDate.format(dayFormat()), style = GymFitType.meta, color = c.inkMuted)
                        }
                        Text(if (day.manual) "Marked" else "${day.done.size} of ${day.total} done",
                            style = GymFitType.meta, color = if (day.counts) c.accentText else c.inkMuted)
                    }
                }
            }
            item {
                GfCard(Modifier.fillMaxWidth().padding(top = 16.dp), padding = PaddingValues(14.dp), radius = 16.dp) {
                    Text("How the streak works", style = GymFitType.bodyStrong, color = c.ink)
                    Text(
                        "Sunday is a rest day and never breaks your streak. From Monday to Saturday you can rest one day a week: " +
                            "train at least ${Streaks.WEEKLY_TARGET} days a week to keep it going. A day counts when you mark all its " +
                            "exercises done, or mark it on this calendar.",
                        style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }

    picked?.let { date ->
        DaySheet(
            date = date,
            logs = log.on(date),
            isWorkout = date in workouts,
            plan = plans.current,
            doneElsewhere = { day -> plans.current?.let { log.week(it.id, day, date).finishedOn }?.takeIf { it != date } },
            onDay = { plan, day, on -> container.appScope.launch { container.log.setDayDone(plan, day, on, date) } },
            onMark = { on -> container.appScope.launch { container.log.setManualWorkout(date, on) } },
            onDismiss = { picked = null },
        )
    }
}

@Composable
private fun StreakCard(info: Streaks.Info) {
    val c = GymFit.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = if (info.current > 0) c.accent else c.inkSubtle, modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (info.current == 1) "1 day" else "${info.current} days", style = GymFitType.display, color = c.ink)
                Text("Current streak", style = GymFitType.meta, color = c.inkMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Best", style = GymFitType.meta, color = c.inkMuted)
                Text(info.best.toString(), style = GymFitType.stat, color = c.ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("This week", style = GymFitType.titleSm, color = c.ink, modifier = Modifier.weight(1f))
            Text("${info.thisWeek} of ${Streaks.WEEKLY_TARGET}", style = GymFitType.bodyStrong, color = c.ink)
        }
        ProgressSegments(Streaks.WEEKLY_TARGET, info.thisWeek)
        Text(
            when {
                info.current == 0 -> "Finish today's workout to start a streak."
                info.skipsLeft > 0 -> "You can still take one rest day this week (besides Sunday)."
                else -> "No rest days left this week: train every day until Saturday to keep it."
            },
            style = GymFitType.meta, color = if (info.current > 0 && info.skipsLeft <= 0) c.accentText else c.inkMuted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, workouts: Set<LocalDate>, partial: Set<LocalDate>, onPick: (LocalDate) -> Unit) {
    val c = GymFit.colors
    Column {
        Row(Modifier.fillMaxWidth()) {
            WEEKDAYS.forEachIndexed { i, d ->
                Text(d, style = GymFitType.overline, color = if (i == 6) c.inkSubtle else c.inkMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                for (col in 0 until 7) {
                    val n = r * 7 + col - offset + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                        if (n in 1..month.lengthOfMonth()) {
                            val date = month.atDay(n)
                            DayCell(date, today, date in workouts, date in partial) { onPick(date) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, today: LocalDate, workout: Boolean, partial: Boolean, onClick: () -> Unit) {
    val c = GymFit.colors
    val future = date.isAfter(today)
    val sunday = date.dayOfWeek == DayOfWeek.SUNDAY
    val label = buildString {
        append(date.format(dayFormat()))
        when {
            workout -> append(", workout")
            partial -> append(", started")
            sunday -> append(", rest day")
        }
        if (date == today) append(", today")
    }
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .then(
                when {
                    workout -> Modifier.background(c.accent)
                    partial -> Modifier.border(2.dp, c.accent, CircleShape)
                    date == today -> Modifier.border(1.5.dp, c.ink, CircleShape)
                    else -> Modifier
                },
            )
            .clickable(enabled = !future, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = GymFitType.meta.copy(fontWeight = if (workout || date == today) FontWeight.Bold else FontWeight.Normal),
            color = when {
                workout -> c.onAccent
                future -> c.inkSubtle.copy(alpha = 0.5f)
                sunday -> c.inkSubtle
                else -> c.ink
            },
        )
    }
}

@Composable
private fun Legend() {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem("Workout", fill = c.accent)
        LegendItem("Started", ring = c.accent, ringWidth = 2.dp)
        LegendItem("Today", ring = c.ink, ringWidth = 1.5.dp)
        Text("Sun = rest", style = GymFitType.caption, color = c.inkSubtle)
    }
}

@Composable
private fun LegendItem(text: String, fill: Color = Color.Transparent, ring: Color = Color.Transparent, ringWidth: Dp = 0.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(fill).border(ringWidth, ring, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, style = GymFitType.caption, color = GymFit.colors.inkMuted)
    }
}

@Composable
private fun DaySheet(
    date: LocalDate, logs: List<DayLog>, isWorkout: Boolean, plan: Plan?,
    /** The other date in the same week a plan day was finished on. */
    doneElsewhere: (PlanDay) -> LocalDate?,
    onDay: (Plan, PlanDay, Boolean) -> Unit, onMark: (Boolean) -> Unit, onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    val manual = logs.any { it.manual }
    val choices = plan?.days.orEmpty().filter { it.exercises.isNotEmpty() }
    val otherLogs = logs.filterNot { l -> l.manual || (l.planId == plan?.id && choices.any { it.id == l.dayId }) }
    GfSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Overline(if (date.dayOfWeek == DayOfWeek.SUNDAY) "Rest day" else if (isWorkout) "Workout day" else "No workout")
            Text(date.format(dayFormat()), style = GymFitType.title, color = c.ink, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        Text(
            if (choices.isNotEmpty()) "Tick the workout you did on this day." else if (logs.isEmpty()) "Nothing logged on this day." else "Logged on this day:",
            style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            choices.forEach { day ->
                val l = logs.firstOrNull { it.planId == plan?.id && it.dayId == day.id }
                val done = l?.completed == true
                val other = doneElsewhere(day)
                WorkoutRow(
                    day.name, done,
                    note = when {
                        l != null -> "${l.done.size} of ${l.total} exercises done"
                        other != null -> "Done on ${weekday(other)}"
                        else -> if (day.exercises.size == 1) "1 exercise" else "${day.exercises.size} exercises"
                    },
                    modifier = Modifier.toggleable(done, role = Role.Checkbox) { on -> plan?.let { onDay(it, day, on) } },
                )
            }
            otherLogs.forEach { l -> WorkoutRow(l.dayName.ifBlank { "Workout" }, l.completed, "${l.done.size} of ${l.total} exercises done") }
            if (manual) {
                Hairline()
                Text("Marked as a workout on the calendar", style = GymFitType.body, color = c.ink, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
        Spacer(Modifier.size(8.dp))
        when {
            manual -> SecondaryButton("Remove workout mark", onClick = { onMark(false); onDismiss() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            !isWorkout -> SecondaryButton(if (choices.isEmpty()) "Mark as a workout day" else "I did another workout", onClick = { onMark(true); onDismiss() },
                icon = Icons.Filled.Check, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        }
    }
}

@Composable
private fun WorkoutRow(name: String, done: Boolean, note: String, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Hairline()
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (done) c.accent else Color.Transparent)
                .then(if (done) Modifier else Modifier.border(1.5.dp, c.borderControl, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, style = GymFitType.bodyStrong, color = c.ink)
            Text(note, style = GymFitType.caption, color = c.inkMuted)
        }
    }
}
