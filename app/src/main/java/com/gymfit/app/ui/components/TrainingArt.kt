package com.gymfit.app.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.update.UpdateStatus
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.R
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

@Composable
fun SettingsAction(open: () -> Unit) {
    val update by LocalAppContainer.current.updater.status.collectAsStateWithLifecycle()
    val ready = update is UpdateStatus.Available || update is UpdateStatus.ReadyToInstall
    Box {
        IconAction(Icons.Outlined.Settings, if (ready) "Settings, update ready" else "Settings", onClick = open)
        if (ready) Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 9.dp)
            .size(8.dp).background(GymFit.colors.accent, CircleShape))
    }
}

@Composable
fun BrandRow(settings: () -> Unit, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 10.dp, top = 8.dp)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.gymfit_logo), null, Modifier.size(50.dp))
        Text("GymFit", style = GymFitType.title.copy(fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Black, fontSize = 26.sp), color = GymFit.colors.ink,
            modifier = Modifier.padding(start = 9.dp).weight(1f))
        action()
        SettingsAction(settings)
    }
}

@Composable
fun TrainingCover(modifier: Modifier = Modifier, press: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
        Image(painterResource(if (press) R.drawable.training_press else R.drawable.training_plates),
            null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(.82f),
            Color.Black.copy(.54f), Color.Transparent))))
        content()
    }
}

@Composable
fun MovementPhoto(ex: Exercise?, modifier: Modifier) {
    val picture = ex?.let { LocalAppContainer.current.clips.stepPictureFor(it, 0) }
    Image(painterResource(picture ?: R.drawable.training_plates), null,
        modifier.clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
}

@Composable
fun TrainingTabs(labels: List<String>, active: Int, select: (Int) -> Unit) {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == active
            Column(Modifier.weight(1f).clickable(role = Role.Tab) { select(i) }.semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = GymFitType.bodyStrong, color = if (on) c.ink else c.inkMuted)
                }
                Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) c.accent else c.hairline))
            }
        }
    }
}

@Composable
fun ProgressSegments(count: Int, completed: Int, modifier: Modifier = Modifier, track: Color = GymFit.colors.surfaceRaised) {
    if (count <= 0) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val segments = count.coerceAtMost(24)
        repeat(segments) { index ->
            Box(Modifier.weight(1f).height(5.dp).background(
                if ((index + 1) * count <= completed * segments) GymFit.colors.accent else track, RoundedCornerShape(4.dp)))
        }
    }
}
