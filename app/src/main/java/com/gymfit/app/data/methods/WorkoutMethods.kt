package com.gymfit.app.data.methods

import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.Muscle.ABDUCTORS
import com.gymfit.app.data.model.Muscle.ABS
import com.gymfit.app.data.model.Muscle.ADDUCTORS
import com.gymfit.app.data.model.Muscle.BICEPS
import com.gymfit.app.data.model.Muscle.CALVES
import com.gymfit.app.data.model.Muscle.CHEST
import com.gymfit.app.data.model.Muscle.FOREARMS
import com.gymfit.app.data.model.Muscle.FRONT_DELTS
import com.gymfit.app.data.model.Muscle.GLUTES
import com.gymfit.app.data.model.Muscle.HAMSTRINGS
import com.gymfit.app.data.model.Muscle.LATS
import com.gymfit.app.data.model.Muscle.LOWER_BACK
import com.gymfit.app.data.model.Muscle.OBLIQUES
import com.gymfit.app.data.model.Muscle.QUADS
import com.gymfit.app.data.model.Muscle.REAR_DELTS
import com.gymfit.app.data.model.Muscle.SIDE_DELTS
import com.gymfit.app.data.model.Muscle.TRAPS
import com.gymfit.app.data.model.Muscle.TRICEPS
import com.gymfit.app.data.model.Muscle.UPPER_BACK

data class DefaultEntry(val exerciseId: String, val sets: Int, val reps: String)

data class DayTemplate(
    val name: String,
    val focus: List<Muscle>,
    val defaults: List<DefaultEntry> = emptyList(),
)

data class WorkoutMethod(
    val id: String,
    val name: String,
    val tagline: String,
    val description: String,
    val daysPerWeek: String,
    val level: String,
    val days: List<DayTemplate>,
    /** Needs no gym: bodyweight exercises you can do at home. */
    val atHome: Boolean = false,
)

private fun e(id: String, sets: Int, reps: String) = DefaultEntry(id, sets, reps)

/** Built-in training splits. Users can rename/add days and change every exercise. */
object WorkoutMethods {

    val PUSH = listOf(CHEST, FRONT_DELTS, SIDE_DELTS, TRICEPS)
    val PULL = listOf(LATS, UPPER_BACK, TRAPS, REAR_DELTS, BICEPS, FOREARMS, LOWER_BACK)
    val LEGS = listOf(QUADS, HAMSTRINGS, GLUTES, CALVES, ADDUCTORS, ABDUCTORS, ABS, OBLIQUES)
    val UPPER = PUSH + PULL
    val BACK = listOf(LATS, UPPER_BACK, TRAPS, LOWER_BACK)
    val SHOULDERS = listOf(FRONT_DELTS, SIDE_DELTS, REAR_DELTS, TRAPS)
    val ARMS = listOf(BICEPS, TRICEPS, FOREARMS)
    val FULL = Muscle.entries.toList()

    private val pushA = DayTemplate(
        "Push A", PUSH, listOf(
            e("barbell_bench_press", 4, "6-8"), e("incline_dumbbell_press", 3, "8-12"),
            e("seated_dumbbell_shoulder_press", 3, "8-12"), e("dumbbell_lateral_raise", 4, "12-15"),
            e("tricep_pushdown", 3, "10-12"), e("overhead_cable_tricep_extension", 3, "10-12"),
        ),
    )
    private val pullA = DayTemplate(
        "Pull A", PULL, listOf(
            e("deadlift", 3, "5"), e("pull_up", 4, "6-10"), e("barbell_row", 3, "8-10"),
            e("face_pull", 3, "12-15"), e("barbell_curl", 3, "8-12"), e("hammer_curl", 3, "10-12"),
        ),
    )
    private val legsA = DayTemplate(
        "Legs A", LEGS, listOf(
            e("barbell_back_squat", 4, "6-8"), e("romanian_deadlift", 3, "8-10"), e("leg_press", 3, "10-12"),
            e("lying_leg_curl", 3, "10-12"), e("standing_calf_raise", 4, "10-15"), e("hanging_leg_raise", 3, "10-15"),
        ),
    )
    private val pushB = DayTemplate(
        "Push B", PUSH, listOf(
            e("incline_barbell_bench_press", 4, "6-10"), e("machine_chest_press", 3, "10-12"),
            e("cable_crossover", 3, "12-15"), e("barbell_overhead_press", 3, "6-10"),
            e("cable_lateral_raise", 3, "12-15"), e("skull_crusher", 3, "10-12"),
        ),
    )
    private val pullB = DayTemplate(
        "Pull B", PULL, listOf(
            e("lat_pulldown", 4, "8-12"), e("seated_cable_row", 3, "10-12"), e("one_arm_dumbbell_row", 3, "10-12"),
            e("reverse_pec_deck", 3, "12-15"), e("dumbbell_shrug", 3, "10-15"), e("incline_dumbbell_curl", 3, "10-12"),
        ),
    )
    private val legsB = DayTemplate(
        "Legs B", LEGS, listOf(
            e("hack_squat", 4, "8-12"), e("bulgarian_split_squat", 3, "8-12"), e("barbell_hip_thrust", 3, "8-12"),
            e("leg_extension", 3, "12-15"), e("seated_leg_curl", 3, "10-12"), e("seated_calf_raise", 4, "12-15"),
            e("cable_crunch", 3, "12-15"),
        ),
    )

