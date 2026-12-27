package com.gymfit.app.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.food.*
import com.gymfit.app.ui.components.*
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.time.LocalDate
import kotlinx.coroutines.launch

private val jumpRopeIcon by lazy {
    ImageVector.Builder("Jump rope", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) {
            moveTo(4f, 11f)
            curveTo(-1f, 26f, 25f, 26f, 20f, 11f)
            moveTo(3f, 9f)
            lineTo(5f, 12f)
            moveTo(21f, 9f)
            lineTo(19f, 12f)
            moveTo(5f, 11f)
            lineTo(9f, 8f)
            lineTo(15f, 8f)
            lineTo(19f, 11f)
            moveTo(12f, 8f)
            lineTo(12f, 13f)
            lineTo(9f, 17f)
            moveTo(12f, 13f)
            lineTo(15f, 17f)
        }
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 4f, strokeLineCap = StrokeCap.Round) {
            moveTo(12f, 3.5f)
            lineTo(12f, 3.6f)
        }
    }.build()
}

private val CardioType.icon: ImageVector get() = when (this) {
    CardioType.JUMP_ROPE -> jumpRopeIcon
    CardioType.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
    CardioType.RUN -> Icons.AutoMirrored.Filled.DirectionsRun
    CardioType.CYCLE -> Icons.AutoMirrored.Outlined.DirectionsBike
    CardioType.SWIM -> Icons.Outlined.Pool
    CardioType.ROW -> Icons.Outlined.Rowing
    CardioType.ELLIPTICAL -> Icons.AutoMirrored.Outlined.DirectionsBike
    CardioType.STAIRS -> Icons.Outlined.Stairs
    CardioType.DANCE -> Icons.Outlined.MusicNote
    CardioType.BOXING -> Icons.Outlined.SportsMma
    CardioType.SOCCER -> Icons.Outlined.SportsSoccer
    CardioType.BASKETBALL -> Icons.Outlined.SportsBasketball
    CardioType.BADMINTON -> Icons.Outlined.SportsTennis
    CardioType.OTHER -> Icons.Outlined.AddCircleOutline
}

