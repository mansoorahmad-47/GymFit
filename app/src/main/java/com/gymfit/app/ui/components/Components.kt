@file:OptIn(ExperimentalMaterial3Api::class)

package com.gymfit.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- text

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = GymFit.colors.inkSubtle) {
    Text(text.uppercase(), modifier, style = GymFitType.overline, color = color)
}

/** Large screen title for tab screens ("My plans", "Exercises"). */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 16.dp, top = 12.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = GymFitType.heading.copy(fontSize = GymFitType.title.fontSize * 1.18f), color = GymFit.colors.ink)
        trailing()
    }
}

/** Top bar for pushed screens: back button, optional overline/title, actions. */
@Composable
fun GfTopBar(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String? = null,
    overline: String? = null,
    backDescription: String = "Back",
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backDescription, tint = GymFit.colors.ink)
            }
        } else {
            Spacer(Modifier.width(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            if (overline != null) Overline(overline, maxLinesOne = true)
            if (title != null) Text(title, style = GymFitType.title, color = GymFit.colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
private fun Overline(text: String, maxLinesOne: Boolean) {
    Text(text.uppercase(), style = GymFitType.overline, color = GymFit.colors.inkSubtle, maxLines = if (maxLinesOne) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
}

// ---------------------------------------------------------------- buttons

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
) {
    val c = GymFit.colors
    Row(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) c.accent else c.surfaceRaised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled) c.onAccent else c.inkSubtle, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = GymFitType.button, color = if (enabled) c.onAccent else c.inkSubtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Outlined (default) or tonal secondary button. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tonal: Boolean = false,
    height: Dp = 48.dp,
    radius: Dp = 12.dp,
    textColor: Color = GymFit.colors.ink,
    enabled: Boolean = true,
) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(radius)
    Row(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .then(if (tonal) Modifier.background(c.surfaceRaised) else Modifier.border(1.dp, c.borderControl, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = GymFitType.bodyStrong.copy(fontSize = GymFitType.body.fontSize), color = if (enabled) textColor else c.inkSubtle, maxLines = 1)
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = GymFit.colors.accentText) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = GymFitType.bodyStrong.copy(fontSize = GymFitType.body.fontSize), color = color) }
}

@Composable
fun IconAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = GymFit.colors.ink, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp)) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------- chips & selection

/** Day / filter chip. Selected = accent fill. [count] shows a small badge. */
@Composable
fun GfChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    height: Dp = 48.dp,
) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .then(if (selected) Modifier.background(c.accent) else Modifier.border(1.dp, c.borderControl, shape))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(start = 14.dp, end = if (count != null) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = GymFitType.bodyStrong.copy(fontSize = GymFitType.body.fontSize), color = if (selected) c.onAccent else c.ink, maxLines = 1)
        if (count != null) {
            Text(
                count.toString(),
                Modifier.clip(RoundedCornerShape(6.dp)).background(if (selected) c.bg else c.surfaceRaised).padding(horizontal = 6.dp, vertical = 2.dp),
                style = GymFitType.caption,
                color = if (selected) c.accentText else c.ink,
            )
        }
    }
}

/** Pill segmented control (Build a plan | Chat, System | Dark | Light). */
@Composable
fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(1.dp, c.hairline, RoundedCornerShape(14.dp))
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.surfaceRaised else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = GymFitType.bodyStrong.copy(fontSize = GymFitType.body.fontSize), color = if (on) c.ink else c.inkMuted)
            }
        }
    }
}

@Composable
fun RadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Box(
        modifier.size(22.dp).border(2.dp, if (selected) c.accent else c.borderControl, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(10.dp).background(c.accent, CircleShape)) }
}

@Composable
fun GfSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = GymFit.colors
    Switch(
        checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = c.accent, checkedThumbColor = c.onAccent,
            uncheckedTrackColor = c.surfaceRaised, uncheckedThumbColor = c.inkMuted, uncheckedBorderColor = c.borderControl,
        ),
    )
}

// ---------------------------------------------------------------- surfaces

