@file:OptIn(ExperimentalLayoutApi::class)

package com.gymfit.app.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.gymfit.app.data.food.BodyProfile
import com.gymfit.app.data.food.CalorieGoal
import com.gymfit.app.data.food.Food
import com.gymfit.app.data.food.FoodEntry
import com.gymfit.app.data.food.FoodVerdict
import com.gymfit.app.data.food.Nutrients
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.ui.coach.StoredChatBitmap
import com.gymfit.app.ui.components.GfChip
import com.gymfit.app.ui.components.GfSheet
import com.gymfit.app.ui.components.Hairline
import com.gymfit.app.ui.components.Overline
import com.gymfit.app.ui.components.PrimaryButton
import com.gymfit.app.ui.components.SecondaryButton
import com.gymfit.app.ui.components.TextAction
import com.gymfit.app.ui.components.gfTextFieldColors
import com.gymfit.app.ui.plans.SheetRow
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.time.LocalDate
import kotlin.math.roundToInt

private val PORTIONS = listOf(0.5 to "½", 1.0 to "1", 1.5 to "1½", 2.0 to "2", 3.0 to "3")

/** [actions] stay in view under the scrolling [content]. */
@Composable
private fun ScrollingSheet(onDismiss: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    GfSheet(onDismiss) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
        actions()
    }
}

@Composable
internal fun AddFoodSheet(
    recent: List<Food>, aiName: String?, onPhotos: () -> Unit, onDescribe: () -> Unit, onType: () -> Unit,
    onRecent: (Food) -> Unit, onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    ScrollingSheet(onDismiss) {
        Text("Add food", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
        SheetRow(Icons.Outlined.PhotoLibrary, "Choose a photo", onClick = onPhotos)
        SheetRow(Icons.Outlined.EditNote, "Describe it in words", onClick = onDescribe)
        SheetRow(Icons.Outlined.Keyboard, "Type the calories myself", onClick = onType)
        if (recent.isNotEmpty()) {
            Hairline()
            Overline("Eaten before", Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
            recent.forEach { SheetRow(Icons.Outlined.History, "${it.name} · ${it.nutrients.kcal.roundToInt()} kcal") { onRecent(it) } }
        }
        AiNote(aiName)
    }
}

/** Says where a photo or description goes. */
@Composable
private fun AiNote(aiName: String?) {
    if (aiName != null) Text(
        "Photos and descriptions go to $aiName, with your goal and today’s totals, but not your diary.",
        style = GymFitType.caption, color = GymFit.colors.inkMuted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/** The AI's answer about a photo or description, before it is added to the diary. */
@Composable
internal fun DraftSheet(draft: FoodDraft, vm: FoodViewModel, addLabel: String, aiName: String?, onAdd: () -> Unit) {
    val c = GymFit.colors
    var correcting by remember { mutableStateOf(false) }
    ScrollingSheet(vm::dismiss, actions = {
        if (draft.food != null && !draft.analysing && draft.error == null) Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(addLabel, onClick = onAdd, icon = Icons.Filled.Check, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            TextAction("Something wrong? Correct the AI", onClick = { correcting = true })
        }
    }) {
        draft.photo?.let {
            StoredChatBitmap(it, Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(180.dp).clip(RoundedCornerShape(16.dp)))
        }
        val food = draft.food
        when {
            draft.analysing -> Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
                Text("Working out what is in your food…", style = GymFitType.body, color = c.ink)
            }
            draft.error != null -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(draft.error, style = GymFitType.body, color = c.danger)
                if (draft.photo != null || draft.description.isNotBlank()) {
                    PrimaryButton("Try again", onClick = { vm.retry() }, modifier = Modifier.fillMaxWidth())
                }
            }
            food != null -> FoodDetails(food, draft.portion, vm::setPortion)
        }
        AiNote(aiName)
    }
    if (correcting) DescribeDialog(
        "What should the AI know?", "For example: it is brown rice, cooked without oil, and I ate half", "Check again",
        onConfirm = vm::retry, onDismiss = { correcting = false },
    )
}

/** Food in the diary: change the portion or numbers, or delete it. */
@Composable
internal fun EntrySheet(entry: FoodEntry, onPortion: (Double) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ScrollingSheet(onDismiss) {
        FoodDetails(entry.food, entry.portion, onPortion)
        SheetRow(Icons.Outlined.Edit, "Change the name or numbers", onClick = onEdit)
        SheetRow(Icons.Outlined.Delete, "Delete", danger = true, onClick = onDelete)
    }
}

@Composable
private fun FoodDetails(food: Food, portion: Double, onPortion: (Double) -> Unit) {
    val c = GymFit.colors
    val total = food.nutrients * portion
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)) {
        food.verdict?.let {
            Overline(it.label, color = when (it) { FoodVerdict.GOOD -> c.accentText; FoodVerdict.OKAY -> c.inkMuted; FoodVerdict.LIMIT -> c.danger })
        }
        Text(food.name, style = GymFitType.title, color = c.ink)
        Text("${grouped(total.kcal.roundToInt())} kcal", style = GymFitType.heading, color = c.ink, modifier = Modifier.padding(top = 4.dp))
        if (food.summary.isNotBlank()) Text(food.summary, style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp))
        Points("Good for you", food.good, Icons.Filled.Check, c.accentText)
        Points("Watch out for", food.bad, Icons.Filled.PriorityHigh, c.danger)
        Text("How much did you eat?", style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PORTIONS.forEach { (n, label) -> GfChip(label, selected = portion == n, onClick = { onPortion(n) }) }
        }
        Text("What it contains", style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 16.dp))
        NutrientLines(total, Modifier.padding(top = 4.dp))
        food.parts.forEach { p ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(if (p.amount.isBlank()) p.name else "${p.name}, ${p.amount}", style = GymFitType.body, color = c.ink, modifier = Modifier.weight(1f))
                Text("${(p.kcal * portion).roundToInt()} kcal", style = GymFitType.body, color = c.inkMuted, modifier = Modifier.padding(start = 12.dp))
            }
        }
        if (food.verdict != null) Text(
            "An AI estimate: hidden oil, sugar and portion size can change it a lot. Don’t rely on it for allergies.",
            style = GymFitType.caption, color = c.inkSubtle, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun Points(title: String, points: List<String>, icon: ImageVector, tint: Color) {
    if (points.isEmpty()) return
    val c = GymFit.colors
    Text(title, style = GymFitType.bodyStrong, color = c.ink, modifier = Modifier.padding(top = 16.dp))
    points.forEach {
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(it, style = GymFitType.body, color = c.ink)
        }
    }
}

