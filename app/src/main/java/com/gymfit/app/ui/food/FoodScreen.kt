package com.gymfit.app.ui.food

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.food.BodyProfile
import com.gymfit.app.data.food.Energy
import com.gymfit.app.data.food.EnergyDay
import com.gymfit.app.data.food.FoodEntry
import com.gymfit.app.data.food.FoodState
import com.gymfit.app.data.food.Nutrients
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.food.StepStatus
import com.gymfit.app.data.food.energy
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.data.settings.inputsFor
import com.gymfit.app.ui.AppNavigator
import com.gymfit.app.ui.components.BottomActionBar
import com.gymfit.app.ui.components.ConfirmDialog
import com.gymfit.app.ui.components.GfCard
import com.gymfit.app.ui.components.GfTopBar
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.IconAction
import com.gymfit.app.ui.components.ModelPickerSheet
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SegmentedTabs
import com.gymfit.app.ui.components.SettingsAction
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.longDate
import com.gymfit.app.ui.components.rememberCamera
import com.gymfit.app.ui.components.rememberToday
import com.gymfit.app.ui.components.weekday
import com.gymfit.app.ui.navigation.CoachRoute
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt


/** "1,250" */
internal fun grouped(n: Int): String = "%,d".format(Locale.getDefault(), n)

/** "today", "yesterday" or "on Friday" */
internal fun dayInText(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "today"
    today.minusDays(1) -> "yesterday"
    else -> "on ${longDate(date)}"
}

/** "0.4" */
private fun fatKg(kcal: Int): String = "%.1f".format(Locale.getDefault(), kcal / Energy.KCAL_PER_KG.toDouble())

private enum class AiNeed { CONNECT, PHOTO_MODEL }

enum class TrackSection(val title: String) { CARDIO("Cardio"), STEPS("Steps"), FOOD("Food & kcal") }