    val PPL6 = WorkoutMethod(
        id = "ppl_6",
        name = "Push / Pull / Legs",
        tagline = "The classic 6-day hypertrophy split",
        description = "Train pushing muscles (chest, shoulders, triceps), pulling muscles (back, biceps) and legs on separate days, " +
            "twice a week with an A and a B variation. High frequency and volume: great for intermediate lifters.",
        daysPerWeek = "6 days",
        level = "Intermediate",
        days = listOf(pushA, pullA, legsA, pushB, pullB, legsB),
    )

    val PPL3 = WorkoutMethod(
        id = "ppl_3",
        name = "Push / Pull / Legs (3-day)",
        tagline = "Every muscle once a week",
        description = "One push, one pull and one leg day per week. Easy to recover from and a great first split for beginners.",
        daysPerWeek = "3 days",
        level = "Beginner",
        days = listOf(pushA.copy(name = "Push"), pullA.copy(name = "Pull"), legsA.copy(name = "Legs")),
    )

    val UPPER_LOWER = WorkoutMethod(
        id = "upper_lower",
        name = "Upper / Lower",
        tagline = "4 days, each muscle twice a week",
        description = "Alternate upper-body and lower-body sessions. Balances strength and size with plenty of recovery.",
        daysPerWeek = "4 days",
        level = "All levels",
        days = listOf(
            DayTemplate(
                "Upper A", UPPER, listOf(
                    e("barbell_bench_press", 4, "6-8"), e("barbell_row", 4, "6-10"), e("seated_dumbbell_shoulder_press", 3, "8-12"),
                    e("lat_pulldown", 3, "8-12"), e("dumbbell_curl", 3, "10-12"), e("tricep_pushdown", 3, "10-12"),
                ),
            ),
            DayTemplate(
                "Lower A", LEGS, listOf(
                    e("barbell_back_squat", 4, "6-8"), e("romanian_deadlift", 3, "8-10"), e("leg_extension", 3, "12-15"),
                    e("lying_leg_curl", 3, "10-12"), e("standing_calf_raise", 4, "10-15"), e("plank", 3, "30-60s"),
                ),
            ),
            DayTemplate(
                "Upper B", UPPER, listOf(
                    e("incline_dumbbell_press", 4, "8-10"), e("pull_up", 4, "6-10"), e("machine_chest_press", 3, "10-12"),
                    e("seated_cable_row", 3, "10-12"), e("dumbbell_lateral_raise", 3, "12-15"), e("hammer_curl", 3, "10-12"),
                    e("overhead_cable_tricep_extension", 3, "10-12"),
                ),
            ),
            DayTemplate(
                "Lower B", LEGS, listOf(
                    e("deadlift", 3, "5"), e("leg_press", 4, "10-12"), e("bulgarian_split_squat", 3, "8-12"),
                    e("seated_leg_curl", 3, "10-12"), e("seated_calf_raise", 4, "12-15"), e("hanging_leg_raise", 3, "10-15"),
                ),
            ),
        ),
    )