@Composable
internal fun ColumnScope.ActivityDiary(
    food: FoodState, steps: StepHistory,
    date: LocalDate, today: LocalDate, onProfile: () -> Unit, onDay: (Int) -> Unit,
) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val sessions = food.cardioOn(date)
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var picker by rememberSaveable(date) { mutableStateOf(false) }
    var type by rememberSaveable(date) { mutableStateOf<CardioType?>(null) }
    var editId by rememberSaveable(date) { mutableStateOf<String?>(null) }
    val editing = sessions.find { it.id == editId }
    fun close() {
        type = null
        editId = null
        picker = false
    }
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CardioSummary(food, date, today, sessions, onDay) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(CardioType.JUMP_ROPE, CardioType.RUN, CardioType.CYCLE, null).forEach { activity ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.surface)
                            .clickable(role = Role.Button) {
                                if (activity == null) picker = true else type = activity
                            }.padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(activity?.icon ?: Icons.Filled.Add, null, tint = c.accentText, modifier = Modifier.size(24.dp))
                        Text(activity?.label ?: "More", color = c.ink, style = GymFitType.caption, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (sessions.isNotEmpty()) {
            item { Overline("Cardio log", Modifier.padding(start = 4.dp, top = 6.dp)) }
            items(sessions.asReversed(), key = { it.id }) { session ->
                GfCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp), onClick = {
                    editId = session.id
                    type = session.type
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(session.type.icon, null, tint = c.accentText)
                        Column(Modifier.weight(1f)) {
                            Text(session.label, style = GymFitType.bodyStrong, color = c.ink)
                            Text(listOfNotNull("${session.minutes} min",
                                session.jumps?.let { "${grouped(it)} jumps" },
                                session.type.paces.getOrNull(session.pace)?.label?.takeIf { session.type.paces.size > 1 }
                            ).joinToString(" · "), style = GymFitType.meta, color = c.inkMuted)
                        }
                        session.calories(food.profile)?.let { Text("${grouped(it)} kcal", style = GymFitType.bodyStrong, color = c.ink) }
                        Icon(Icons.Outlined.Edit, "Edit activity", tint = c.inkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (food.profile == null) item {
            GfCard(Modifier.fillMaxWidth(), onClick = onProfile) {
                Text("Personalize calorie estimates", style = GymFitType.titleSm, color = c.ink)
                Text("Add your body details to see calorie estimates for your steps and activities.",
                    style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp))
                TextAction("Add my details", onClick = onProfile)
            }
        }
        item {
            Text("Cardio calories are estimates above rest. Log active time only and leave out lifting sessions already recorded in your plan.",
                style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
    BottomActionBar {
        PrimaryButton("Log activity", onClick = { picker = true }, icon = Icons.Filled.Add, modifier = Modifier.weight(1f))
    }

    type?.let { selected ->
        if (editId == null || editing != null) {
            ActivityEditor(selected, editing, date, today, food.profile,
                usedMinutes = sessions.filterNot { it.id == editId }.sumOf { it.minutes },
                steps = steps.on(date), onChoose = { picker = true }, onDismiss = ::close,
                onSave = { entry ->
                    container.appScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                        if (!container.food.saveCardio(entry, editing)) {
                            android.widget.Toast.makeText(context, "The diary changed. Review this day and try again.",
                                android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                    close()
                },
                onDelete = { editing?.let { container.appScope.launch { container.food.deleteCardio(it.id) } }; close() })
        } else LaunchedEffect(editId) { close() }
    }
    if (picker) ActivityPicker(onPick = { type = it; picker = false }, onDismiss = { picker = false })
}

@Composable
internal fun ColumnScope.StepsDiary(
    food: FoodState, steps: StepHistory, status: StepStatus, energy: EnergyDay?,
    date: LocalDate, today: LocalDate, onDay: (Int) -> Unit,
) {
    val c = GymFit.colors
    val days = week(date, today) { steps.on(it) }
    val reached = days.count { it.second >= food.stepGoal }
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { StepsCard(steps, date, today, status, energy, food.stepGoal) }
        item {
            GfCard(Modifier.fillMaxWidth()) {
                Overline(if (days.last().first == today) "Last 7 days" else "7-day total", color = c.accentText)
                Text("${grouped(days.sumOf { it.second })} steps", style = GymFitType.title, color = c.ink,
                    modifier = Modifier.padding(top = 6.dp))
                Text("Daily goal reached on $reached of 7 days", style = GymFitType.meta, color = c.inkMuted)
                WeekChart(days, date, today, "steps", onDay)
            }
        }
    }
}

private fun week(date: LocalDate, today: LocalDate, value: (LocalDate) -> Int): List<Pair<LocalDate, Int>> {
    val offset = ((today.toEpochDay() - date.toEpochDay()) / 7 * 7).coerceAtMost(359)
    return (6 downTo 0).map { today.minusDays(offset + it) }.map { it to value(it) }
}

@Composable
private fun CardioSummary(
    food: FoodState, date: LocalDate, today: LocalDate, sessions: List<CardioEntry>, onDay: (Int) -> Unit,
) {
    val c = GymFit.colors
    val minutes = sessions.sumOf { it.minutes }
    val kcal = sessions.mapNotNull { it.calories(food.profile) }
    val days = remember(food.cardio, date, today) {
        val totals = food.cardio.groupingBy { it.date }.fold(0) { sum, e -> sum + e.minutes }
        week(date, today) { totals[it.toString()] ?: 0 }
    }
    val period = if (days.last().first == today) "last 7 days" else "7 days"
    GfCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline("Cardio", Modifier.weight(1f), color = c.accentText)
            Text("${days.sumOf { it.second }} min · $period", style = GymFitType.meta, color = c.inkMuted)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$minutes min", style = GymFitType.display, color = c.ink)
            if (kcal.isNotEmpty() && kcal.size == sessions.size)
                Text("${grouped(kcal.sum())} kcal", style = GymFitType.bodyStrong, color = c.accentText)
        }
        WeekChart(days, date, today, "minutes of cardio", onDay)
    }
}

@Composable
private fun WeekChart(
    days: List<Pair<LocalDate, Int>>, date: LocalDate, today: LocalDate, unit: String, onDay: (Int) -> Unit,
) {
    val c = GymFit.colors
    val peak = days.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        days.forEach { (d, amount) ->
            val active = d == date
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                .then(if (active) Modifier.background(c.accent.copy(alpha = .10f)) else Modifier)
                .clickable(role = Role.Button) { onDay((today.toEpochDay() - d.toEpochDay()).toInt()) }
                .semantics(mergeDescendants = true) {
                    selected = active
                    contentDescription = "${longDate(d)}, $amount $unit"
                }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(38.dp).width(16.dp).clip(CircleShape).background(c.surfaceRaised),
                    contentAlignment = Alignment.BottomCenter) {
                    if (amount > 0) Box(Modifier.fillMaxWidth().fillMaxHeight((amount.toFloat() / peak).coerceAtLeast(.12f))
                        .clip(CircleShape).background(if (active) c.accent else c.accent.copy(alpha = .55f)))
                }
                Text(weekday(d, short = true), color = if (active) c.accentText else c.inkMuted,
                    style = GymFitType.caption, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun ActivityPicker(onPick: (CardioType) -> Unit, onDismiss: () -> Unit) {
    val c = GymFit.colors
    GfSheet(onDismiss) {
        Text("Choose an activity", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(horizontal = 20.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(CardioType.entries) { type ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surfaceRaised)
                    .clickable(role = Role.Button) { onPick(type) }.heightIn(min = 62.dp).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(type.icon, null, tint = c.accentText)
                    Text(type.label, style = GymFitType.body, color = c.ink, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ActivityEditor(
    type: CardioType, entry: CardioEntry?, date: LocalDate, today: LocalDate, profile: BodyProfile?,
    usedMinutes: Int, steps: Int, onChoose: () -> Unit, onDismiss: () -> Unit,
    onSave: (CardioEntry) -> Unit, onDelete: () -> Unit,
) {
    val c = GymFit.colors
    val original = entry?.takeIf { it.type == type }
    var duration by rememberSaveable { mutableStateOf(entry?.minutes?.toString().orEmpty()) }
    var selectedPace by rememberSaveable(type) { mutableIntStateOf(original?.pace ?: type.defaultPace) }
    var jumps by rememberSaveable(type) { mutableStateOf(original?.jumps?.toString().orEmpty()) }
    var custom by rememberSaveable(type) { mutableStateOf(original?.name.orEmpty()) }
    var kcal by rememberSaveable(type) { mutableStateOf(original?.activeKcal?.toString().orEmpty()) }
    var overlap by rememberSaveable(type) { mutableStateOf(original?.includedSteps?.takeIf { it > 0 }?.toString().orEmpty()) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val minutes = duration.toIntOrNull() ?: 0
    val count = jumps.toIntOrNull()
    val validTime = minutes in 1..(1440 - usedMinutes)
    val isRope = type == CardioType.JUMP_ROPE
    val other = type == CardioType.OTHER
    val measured = isRope && validTime && count != null && count > 0
    val pace = if (measured) ropePace(count, minutes) else selectedPace
    val estimate = type.calories(profile?.weightKg, minutes, pace)
    val manual = kcal.toIntOrNull()
    val valid = validTime && (!other || custom.isNotBlank()) &&
        (jumps.isBlank() || count != null && count > 0) && (kcal.isEmpty() || manual != null && manual > 0)
    GfSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (entry == null) "Log activity" else "Edit activity", style = GymFitType.title, color = c.ink)
                    Text(dayInText(date, today).replaceFirstChar { it.uppercase() }, style = GymFitType.meta, color = c.inkMuted)
                }
                if (entry != null) IconAction(Icons.Outlined.Delete, "Delete activity", tint = c.danger, onClick = { deleting = true })
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surfaceRaised)
                .clickable(role = Role.Button, onClick = onChoose).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(type.icon, null, tint = c.accentText)
                Text(type.label, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
                Text("Change", style = GymFitType.meta, color = c.accentText)
            }
            if (other) OutlinedTextField(custom, { custom = it.take(60) }, label = { Text("Activity name") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField("Active minutes", duration, 4, Modifier.weight(1f), error = duration.isNotEmpty() && !validTime) { duration = it }
                if (isRope) NumberField("Jumps (optional)", jumps, 6, Modifier.weight(1f), error = count == 0) { jumps = it }
            }
            if (duration.isNotEmpty() && !validTime)
                Text("Enter at least one minute and keep the day’s total within 24 hours.", style = GymFitType.meta, color = c.danger)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 10, 20, 30).forEach { preset ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (minutes == preset) c.accent else c.surfaceRaised)
                        .clickable(role = Role.Button) { duration = preset.toString() }.heightIn(min = 44.dp),
                        contentAlignment = Alignment.Center) {
                        Text("$preset min", style = GymFitType.meta, color = if (minutes == preset) c.onAccent else c.ink)
                    }
                }
            }
            if (measured) {
                Text("%.1f jumps/min · %s pace".format(count.toDouble() / minutes, type.paces[pace].label),
                    style = GymFitType.bodyStrong, color = c.accentText)
            } else if (type.paces.size > 1) {
                SegmentedTabs(type.paces.map { it.label }, pace, { selectedPace = it })
            }
            if (isRope && !measured) {
                val range = when (pace) {
                    0 -> "Slow is under 100 jumps/min."
                    1 -> "Moderate is 100–120 jumps/min."
                    else -> "Fast is over 120 jumps/min."
                }
                Text(range, style = GymFitType.meta, color = c.inkMuted)
            }
            if (other || profile == null || original?.activeKcal != null) {
                NumberField("Active kcal (optional)", kcal, 5, Modifier.fillMaxWidth(), error = manual == 0) { kcal = it }
            }
            if (steps > 0 || overlap.isNotEmpty()) {
                NumberField("Steps already counted (optional)", overlap, 6, Modifier.fillMaxWidth()) { overlap = it }
                Text("If your ${grouped(steps)} steps include this activity, enter how many. Only the calorie estimate changes.",
                    style = GymFitType.meta, color = c.inkMuted)
            }
            val total = manual ?: estimate
            if (total != null && validTime) {
                Text((if (manual == null) "Estimated " else "") + "${grouped(total)} active kcal", style = GymFitType.titleSm, color = c.accentText)
            } else if (!other && profile == null) {
                Text("Add your body details in Track for automatic calorie estimates.", style = GymFitType.meta, color = c.inkMuted)
            }
            PrimaryButton(if (entry == null) "Save activity" else "Save changes", enabled = valid, modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val value = CardioEntry(date.toString(), type, minutes, pace, count, custom.trim(), manual, overlap.toIntOrNull() ?: 0)
                    onSave(if (entry == null) value else value.copy(id = entry.id))
                })
        }
    }
    if (deleting) ConfirmDialog("Delete ${entry?.label}?", "This removes the activity and its calories from this day.",
        "Delete", onConfirm = onDelete, onDismiss = { deleting = false })
}