/** Daily tracker, sharing the selected day across all three tabs. */
@Composable
fun FoodScreen(nav: AppNavigator, requestedSection: Int, onHandled: () -> Unit) {
    val container = LocalAppContainer.current
    val c = GymFit.colors
    val vm: FoodViewModel = viewModel { FoodViewModel(container) }
    val saved by container.food.state.collectAsStateWithLifecycle(initialValue = null)
    val food = saved ?: FoodState()
    val steps by container.steps.history.collectAsStateWithLifecycle(initialValue = StepHistory())
    val stepStatus by container.steps.status.collectAsStateWithLifecycle()
    val log by container.log.state.collectAsStateWithLifecycle(initialValue = LogState())
    val plans by container.plans.state.collectAsStateWithLifecycle(initialValue = PlansState())
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val endpoint = settings?.activeEndpoint()
    val today = rememberToday()

    /** How many days before today is shown. */
    var back by rememberSaveable(today) { mutableIntStateOf(0) }
    val date = today.minusDays(back.toLong())
    var section by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedSection) {
        if (requestedSection >= 0) {
            section = requestedSection
            back = 0
            onHandled()
        }
    }
    var adding by remember { mutableStateOf(false) }
    var describing by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf(false) }
    var openEntry by remember { mutableStateOf<String?>(null) }
    var editEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var need by remember { mutableStateOf<AiNeed?>(null) }
    var pickingModel by remember { mutableStateOf(false) }

    // Steps keep moving while this screen is open.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                container.steps.refresh()
                delay(20_000)
            }
        }
    }

    fun withAi(photo: Boolean, action: () -> Unit) {
        val s = settings ?: return
        when {
            endpoint == null -> need = AiNeed.CONNECT
            photo && !s.inputsFor(endpoint).photos -> need = AiNeed.PHOTO_MODEL
            else -> action()
        }
    }
    fun save(entry: FoodEntry) { container.appScope.launch { container.food.save(entry) } }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) vm.scan(it, camera = false) }
    val openPhotos = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // Phones without a camera app can still choose a photo.
    val openCamera = rememberCamera(onPhoto = { vm.scan(it, camera = true) }, onError = openPhotos)

    val energy = food.energy(date, steps, log, plans.plans)
    val entries = food.on(date)
    val eaten = food.eaten(date)

    Column(Modifier.fillMaxSize().background(c.bg)) {
        GfTopBar(onBack = null, title = "Daily tracker") {
            IconAction(Icons.Outlined.Tune, "Body details and goal", onClick = { editingProfile = true })
            SettingsAction(nav::settings)
        }
        SegmentedTabs(TrackSection.entries.map { it.title }, section, { section = it },
            Modifier.padding(horizontal = 16.dp))
        DateRow(date, today, onMove = { back = (back - it).coerceIn(0, 365) })
        if (section == TrackSection.STEPS.ordinal) {
            if (saved != null) StepsDiary(food, steps, stepStatus, energy, date, today, onDay = { back = it })
        } else if (section == TrackSection.CARDIO.ordinal) {
            if (saved != null) ActivityDiary(food, steps, date, today,
                onProfile = { editingProfile = true }, onDay = { back = it })
        } else {
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (saved != null) item {
                    val profile = food.profile
                    if (energy != null && profile != null) EnergyCard(energy, profile, eaten, date == today)
                    else GfCard(Modifier.fillMaxWidth()) {
                        Text("Set your calorie target", style = GymFitType.title, color = c.ink)
                        Text(
                            "Add your height, weight and goal to see how much to eat, how much you burn, and your calorie deficit.",
                            style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                        )
                        PrimaryButton("Add my details", onClick = { editingProfile = true }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (entries.isNotEmpty()) item { NutrientsCard(eaten, food.profile) }
                item { Text("Eaten", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
                if (entries.isEmpty()) item {
                    Text("Nothing added yet. Scan your food to see its calories and what is good or bad in it.",
                        style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(horizontal = 4.dp))
                }
                items(entries, key = { it.id }) { entry -> EntryRow(entry) { openEntry = entry.id } }
                item { PastDays(food, steps, log, plans.plans, today) }
                item {
                    Text(
                        "Calories burned, steps and AI food results are estimates, not medical advice. Ask a doctor before dieting if you are pregnant or have a health condition.",
                        style = GymFitType.caption, color = c.inkSubtle, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            BottomActionBar {
                PrimaryButton("Scan food", onClick = { withAi(photo = true, openCamera) }, icon = Icons.Outlined.PhotoCamera, modifier = Modifier.weight(1f))
                IconAction(Icons.Filled.Add, "Add food another way", onClick = { adding = true })
            }
        }
    }

    if (adding) AddFoodSheet(
        recent = remember(food) { food.recent(5) },
        aiName = endpoint?.shortLabel,
        onPhotos = { adding = false; withAi(photo = true, openPhotos) },
        onDescribe = { adding = false; withAi(photo = false) { describing = true } },
        onType = { adding = false; typing = true },
        onRecent = { adding = false; save(FoodEntry(date.toString(), it)) },
        onDismiss = { adding = false },
    )
    if (describing) DescribeDialog(
        "What did you eat?", "For example: 2 roti, a bowl of chicken karahi and a glass of lassi", "Get calories",
        onConfirm = vm::describe, onDismiss = { describing = false },
    )
    if (typing) FoodNumbersDialog(null, onSave = { save(FoodEntry(date.toString(), it)) }, onDismiss = { typing = false })
    editEntry?.let { entry -> FoodNumbersDialog(entry.food, onSave = { save(entry.copy(food = it)) }, onDismiss = { editEntry = null }) }
    if (editingProfile) ProfileDialog(food.profile, today, onSave = { container.appScope.launch { container.food.setProfile(it) } },
        onDismiss = { editingProfile = false })
    vm.draft?.let { DraftSheet(it, vm, if (date == today) "Add to today" else "Add to ${weekday(date)}", endpoint?.shortLabel, onAdd = { vm.add(date) }) }
    entries.firstOrNull { it.id == openEntry }?.let { entry ->
        EntrySheet(
            entry,
            onPortion = { save(entry.copy(portion = it)) },
            onEdit = { openEntry = null; editEntry = entry },
            onDelete = { openEntry = null; container.appScope.launch { container.food.delete(entry.id) } },
            onDismiss = { openEntry = null },
        )
    }
    when (need) {
        null -> Unit
        AiNeed.CONNECT -> ConfirmDialog(
            "Connect AI first", "The AI you connect in AI Coach works out what is in your food. Free AI works too. You can still type calories in yourself.",
            "Open AI Coach", onConfirm = { nav.tab(CoachRoute) }, onDismiss = { need = null }, destructive = false,
        )
        AiNeed.PHOTO_MODEL -> ConfirmDialog(
            "This AI model can’t see photos", "Choose a model marked Photos, or describe your food in words.",
            "Choose a model", onConfirm = { pickingModel = true }, onDismiss = { need = null }, destructive = false,
        )
    }
    if (pickingModel) ModelPickerSheet(settings?.configuredEndpoints().orEmpty(), onDismiss = { pickingModel = false },
        onConnectAnother = { nav.settings() })
}

@Composable
private fun DateRow(date: LocalDate, today: LocalDate, onMove: (Int) -> Unit) {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day",
            enabled = date > today.minusDays(365), onClick = { onMove(-1) })
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (date) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> longDate(date)
                },
                style = GymFitType.titleSm, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false),
            )
            if (date != today) IconAction(Icons.Outlined.Today, "Go to today", tint = c.accentText, onClick = {
                onMove((today.toEpochDay() - date.toEpochDay()).toInt())
            })
        }
        IconAction(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day", onClick = { onMove(1) },
            enabled = date != today, tint = if (date != today) c.ink else c.hairline)
    }
}