/** Card on the screen background; [selected] draws the 2dp accent outline. */
@Composable
fun GfCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = GymFit.colors
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(c.surface)
            .border(if (selected) BorderStroke(2.dp, c.accent) else BorderStroke(1.dp, c.hairline), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** The fixed bar at the bottom of a screen that holds its primary action. */
@Composable
fun BottomActionBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = GymFit.colors
    Column(modifier.fillMaxWidth().background(c.surfaceBar)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(GymFit.colors.hairline))
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, color: Color = GymFit.colors.ink, background: Color = GymFit.colors.bg) {
    Text(
        text.uppercase(),
        modifier.clip(RoundedCornerShape(6.dp)).background(background).padding(horizontal = 8.dp, vertical = 4.dp),
        style = GymFitType.overline.copy(letterSpacing = GymFitType.overline.letterSpacing * 0.4f),
        color = color,
    )
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(6.dp)).background(GymFit.colors.surfaceRaised).padding(horizontal = 9.dp, vertical = 5.dp),
        style = GymFitType.caption.copy(fontWeight = GymFitType.bodyStrong.fontWeight),
        color = GymFit.colors.ink,
    )
}

@Composable
fun MuscleDot(primary: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).background(if (primary) GymFit.colors.musclePrimary else GymFit.colors.muscleSecondary, CircleShape))
}

/** One choice out of a few, with "All" first: the muscles of a group or the parts of a muscle. Nothing to choose, nothing shown. */
@Composable
fun <T : Any> ChoiceChips(options: List<T>, value: T?, label: (T) -> String, count: (T?) -> Int, choose: (T?) -> Unit, modifier: Modifier = Modifier) {
    if (options.size < 2) return
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { GfChip("All", selected = value == null, count = count(null), onClick = { choose(null) }, height = 44.dp) }
        items(options) { o -> GfChip(label(o), selected = o == value, count = count(o), onClick = { choose(o) }, height = 44.dp) }
    }
}

/** "● Chest · Front delts · Triceps" with the main muscle emphasised. */
@Composable
fun MuscleLine(exercise: Exercise, modifier: Modifier = Modifier, style: TextStyle = GymFitType.meta) {
    val c = GymFit.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MuscleDot(true)
        Text(exercise.primary.joinToString { exercise.nameOf(it) }, style = style, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (exercise.secondary.isNotEmpty()) {
            Text("· " + exercise.secondary.joinToString(" · ") { exercise.nameOf(it) }, style = style, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Numbered disc used by timelines. */
@Composable
fun NodeBadge(text: String, modifier: Modifier = Modifier, accent: Boolean = false, size: Dp = 20.dp) {
    val c = GymFit.colors
    Box(
        modifier.size(size).background(if (accent) c.accent else c.surfaceRaised, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = GymFitType.caption.copy(fontSize = GymFitType.overline.fontSize, fontWeight = GymFitType.button.fontWeight), color = if (accent) c.onAccent else c.ink) }
}

/** SETS / REPS / REST row; tapping it edits the prescription. */
@Composable
fun StatRow(
    sets: Int,
    reps: String,
    restSec: Int,
    modifier: Modifier = Modifier,
    labelPrefix: String = "",
    onClick: (() -> Unit)? = null,
) {
    val c = GymFit.colors
    val description = "${labelPrefix}$sets sets, ${prettyReps(reps)} reps, ${formatRest(restSec)} rest" + if (onClick != null) ". Tap to edit" else ""
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Hairline()
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatCell("${labelPrefix}SETS", sets.toString(), c.ink, Modifier.weight(1f), first = true)
            StatCell("REPS", prettyReps(reps), c.ink, Modifier.weight(1f))
            StatCell("REST", formatRest(restSec), c.ink, Modifier.weight(1f))
            if (onClick != null) {
                Icon(
                    Icons.Outlined.Edit, contentDescription = null, tint = c.inkSubtle,
                    modifier = Modifier.padding(start = 4.dp).size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, valueColor: Color, modifier: Modifier, first: Boolean = false) {
    val c = GymFit.colors
    Row(modifier) {
        if (!first) Box(Modifier.width(1.dp).height(56.dp).background(c.hairline))
        Column(Modifier.weight(1f).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = GymFitType.stat, color = valueColor)
            Text(label.lowercase().replaceFirstChar { it.uppercase() }, style = GymFitType.meta,
                color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: @Composable ColumnScope.() -> Unit = {}) {
    val c = GymFit.colors
    GfCard(modifier.fillMaxWidth(), padding = PaddingValues(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(c.surfaceRaised), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = c.accentText, modifier = Modifier.size(36.dp))
            }
            Text(title, style = GymFitType.title, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp))
            Text(message, style = GymFitType.body, color = c.inkMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Column(Modifier.fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = action)
        }
    }
}

// ---------------------------------------------------------------- sheets & dialogs

@Composable
fun GfSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = GymFit.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = c.surface,
        contentColor = c.ink,
        scrimColor = c.scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), content = content)
    }
}

@Composable
fun gfTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = GymFit.colors.focusRing,
    unfocusedBorderColor = GymFit.colors.borderControl,
    focusedContainerColor = GymFit.colors.bg,
    unfocusedContainerColor = GymFit.colors.bg,
    cursorColor = GymFit.colors.accent,
    focusedLabelColor = GymFit.colors.inkMuted,
    unfocusedLabelColor = GymFit.colors.inkSubtle,
)

/** A search box with a clear button; the keyboard's search key closes the keyboard. */
@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        query, onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = c.inkMuted) },
        trailingIcon = if (query.isEmpty()) null else {
            { IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = c.inkMuted) } }
        },
        singleLine = true, colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    val c = GymFit.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(title, style = GymFitType.title, color = c.ink) },
        text = { Text(message, style = GymFitType.body, color = c.inkMuted) },
        confirmButton = { TextAction(confirmLabel, onClick = { onConfirm(); onDismiss() }, color = if (destructive) c.danger else c.accentText) },
        dismissButton = { TextAction("Cancel", onClick = onDismiss, color = c.ink) },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    label: String,
    confirmLabel: String = "Save",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(title, style = GymFitType.title, color = c.ink) },
        text = { OutlinedTextField(text, { text = it.take(60) }, label = { Text(label) }, singleLine = true, colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp)) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) { Text(confirmLabel, color = if (text.isNotBlank()) c.accentText else c.inkSubtle) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.ink) } },
    )
}