    val SINGLE_MUSCLE = WorkoutMethod(
        id = "single_muscle",
        name = "Single Muscle Split",
        tagline = "One muscle group per day (\"bro split\")",
        description = "Each session focuses on a single muscle group with lots of volume for it. Add, remove or re-target days " +
            "to build your own one-muscle-a-day week.",
        daysPerWeek = "5 days",
        level = "Intermediate",
        days = listOf(
            DayTemplate(
                "Chest", listOf(CHEST), listOf(
                    e("barbell_bench_press", 4, "6-10"), e("incline_dumbbell_press", 3, "8-12"), e("machine_chest_press", 3, "10-12"),
                    e("cable_crossover", 3, "12-15"), e("chest_dip", 3, "8-12"),
                ),
            ),
            DayTemplate(
                "Back", BACK, listOf(
                    e("deadlift", 3, "5"), e("pull_up", 4, "6-10"), e("barbell_row", 3, "8-10"), e("lat_pulldown", 3, "10-12"),
                    e("seated_cable_row", 3, "10-12"), e("straight_arm_pulldown", 3, "12-15"),
                ),
            ),
            DayTemplate(
                "Shoulders", SHOULDERS, listOf(
                    e("barbell_overhead_press", 4, "6-10"), e("seated_dumbbell_shoulder_press", 3, "8-12"),
                    e("dumbbell_lateral_raise", 4, "12-15"), e("reverse_pec_deck", 3, "12-15"), e("face_pull", 3, "12-15"),
                    e("dumbbell_shrug", 3, "10-15"),
                ),
            ),
            DayTemplate(
                "Arms", ARMS, listOf(
                    e("barbell_curl", 3, "8-12"), e("close_grip_bench_press", 3, "6-10"), e("incline_dumbbell_curl", 3, "10-12"),
                    e("skull_crusher", 3, "10-12"), e("hammer_curl", 3, "10-12"), e("rope_tricep_pushdown", 3, "12-15"),
                ),
            ),
            DayTemplate(
                "Legs", LEGS, listOf(
                    e("barbell_back_squat", 4, "6-8"), e("leg_press", 3, "10-12"), e("romanian_deadlift", 3, "8-10"),
                    e("leg_extension", 3, "12-15"), e("lying_leg_curl", 3, "10-12"), e("standing_calf_raise", 4, "10-15"),
                ),
            ),
        ),
    )

    val ARNOLD = WorkoutMethod(
        id = "arnold",
        name = "Arnold Split",
        tagline = "Chest+Back · Shoulders+Arms · Legs, twice",
        description = "The split made famous in the golden era: antagonist chest and back together, then shoulders and arms, then legs. " +
            "Demanding: best for experienced lifters.",
        daysPerWeek = "6 days",
        level = "Advanced",
        days = listOf(
            DayTemplate(
                "Chest & Back A", listOf(CHEST) + BACK, listOf(
                    e("barbell_bench_press", 4, "6-10"), e("pull_up", 4, "6-10"), e("incline_dumbbell_press", 3, "8-12"),
                    e("barbell_row", 3, "8-10"), e("dumbbell_fly", 3, "10-12"), e("straight_arm_pulldown", 3, "12-15"),
                ),
            ),
            DayTemplate(
                "Shoulders & Arms A", SHOULDERS + ARMS, listOf(
                    e("barbell_overhead_press", 4, "6-10"), e("dumbbell_lateral_raise", 4, "12-15"), e("barbell_curl", 3, "8-12"),
                    e("skull_crusher", 3, "10-12"), e("hammer_curl", 3, "10-12"), e("tricep_pushdown", 3, "10-12"),
                ),
            ),
            legsA,
            DayTemplate(
                "Chest & Back B", listOf(CHEST) + BACK, listOf(
                    e("incline_barbell_bench_press", 4, "6-10"), e("lat_pulldown", 4, "8-12"), e("machine_chest_press", 3, "10-12"),
                    e("seated_cable_row", 3, "10-12"), e("cable_crossover", 3, "12-15"), e("one_arm_dumbbell_row", 3, "10-12"),
                ),
            ),
            DayTemplate(
                "Shoulders & Arms B", SHOULDERS + ARMS, listOf(
                    e("arnold_press", 4, "8-12"), e("cable_lateral_raise", 3, "12-15"), e("reverse_pec_deck", 3, "12-15"),
                    e("preacher_curl", 3, "10-12"), e("overhead_cable_tricep_extension", 3, "10-12"), e("cable_curl", 3, "12-15"),
                ),
            ),
            DayTemplate(
                "Legs B", LEGS, listOf(
                    e("front_squat", 4, "6-8"), e("leg_press", 3, "10-12"), e("barbell_hip_thrust", 3, "8-12"),
                    e("seated_leg_curl", 3, "10-12"), e("seated_calf_raise", 4, "12-15"), e("hanging_leg_raise", 3, "10-15"),
                ),
            ),
        ),
    )