@Composable
internal fun Bar(part: Float, modifier: Modifier = Modifier, color: Color = GymFit.colors.accent) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(GymFit.colors.surfaceRaised)) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(6.dp).background(color, CircleShape))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier, color: Color = GymFit.colors.ink) {
    Column(modifier) {
        Text(value, style = GymFitType.stat, color = color, maxLines = 1)
        Text(label, style = GymFitType.meta, color = GymFit.colors.inkMuted)
    }
}

@Composable
private fun EnergyCard(day: EnergyDay, profile: BodyProfile, eaten: Nutrients, isToday: Boolean) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth()) {
        Text(grouped(abs(day.left)), style = GymFitType.display, color = if (day.left < 0) c.danger else c.ink)
        Text(if (day.left < 0) "kcal over your target of ${grouped(day.target)}" else "kcal left of ${grouped(day.target)}",
            style = GymFitType.body, color = c.inkMuted)
        Bar(day.eaten.toFloat() / day.target, Modifier.padding(vertical = 14.dp), if (day.left < 0) c.danger else c.accent)
        Row(Modifier.fillMaxWidth()) {
            Stat("Eaten", grouped(day.eaten), Modifier.weight(1f))
            Stat("Burned", grouped(day.burned), Modifier.weight(1f))
            Stat(if (day.deficit < 0) "Surplus" else "Deficit", grouped(abs(day.deficit)), Modifier.weight(1f),
                if (day.deficit < 0 && profile.goal.deficit > 0) c.danger else c.accentText)
        }
        if (isToday) Text(Energy.advice(day), style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 12.dp))
        if (eaten.kcal == 0.0 && isToday) Text("The deficit shrinks as you add what you eat.", style = GymFitType.caption, color = c.inkMuted)
        Hairline(Modifier.padding(vertical = 12.dp))
        Text("Estimated calories burned", style = GymFitType.bodyStrong, color = c.ink)
        @Composable fun source(label: String, amount: Int) {
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.weight(1f))
                Text("${grouped(amount)} kcal", style = GymFitType.meta, color = c.ink)
            }
        }
        source("Daily living", day.everyday)
        source("Extra steps", day.steps)
        source("Strength training", day.workout)
        source("Cardio", day.cardio)
    }
}

