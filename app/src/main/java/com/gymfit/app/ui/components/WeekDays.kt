package com.gymfit.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gymfit.app.data.log.Streaks
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Today's date, refreshed whenever the app comes back to the screen. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now() }
    return today
}

/** "Monday", or "Mon" when [short]. */
fun weekday(date: LocalDate, short: Boolean = false): String =
    date.dayOfWeek.getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, Locale.getDefault())

/** "Monday 21 December" */
fun longDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))

/** "today" or "on Monday", for a date in the current week. */
fun onDay(date: LocalDate, today: LocalDate): String = if (date == today) "today" else "on ${weekday(date)}"

/** Monday to Sunday of the week of [today]; days that have not come yet cannot be picked. */
@Composable
fun WeekDayPicker(selected: LocalDate, today: LocalDate, modifier: Modifier = Modifier, onSelect: (LocalDate) -> Unit) {
    val c = GymFit.colors
    val monday = Streaks.weekStart(today)
    Row(modifier.fillMaxWidth().selectableGroup()) {
        repeat(7) { i ->
            val date = monday.plusDays(i.toLong())
            val future = date.isAfter(today)
            val label = longDate(date)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .selectable(date == selected, enabled = !future, role = Role.RadioButton) { onSelect(date) }
                    .semantics(mergeDescendants = true) { contentDescription = label }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(weekday(date, short = true), style = GymFitType.caption, color = if (future) c.inkSubtle else c.inkMuted, maxLines = 1)
                Box(
                    Modifier.padding(top = 4.dp).size(36.dp).clip(CircleShape)
                        .then(if (date == selected) Modifier.background(c.accent) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(date.dayOfMonth.toString(), style = GymFitType.bodyStrong,
                        color = when { date == selected -> c.onAccent; future -> c.inkSubtle.copy(alpha = .5f); else -> c.ink })
                }
            }
        }
    }
}
