package com.gymfit.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.ExerciseAnimation
import com.gymfit.app.anim.ExerciseThumbnail
import com.gymfit.app.bodymap.BodySide
import com.gymfit.app.bodymap.MuscleBodyMap
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

/**
 * Realistic exercise clips. A clip is a looping MP4 in res/raw named `clip_<exercise id>.mp4`
 * (for example `clip_barbell_bench_press.mp4`). Exercises without one show the animated guide.
 */
class ClipRepository(private val context: Context) {
    private val ids = HashMap<String, Int>()

    @SuppressLint("DiscouragedApi")
    fun clipFor(exercise: Exercise): Int? {
        val id = ids.getOrPut(exercise.id) { context.resources.getIdentifier("clip_${exercise.id}", "raw", context.packageName) }
        return id.takeIf { it != 0 }
    }

    fun uriFor(resId: Int): Uri = "android.resource://${context.packageName}/$resId".toUri()
}

/**
 * The exercise's clip, or the animated guide when there is no clip yet.
 * [overlay] draws badges and buttons on top.
 */
@Composable
fun ExerciseMedia(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    speed: Float = 1f,
    showFallbackLabel: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val container = LocalAppContainer.current
    val clip = remember(exercise.id) { container.clips.clipFor(exercise) }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(GymFit.colors.surfaceRaised)) {
        if (clip != null) {
            ClipPlayer(container.clips.uriFor(clip), playing, speed, exercise.name, Modifier.fillMaxSize())
        } else {
            ExerciseAnimation(exercise, Modifier.fillMaxSize().padding(8.dp), playing = playing, speed = speed, showMuscles = true)
            if (showFallbackLabel) {
                Text(
                    "No clip yet · showing animated guide",
                    Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(999.dp)).background(GymFit.colors.bg).padding(horizontal = 10.dp, vertical = 6.dp),
                    style = GymFitType.caption,
                    color = GymFit.colors.inkMuted,
                )
            }
        }
        overlay()
    }
}

/** Changing the speed also starts playback, and fails if the player isn't ready; both are fine here. */
private fun setSpeed(mp: MediaPlayer, speed: Float) {
    try {
        if (mp.playbackParams.speed != speed) mp.playbackParams = mp.playbackParams.setSpeed(speed)
    } catch (_: IllegalStateException) {
    } catch (_: IllegalArgumentException) {
    }
}

@Composable
private fun ClipPlayer(uri: Uri, playing: Boolean, speed: Float, name: String, modifier: Modifier) {
    val player = remember(uri) { arrayOfNulls<MediaPlayer>(1) }
    AndroidView(
        modifier = modifier.semantics { contentDescription = "Video showing how to do $name" },
        factory = { ctx ->
            VideoView(ctx).apply {
                setOnPreparedListener { mp ->
                    player[0] = mp
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    if (playing) {
                        setSpeed(mp, speed)
                        start()
                    }
                }
                setVideoURI(uri)
            }
        },
        update = { view ->
            player[0]?.let { mp -> if (playing) setSpeed(mp, speed) }
            if (playing && !view.isPlaying) view.start() else if (!playing && view.isPlaying) view.pause()
        },
        onRelease = { it.stopPlayback() },
    )
}

/** Small square thumbnail for lists (still frame of the movement). */
@Composable
fun ExerciseThumb(exercise: Exercise, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(10.dp)).background(GymFit.colors.surfaceRaised)) {
        ExerciseThumbnail(exercise, Modifier.fillMaxSize().padding(2.dp))
    }
}

/** Small anatomy figure showing [primary] (and [secondary]) on whichever side shows them. */
@Composable
fun MuscleFigure(primary: Set<Muscle>, secondary: Set<Muscle>, modifier: Modifier = Modifier, width: Dp = 40.dp) {
    val map = LocalAppContainer.current.bodyMap.map ?: return
    val side = remember(primary) {
        if (map.front.any { it.muscle in primary }) BodySide.FRONT else BodySide.BACK
    }
    MuscleBodyMap(side, modifier.width(width), primary = primary, secondary = secondary)
}

/** "Barbell · also front delts, triceps" */
fun equipmentMeta(ex: Exercise): String =
    ex.equipment.label + if (ex.secondary.isNotEmpty()) " · also " + ex.secondary.take(2).joinToString(", ") { it.label.lowercase() } else ""

/** Thumbnail, name and one meta line; the standard tappable exercise row. */
@Composable
fun ExerciseListRow(exercise: Exercise, meta: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Column(modifier.padding(start = 24.dp)) {
        Hairline()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExerciseThumb(exercise, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(exercise.name, style = GymFitType.bodyStrong, color = c.ink)
                Text(meta, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
        }
    }
}