@Composable
internal fun NutrientLines(n: Nutrients, modifier: Modifier = Modifier, withProtein: Boolean = true) {
    val c = GymFit.colors
    val lines = listOfNotNull(
        if (withProtein) "Protein" to "${n.protein.roundToInt()} g" else null,
        "Carbs" to "${n.carbs.roundToInt()} g",
        "of which sugar" to "${n.sugar.roundToInt()} g",
        "Fat" to "${n.fat.roundToInt()} g",
        "of which saturated" to "${n.saturatedFat.roundToInt()} g",
        "Fibre" to "${n.fiber.roundToInt()} g",
        // Food labels list salt, which is 2.5 times the sodium.
        "Salt" to "%.1f g".format(n.sodiumMg * 2.5 / 1000),
    )
    Column(modifier) {
        lines.forEach { (name, amount) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                val part = name.startsWith("of which")
                Text(name, style = if (part) GymFitType.meta else GymFitType.body, color = if (part) c.inkMuted else c.ink,
                    modifier = Modifier.padding(start = if (part) 12.dp else 0.dp).weight(1f))
                Text(amount, style = GymFitType.body, color = c.inkMuted)
            }
        }
    }
}

// ---------------------------------------------------------------- dialogs

@Composable
internal fun DescribeDialog(title: String, hint: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    FormDialog(title, confirm, ok = text.isNotBlank(), onConfirm = { onConfirm(text.trim()) }, onDismiss) {
        OutlinedTextField(text, { text = it.take(500) }, placeholder = { Text(hint) }, minLines = 3, maxLines = 6,
            modifier = Modifier.fillMaxWidth(), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp))
    }
}

/** Name and main numbers of a food, typed in by hand or corrected. */
@Composable
internal fun FoodNumbersDialog(food: Food?, onSave: (Food) -> Unit, onDismiss: () -> Unit) {
    fun shown(n: Double?) = n?.roundToInt()?.toString().orEmpty()
    val old = food?.nutrients
    var name by remember { mutableStateOf(food?.name.orEmpty()) }
    var kcal by remember { mutableStateOf(shown(old?.kcal)) }
    var protein by remember { mutableStateOf(shown(old?.protein)) }
    var carbs by remember { mutableStateOf(shown(old?.carbs)) }
    var fat by remember { mutableStateOf(shown(old?.fat)) }
    val calories = kcal.toIntOrNull()
    FormDialog(if (food == null) "Add food" else "Change food", "Save", ok = name.isNotBlank() && calories != null, onConfirm = {
        fun number(s: String) = s.toDoubleOrNull() ?: 0.0
        val n = (old ?: Nutrients()).copy(kcal = number(kcal), protein = number(protein), carbs = number(carbs), fat = number(fat))
        // The list of parts no longer adds up once the calories are changed.
        val parts = food?.parts.orEmpty().takeIf { shown(old?.kcal) == kcal }.orEmpty()
        onSave((food ?: Food(name, n)).copy(name = name.trim(), nutrients = n, parts = parts))
    }, onDismiss) {
        OutlinedTextField(name, { name = it.take(80) }, label = { Text("Food") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp))
        NumberField("Calories (kcal)", kcal, 5, Modifier.fillMaxWidth()) { kcal = it }
        Text("Per 1 portion. The grams are optional.", style = GymFitType.caption, color = GymFit.colors.inkMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Protein", protein, 4, Modifier.weight(1f)) { protein = it }
            NumberField("Carbs", carbs, 4, Modifier.weight(1f)) { carbs = it }
            NumberField("Fat", fat, 4, Modifier.weight(1f)) { fat = it }
        }
    }
}

