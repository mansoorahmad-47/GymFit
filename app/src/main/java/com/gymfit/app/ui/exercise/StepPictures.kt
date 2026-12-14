package com.gymfit.app.ui.exercise

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.ExerciseThumbnail
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.ui.theme.GymFit

/**
 * One picture per instruction step, swiped or stepped through with Previous / Next.
 * Pictures come from res/drawable-nodpi/step_<exercise id>_<step number>.webp; a step without
 * one shows the app's figure frozen in the position that step describes.
 */
@Composable
fun StepPicturePager(
    exercise: Exercise,
    steps: List<String>,
    pager: PagerState,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val clips = LocalAppContainer.current.clips
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(GymFit.colors.surfaceRaised)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
            val picture = remember(exercise.id, i) { clips.stepPictureFor(exercise, i) }
            val described = Modifier.semantics { contentDescription = "Step ${i + 1}: ${steps.getOrElse(i) { "" }}" }
            if (picture != null) {
                Image(painterResource(picture), contentDescription = null, modifier = Modifier.fillMaxSize().then(described), contentScale = ContentScale.Crop)
            } else {
                val progress = remember(exercise.id, i) { stepPose(exercise, steps, i) }
                ExerciseThumbnail(exercise, Modifier.fillMaxSize().padding(8.dp).then(described), progress = progress)
            }
        }
        overlay()
    }
}

/** Movements whose rep starts in the contracted position (standing, arms locked out) and goes down first. */
private val STARTS_LOCKED_OUT = setOf(
    "bench_press", "incline_press", "decline_press", "push_up", "decline_push_up", "incline_push_up", "knee_push_up",
    "pike_push_up", "dip", "dip_upright", "bench_dip", "squat", "front_squat", "goblet_squat", "air_squat", "hack_squat",
    "leg_press", "split_squat", "lunge", "lateral_lunge", "cossack_squat", "sumo_squat", "pistol_squat", "belt_squat", "rdl",
    "single_leg_rdl", "jump_squat", "nordic_curl", "step_up",
)

private val GOING_DOWN = Regex("\\b(lower|lowering|bend|sink|descend|squat down|stretch|let the|let your|come back|return|reach back)\\b")
private val WORKING = Regex("\\b(press|push|pull|raise|lift|curl|drive|extend|squeeze|stand up|straighten|row|jump|kick|crunch|thrust|open|rise|rotate|twist|hold)\\b")

/**
 * Where in the rep (0 = stretched start of the animation, 1 = contracted end) a step's text puts
 * the figure. Only used until a real picture exists for that step.
 */
internal fun stepPose(exercise: Exercise, steps: List<String>, index: Int): Float {
    val text = steps.getOrElse(index) { "" }.lowercase()
    val lockedOut = exercise.animation in STARTS_LOCKED_OUT
    val down = GOING_DOWN.containsMatchIn(text)
    val working = WORKING.containsMatchIn(text)
    return when {
        // "Lower slowly", "Bend your knees": the stretched position (or the start for curl-like moves).
        down && !working -> if (lockedOut) 0f else 0.15f
        // "Press until your arms are straight", "Curl the weight up": the end of the movement.
        working && !down -> 1f
        // Both, e.g. "Bend your elbows and lower, then press back up": halfway.
        working && down -> 0.5f
        // Setup and breathing steps: the starting position.
        else -> if (lockedOut) 1f else 0f
    }
}
