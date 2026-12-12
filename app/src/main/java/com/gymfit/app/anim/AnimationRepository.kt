package com.gymfit.app.anim

import android.content.Context
import android.util.Log
import com.gymfit.app.data.model.Category
import com.gymfit.app.data.model.Exercise

/** Loads assets/animations.json once and hands out animations by id. */
class AnimationRepository(private val context: Context) {

    private val animations: Map<String, ExerciseAnim> by lazy {
        runCatching {
            context.assets.open("animations.json").bufferedReader().use { AnimationParser.parse(it.readText()) }
        }.onFailure { Log.e("GymFit", "Failed to load animations", it) }.getOrDefault(emptyMap())
    }

    fun get(id: String): ExerciseAnim? = animations[id]

    /** The exercise's animation, or a generic one for its category if it has none. */
    fun forExercise(exercise: Exercise): ExerciseAnim? = animations[exercise.animation] ?: animations[
        when (exercise.category) {
            Category.PUSH -> "bench_press"
            Category.PULL -> "bent_over_row"
            Category.LEGS -> "squat"
            Category.CORE -> "crunch"
        }
    ] ?: animations.values.firstOrNull()
}