/** Edit sets, reps, rest and a note for one exercise in a plan. */
@Composable
fun SetsRepsDialog(
    exerciseName: String,
    sets: Int,
    reps: String,
    restSec: Int,
    note: String,
    onConfirm: (sets: Int, reps: String, restSec: Int, note: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = GymFit.colors
    var s by remember { mutableStateOf(sets.toString()) }
    var r by remember { mutableStateOf(prettyReps(reps)) }
    var rest by remember { mutableStateOf(restSec.toString()) }
    var n by remember { mutableStateOf(note) }
    val setsValue = s.toIntOrNull()?.takeIf { it in 1..20 }
    val restValue = rest.toIntOrNull()?.takeIf { it in 0..900 }
    val ok = setsValue != null && restValue != null && r.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(exerciseName, style = GymFitType.title, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        s, { s = it.filter(Char::isDigit).take(2) }, label = { Text("Sets") }, singleLine = true,
                        isError = setsValue == null, modifier = Modifier.weight(1f), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        r, { r = it.take(12) }, label = { Text("Reps") }, singleLine = true,
                        isError = r.isBlank(), modifier = Modifier.weight(1.3f), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                    )
                }
                OutlinedTextField(
                    rest, { rest = it.filter(Char::isDigit).take(3) }, label = { Text("Rest (seconds)") }, singleLine = true,
                    isError = restValue == null, modifier = Modifier.fillMaxWidth(), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(n, { n = it.take(200) }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), colors = gfTextFieldColors(), shape = RoundedCornerShape(12.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { onConfirm(setsValue!!, r.trim().replace('–', '-'), restValue!!, n.trim()); onDismiss() }) {
                Text("Save", color = if (ok) c.accentText else c.inkSubtle)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.ink) } },
    )
}

/** Slider over whole numbers in [range], moving in increments of [step]. */
@Composable
fun IntSlider(value: Int, range: IntRange, modifier: Modifier = Modifier, step: Int = 1, onChange: (Int) -> Unit) {
    val steps = ((range.last - range.first) / step - 1).coerceAtLeast(0)
    val state = remember(range, step) { SliderState(value.toFloat(), steps, range.first.toFloat()..range.last.toFloat()) }
    LaunchedEffect(value) { if (abs(state.value - value) >= 0.5f) state.value = value.toFloat() }
    Slider(
        state, { v -> state.value = v; onChange(v.roundToInt()) }, modifier,
        colors = SliderDefaults.colors(thumbColor = GymFit.colors.accent, activeTrackColor = GymFit.colors.accent, inactiveTrackColor = GymFit.colors.surfaceRaised),
    )
}

// ---------------------------------------------------------------- formatting

/** Rest as m:ss ("2:30"), per the design system's content rules. */
fun formatRest(sec: Int): String = if (sec <= 0) "0:00" else "${sec / 60}:${"%02d".format(sec % 60)}"

/** Rep ranges with an en dash ("6–8"). */
fun prettyReps(reps: String): String = reps.replace('-', '–')

/** "4 sets · 6–8 reps · 2:30 rest". */
fun prescription(sets: Int, reps: String, restSec: Int): String =
    "$sets sets · ${prettyReps(reps)}${if (reps.endsWith("s")) "" else " reps"} · ${formatRest(restSec)} rest"
