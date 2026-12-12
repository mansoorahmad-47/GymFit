package com.gymfit.app.anim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.data.model.Exercise

/** Muscle highlight colours, shared by the animation and the body map. */
object MuscleColors {
    val Primary = Color(0xFFFF4D3D)
    val Secondary = Color(0xFFFFB020)
}

@Composable
fun rememberFigureColors(): FigureColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(dark) {
        if (dark) FigureColors(
            body = Color(0xFFC9D1DC),
            bodyFar = Color(0xFF7D8794),
            primary = MuscleColors.Primary,
            secondary = MuscleColors.Secondary,
            metal = Color(0xFFB5BEC9),
            metalDark = Color(0xFF8994A1),
            plate = Color(0xFF5B6573),
            plateInner = Color(0xFF444D58),
            pad = Color(0xFF4F5A68),
            floor = Color(0xFF59626E),
            cable = Color(0xFFA0A9B4),
        ) else FigureColors(
            body = Color(0xFF4E5968),
            bodyFar = Color(0xFFA3ADB9),
            primary = MuscleColors.Primary,
            secondary = MuscleColors.Secondary,
            metal = Color(0xFF8C96A2),
            metalDark = Color(0xFF59636F),
            plate = Color(0xFF2E3641),
            plateInner = Color(0xFF47515D),
            pad = Color(0xFF3B4552),
            floor = Color(0xFFB9C1CB),
            cable = Color(0xFF6C7682),
        )
    }
}

/**
 * Looping demonstration of [exercise]: the mannequin performs the movement at the
 * prescribed tempo, with the primary (red) and secondary (amber) muscles highlighted.
 */
@Composable
fun ExerciseAnimation(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    speed: Float = 1f,
    showMuscles: Boolean = true,
) {
    val repo = LocalAppContainer.current.animations
    val anim = remember(exercise.id) { repo.forExercise(exercise) } ?: return Box(modifier)
    val colors = rememberFigureColors()
    val highlight = remember(exercise.id, showMuscles) {
        if (showMuscles) MuscleHighlight(exercise.primary.toSet(), exercise.secondary.toSet()) else MuscleHighlight.None
    }
    var timeMs by remember(exercise.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, speed, exercise.id) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeMs += (now - last) / 1_000_000f * speed
                last = now
            }
        }
    }
    Canvas(modifier.semantics { contentDescription = "Animation showing how to do ${exercise.name}" }) {
        drawFigure(anim, anim.poseAt(timeMs), exercise.equipment, highlight, colors)
    }
}

/** Static frame of the movement, for lists. */
@Composable
fun ExerciseThumbnail(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    progress: Float = 0.6f,
    showMuscles: Boolean = true,
) {
    val repo = LocalAppContainer.current.animations
    val anim = remember(exercise.id) { repo.forExercise(exercise) } ?: return Box(modifier)
    val colors = rememberFigureColors()
    val pose = remember(exercise.id, progress) { anim.poseAtProgress(progress) }
    val highlight = remember(exercise.id, showMuscles) {
        if (showMuscles) MuscleHighlight(exercise.primary.toSet(), exercise.secondary.toSet()) else MuscleHighlight.None
    }
    Canvas(modifier) { drawFigure(anim, pose, exercise.equipment, highlight, colors) }
}