@Composable
private fun NutrientsCard(n: Nutrients, profile: BodyProfile?) {
    val c = GymFit.colors
    GfCard(Modifier.fillMaxWidth()) {
        val target = profile?.proteinTarget
        Row {
            Text("Protein", style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
            Text(if (target != null) "${n.protein.roundToInt()} of $target g" else "${n.protein.roundToInt()} g", style = GymFitType.body, color = c.inkMuted)
        }
        if (target != null) Bar((n.protein / target).toFloat(), Modifier.padding(top = 8.dp))
        NutrientLines(n, Modifier.padding(top = 10.dp), withProtein = false)
    }
}

@Composable
internal fun StepsCard(history: StepHistory, date: LocalDate, today: LocalDate, status: StepStatus, energy: EnergyDay?, goal: Int) {
    val steps = history.on(date)
    val isToday = date == today
    val stopped = isToday && history.stopped && status == StepStatus.COUNTING
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val c = GymFit.colors
    var denied by rememberSaveable { mutableStateOf(false) }
    var editing by remember(date) { mutableStateOf(false) }
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    var resetting by remember(date) { mutableStateOf(false) }
    fun change(steps: Int?) { container.appScope.launch { container.steps.change(date, steps) } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        container.appScope.launch { container.steps.refresh() }
    }
    GfCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, tint = c.accentText, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Stat(if (stopped) "steps paused" else "steps", grouped(steps), Modifier.weight(1f))
            com.gymfit.app.ui.components.TextAction("Goal ${grouped(goal)}", onClick = { goalOpen = true })
        }
        Bar(steps.toFloat() / goal, Modifier.padding(top = 6.dp))
        val progress = when {
            steps >= goal -> "Goal reached"
            isToday -> "${grouped(goal - steps)} steps to go"
            else -> "${grouped(goal - steps)} steps short of goal"
        }
        Text(progress + (energy?.let { " · ${grouped(it.steps)} extra kcal" } ?: ""),
            style = GymFitType.meta, color = if (steps >= goal) c.accentText else c.ink, modifier = Modifier.padding(top = 8.dp))
        val note = when {
            stopped -> "Counting is stopped. Steps you walk now are left out until you press Start."
            status == StepStatus.COUNTING || !isToday -> "The first 3,000 steps are part of your daily baseline."
            status == StepStatus.NEEDS_PERMISSION -> if (denied) "Allow “Physical activity” for GymFit in Android settings to count your steps."
                else "Keep counting steps when GymFit is closed."
            status == StepStatus.NEEDS_PLAY_UPDATE -> "Update Google Play services to count your steps."
            status == StepStatus.UNAVAILABLE -> "This phone can’t count steps for GymFit. It needs Google Play services and a step sensor. You can type your steps in with Edit."
            else -> "Checking the step counter…"
        }
        Text(note, style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(top = 8.dp))
        if (isToday && status == StepStatus.NEEDS_PERMISSION) {
            SecondaryButton(if (denied) "Open Android settings" else "Turn on step counter", onClick = {
                if (denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                else permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        if (isToday && status == StepStatus.NEEDS_PLAY_UPDATE) {
            SecondaryButton("Update", onClick = { uri.openUri("https://play.google.com/store/apps/details?id=com.google.android.gms") },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Keeps each text whole: with large letters the buttons take a second line.
            val button = Modifier.weight(1f).width(IntrinsicSize.Max)
            if (isToday && status == StepStatus.COUNTING) {
                SecondaryButton(if (stopped) "Start" else "Stop", tonal = stopped,
                    onClick = { container.appScope.launch { container.steps.setStopped(!stopped) } }, modifier = button)
            }
            SecondaryButton("Reset", onClick = { resetting = true }, enabled = steps > 0, modifier = button)
            SecondaryButton("Edit", onClick = { editing = true }, modifier = button)
        }
    }
    if (goalOpen) StepGoalDialog(goal, onSave = { container.appScope.launch { container.food.setStepGoal(it) } },
        onDismiss = { goalOpen = false })
    if (editing) StepsDialog(history, date, today, counting = status == StepStatus.COUNTING && !history.stopped, onSave = ::change, onDismiss = { editing = false })
    if (resetting) ConfirmDialog(
        when (date) {
            today -> "Reset today’s steps to 0?"
            today.minusDays(1) -> "Reset yesterday’s steps to 0?"
            else -> "Reset the steps ${dayInText(date, today)} to 0?"
        },
        listOfNotNull(
            if (isToday && status == StepStatus.COUNTING && !stopped) "Counting goes on from 0." else "The calories from these steps are taken off too.",
            if (history.counted(date) > 0) "You can get the phone’s count back under Edit." else null,
        ).joinToString(" "),
        "Reset", onConfirm = { change(0) }, onDismiss = { resetting = false },
    )
}

@Composable
private fun EntryRow(entry: FoodEntry, onClick: () -> Unit) {
    val c = GymFit.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(entry.food.name, style = GymFitType.bodyStrong, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val note = listOfNotNull("${entry.total.protein.roundToInt()} g protein", entry.food.verdict?.label).joinToString(" · ")
            Text(note, style = GymFitType.meta, color = c.inkMuted)
        }
        Text("${grouped(entry.total.kcal.roundToInt())} kcal", style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(start = 12.dp))
    }
}

/** The deficit of each of the last 7 finished days that has food in the diary. */
@Composable
private fun PastDays(food: FoodState, steps: StepHistory, log: LogState, plans: List<Plan>, today: LocalDate) {
    val c = GymFit.colors
    val days = (1L..7L).map { today.minusDays(it) }.filter { food.on(it).isNotEmpty() }
        .mapNotNull { d -> food.energy(d, steps, log, plans)?.let { d to it } }
    if (days.isEmpty()) return
    GfCard(Modifier.fillMaxWidth()) {
        Text("Last 7 days", style = GymFitType.title, color = c.ink)
        days.forEach { (date, day) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(weekday(date), style = GymFitType.body, color = c.ink, modifier = Modifier.weight(1f))
                Text("${grouped(day.eaten)} eaten", style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.padding(end = 12.dp))
                Text("${grouped(abs(day.deficit))} ${if (day.deficit < 0) "over" else "deficit"}", style = GymFitType.bodyStrong,
                    color = if (day.deficit < 0) c.ink else c.accentText)
            }
            Hairline()
        }
        val total = days.sumOf { it.second.deficit }
        Text("Total ${if (total < 0) "surplus" else "deficit"}: ${grouped(abs(total))} kcal, about ${fatKg(abs(total))} kg of body fat.",
            style = GymFitType.body, color = c.ink, modifier = Modifier.padding(top = 12.dp))
    }
}