@Composable
internal fun ProfileDialog(profile: BodyProfile?, today: LocalDate, onSave: (BodyProfile) -> Unit, onDismiss: () -> Unit) {
    val c = GymFit.colors
    var male by remember { mutableStateOf(profile?.male) }
    var age by remember { mutableStateOf(profile?.age(today)?.toString().orEmpty()) }
    var height by remember { mutableStateOf(profile?.heightCm?.toString().orEmpty()) }
    var weight by remember { mutableStateOf(profile?.weightKg?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty()) }
    var goal by remember { mutableStateOf(profile?.goal ?: CalorieGoal.LOSE) }
    val a = age.toIntOrNull()?.takeIf { it in 13..100 }
    val h = height.toIntOrNull()?.takeIf { it in 120..230 }
    val w = weight.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }
    val sex = male
    val entered = if (sex != null && a != null && h != null && w != null) BodyProfile(sex, today.year - a, h, w, goal) else null
    FormDialog("Your details", "Save", ok = entered != null, onConfirm = { entered?.let(onSave) }, onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GfChip("Male", selected = sex == true, onClick = { male = true })
            GfChip("Female", selected = sex == false, onClick = { male = false })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Age", age, 3, Modifier.weight(1f), error = age.isNotEmpty() && a == null) { age = it }
            NumberField("Height cm", height, 3, Modifier.weight(1.3f), error = height.length == 3 && h == null) { height = it }
        }
        OutlinedTextField(weight, { t -> weight = t.filter { it.isDigit() || it == '.' || it == ',' }.take(5) }, label = { Text("Weight kg") },
            singleLine = true, isError = weight.length > 1 && w == null, modifier = Modifier.fillMaxWidth(), colors = gfTextFieldColors(),
            shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Text("Goal", style = GymFitType.bodyStrong, color = c.ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CalorieGoal.entries.forEach { g -> GfChip(g.label, selected = g == goal, onClick = { goal = g }, height = 44.dp) }
        }
        val note = when {
            entered != null && goal.deficit > 0 && !entered.canLose(today) ->
                "At your age or weight, GymFit doesn’t plan a calorie deficit. It uses “Keep my weight” instead."
            goal.deficit > 0 -> "${goal.deficit} kcal a day under what you burn, about ${"%.2f".format(goal.deficit * 7 / 7700.0)} kg a week."
            goal.deficit < 0 -> "${-goal.deficit} kcal a day over what you burn."
            else -> "Eat what you burn."
        }
        Text(note, style = GymFitType.meta, color = c.inkMuted)
    }
}

/** Types in the steps of [date], or goes back to what the phone counted. [onSave] gets null for that. */
@Composable
internal fun StepsDialog(history: StepHistory, date: LocalDate, today: LocalDate, counting: Boolean, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    val c = GymFit.colors
    val shown = remember { history.on(date) }
    val counted = history.counted(date)
    // Opens with the old number selected, so typing replaces it.
    var text by remember { mutableStateOf((if (shown == 0) "" else shown.toString()).let { TextFieldValue(it, TextRange(0, it.length)) }) }
    val steps = text.text.toIntOrNull()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    FormDialog("Steps ${dayInText(date, today)}", "Save", ok = steps != null, onConfirm = { if (steps != null && steps != shown) onSave(steps) }, onDismiss) {
        OutlinedTextField(
            text, { t -> if (t.text.length <= 6 && t.text.all(Char::isDigit)) text = t }, label = { Text("Steps") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().focusRequester(focus), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (date == today && counting) {
            Text("Steps you walk after this are added on top.", style = GymFitType.meta, color = c.inkMuted)
        }
        if (counted > 0 && counted != history.on(date)) {
            Text("Your phone counted ${grouped(counted)}.", style = GymFitType.meta, color = c.inkMuted)
            SecondaryButton("Use the phone’s count", onClick = { onSave(null); onDismiss() }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun NumberField(label: String, value: String, digits: Int, modifier: Modifier = Modifier, error: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { t -> onChange(t.filter(Char::isDigit).take(digits)) }, label = { Text(label, maxLines = 1) }, singleLine = true, isError = error,
        modifier = modifier, colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun FormDialog(
    title: String, confirm: String, ok: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val c = GymFit.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(title, style = GymFitType.title, color = c.ink) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) },
        confirmButton = { TextButton(enabled = ok, onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (ok) c.accentText else c.inkSubtle) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.ink) } },
    )
}

@Composable
internal fun StepGoalDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var input by rememberSaveable { mutableStateOf(current.toString()) }
    val goal = input.toIntOrNull()
    FormDialog("Daily step goal", "Save", goal != null && goal > 0,
        onConfirm = { goal?.takeIf { it > 0 }?.let(onSave) }, onDismiss) {
        NumberField("Steps per day", input, 6, Modifier.fillMaxWidth()) { input = it }
        Text("Changing your goal doesn’t change your steps or calories.", style = GymFitType.meta, color = GymFit.colors.inkMuted)
    }
}