    val FULL_BODY = WorkoutMethod(
        id = "full_body",
        name = "Full Body",
        tagline = "3 short sessions that hit everything",
        description = "Every session trains the whole body with a few big lifts. Time-efficient and ideal if you can only train 2-3 days a week.",
        daysPerWeek = "3 days",
        level = "Beginner",
        days = listOf(
            DayTemplate(
                "Full Body A", FULL, listOf(
                    e("barbell_back_squat", 3, "6-8"), e("barbell_bench_press", 3, "6-8"), e("barbell_row", 3, "8-10"),
                    e("dumbbell_lateral_raise", 3, "12-15"), e("dumbbell_curl", 2, "10-12"), e("plank", 3, "30-60s"),
                ),
            ),
            DayTemplate(
                "Full Body B", FULL, listOf(
                    e("deadlift", 3, "5"), e("incline_dumbbell_press", 3, "8-12"), e("lat_pulldown", 3, "8-12"),
                    e("leg_extension", 2, "12-15"), e("tricep_pushdown", 2, "10-12"), e("hanging_leg_raise", 3, "10-15"),
                ),
            ),
            DayTemplate(
                "Full Body C", FULL, listOf(
                    e("leg_press", 3, "10-12"), e("barbell_overhead_press", 3, "6-10"), e("seated_cable_row", 3, "10-12"),
                    e("lying_leg_curl", 3, "10-12"), e("hammer_curl", 2, "10-12"), e("cable_crunch", 3, "12-15"),
                ),
            ),
        ),
    )

    private val HOME_LEGS = listOf(QUADS, GLUTES, HAMSTRINGS, CALVES)
    private val CORE = listOf(ABS, OBLIQUES)

    val HOME_LEGS_ABS = WorkoutMethod(
        id = "home_legs_abs",
        name = "Home: Legs & Abs",
        tagline = "No equipment, just your bodyweight",
        description = "Five short sessions you can do at home with nothing but a chair, a step and a wall. Alternates leg days and ab days, with one combined day.",
        daysPerWeek = "5 days",
        level = "All levels",
        atHome = true,
        days = listOf(
            DayTemplate(
                "Legs A", HOME_LEGS, listOf(
                    e("bodyweight_squat", 4, "15-20"), e("reverse_lunge", 3, "10-12"), e("single_leg_glute_bridge", 3, "10-12"),
                    e("wall_sit", 3, "30-45s"), e("bodyweight_calf_raise", 3, "15-20"),
                ),
            ),
            DayTemplate(
                "Abs A", CORE, listOf(
                    e("lying_leg_raise", 3, "10-15"), e("bicycle_crunch", 3, "16-24"), e("dead_bug", 3, "8-12"),
                    e("plank", 3, "30-45s"), e("mountain_climber", 3, "30s"),
                ),
            ),
            DayTemplate(
                "Legs B", HOME_LEGS, listOf(
                    e("jump_squat", 3, "10-12"), e("bodyweight_bulgarian_split_squat", 3, "8-12"), e("step_up", 3, "10-12"),
                    e("glute_bridge", 3, "15-20"), e("bodyweight_calf_raise", 3, "15-20"),
                ),
            ),
            DayTemplate(
                "Abs B", CORE, listOf(
                    e("reverse_crunch", 3, "12-15"), e("flutter_kicks", 3, "20-30s"), e("hollow_body_hold", 3, "20-30s"),
                    e("russian_twist", 3, "20"), e("sit_up", 3, "12-15"),
                ),
            ),
            DayTemplate(
                "Legs & Abs", HOME_LEGS + CORE, listOf(
                    e("bodyweight_squat", 3, "20"), e("reverse_lunge", 3, "12"), e("wall_sit", 2, "45s"),
                    e("mountain_climber", 3, "30-45s"), e("lying_leg_raise", 3, "12"), e("plank", 3, "45s"),
                ),
            ),
        ),
    )

    val CUSTOM = WorkoutMethod(
        id = "custom",
        name = "Custom",
        tagline = "Start from a blank week",
        description = "Name your own days and pick any exercises you like.",
        daysPerWeek = "You decide",
        level = "All levels",
        days = listOf(DayTemplate("Day 1", emptyList()), DayTemplate("Day 2", emptyList()), DayTemplate("Day 3", emptyList())),
    )

    val all: List<WorkoutMethod> = listOf(PPL6, PPL3, UPPER_LOWER, SINGLE_MUSCLE, ARNOLD, FULL_BODY, HOME_LEGS_ABS, CUSTOM)

    fun byId(id: String?): WorkoutMethod? = all.firstOrNull { it.id == id }

    /** Suggested day name + focus when the user adds a day to a single-muscle plan. */
    val singleMuscleDayOptions: List<Pair<String, List<Muscle>>> = listOf(
        "Chest" to listOf(CHEST),
        "Back" to BACK,
        "Shoulders" to SHOULDERS,
        "Arms" to ARMS,
        "Biceps" to listOf(BICEPS, FOREARMS),
        "Triceps" to listOf(TRICEPS),
        "Legs" to LEGS,
        "Quads" to listOf(QUADS),
        "Hamstrings & Glutes" to listOf(HAMSTRINGS, GLUTES),
        "Calves" to listOf(CALVES),
        "Core" to listOf(ABS, OBLIQUES),
    )
}
