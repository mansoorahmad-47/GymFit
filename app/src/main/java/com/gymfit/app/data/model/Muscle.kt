package com.gymfit.app.data.model

enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    ARMS("Arms"),
    CORE("Core"),
    LEGS("Legs"),
}

/** Muscles shown on the body map. [id] matches exercises.json and bodymap.json. */
enum class Muscle(
    val id: String,
    val label: String,
    val anatomical: String,
    val group: MuscleGroup,
) {
    CHEST("chest", "Chest", "Pectoralis major & minor", MuscleGroup.CHEST),
    FRONT_DELTS("front_delts", "Front delts", "Anterior deltoid", MuscleGroup.SHOULDERS),
    SIDE_DELTS("side_delts", "Side delts", "Lateral deltoid", MuscleGroup.SHOULDERS),
    REAR_DELTS("rear_delts", "Rear delts", "Posterior deltoid", MuscleGroup.SHOULDERS),
    TRAPS("traps", "Traps", "Trapezius", MuscleGroup.BACK),
    LATS("lats", "Lats", "Latissimus dorsi", MuscleGroup.BACK),
    UPPER_BACK("upper_back", "Upper back", "Rhomboids, teres & infraspinatus", MuscleGroup.BACK),
    LOWER_BACK("lower_back", "Lower back", "Erector spinae", MuscleGroup.BACK),
    BICEPS("biceps", "Biceps", "Biceps brachii & brachialis", MuscleGroup.ARMS),
    TRICEPS("triceps", "Triceps", "Triceps brachii", MuscleGroup.ARMS),
    FOREARMS("forearms", "Forearms", "Wrist flexors & extensors", MuscleGroup.ARMS),
    ABS("abs", "Abs", "Rectus abdominis", MuscleGroup.CORE),
    OBLIQUES("obliques", "Obliques", "External & internal obliques", MuscleGroup.CORE),
    GLUTES("glutes", "Glutes", "Gluteus maximus", MuscleGroup.LEGS),
    QUADS("quads", "Quads", "Quadriceps", MuscleGroup.LEGS),
    HAMSTRINGS("hamstrings", "Hamstrings", "Biceps femoris & semi-tendinosus", MuscleGroup.LEGS),
    ADDUCTORS("adductors", "Adductors", "Inner-thigh adductors", MuscleGroup.LEGS),
    ABDUCTORS("abductors", "Abductors", "Gluteus medius & TFL", MuscleGroup.LEGS),
    CALVES("calves", "Calves", "Gastrocnemius & soleus", MuscleGroup.LEGS);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String?): Muscle? = id?.let { byId[it.trim().lowercase()] }
        fun inGroup(group: MuscleGroup): List<Muscle> = entries.filter { it.group == group }
    }
}

/**
 * The part of a [muscle] an exercise emphasises or works along with.
 * [id] matches "parts" and "helping" in exercises.json and "parts" in bodymap.json.
 */
enum class MusclePart(
    val id: String,
    val muscle: Muscle,
    /** Next to the muscle's name: "Upper". */
    val label: String,
    /** On its own: "Upper chest". */
    val fullName: String,
    val anatomical: String,
) {
    CHEST_UPPER("chest_upper", Muscle.CHEST, "Upper", "Upper chest", "Clavicular head, below the collarbone"),
    CHEST_MIDDLE("chest_middle", Muscle.CHEST, "Middle", "Middle chest", "Sternal head, along the breastbone"),
    CHEST_LOWER("chest_lower", Muscle.CHEST, "Lower", "Lower chest", "Lowest fibres, above the ribs"),
    TRICEPS_LONG("triceps_long", Muscle.TRICEPS, "Long head", "Triceps long head", "Inner back of the arm, strongest with the arm overhead"),
    TRICEPS_OUTER("triceps_outer", Muscle.TRICEPS, "Outer heads", "Triceps outer heads", "Lateral & medial heads, strongest with the arm at your side"),
    BICEPS_LONG("biceps_long", Muscle.BICEPS, "Long head", "Biceps long head", "Outer side, strongest with the elbow behind you"),
    BICEPS_SHORT("biceps_short", Muscle.BICEPS, "Short head", "Biceps short head", "Inner side, strongest with the elbow in front of you"),
    BRACHIALIS("biceps_brachialis", Muscle.BICEPS, "Brachialis", "Brachialis", "Under the biceps, strongest with a neutral or overhand grip"),
    ABS_UPPER("abs_upper", Muscle.ABS, "Upper", "Upper abs", "Curls the ribs toward the hips"),
    ABS_LOWER("abs_lower", Muscle.ABS, "Lower", "Lower abs", "Curls the hips toward the ribs"),
    ABS_STABILITY("abs_stability", Muscle.ABS, "Stability", "Abs stability", "Holds the trunk still, as in a plank"),
    TRAPS_UPPER("traps_upper", Muscle.TRAPS, "Upper", "Upper traps", "Neck to shoulder, lifts the shoulders"),
    TRAPS_MIDDLE("traps_middle", Muscle.TRAPS, "Middle", "Middle traps", "Between the shoulder blades, pulls them together"),
    TRAPS_LOWER("traps_lower", Muscle.TRAPS, "Lower", "Lower traps", "Below the shoulder blades, pulls them down"),
    CALVES_UPPER("calves_upper", Muscle.CALVES, "Upper", "Upper calves", "Gastrocnemius, strongest with straight knees"),
    CALVES_LOWER("calves_lower", Muscle.CALVES, "Lower", "Lower calves", "Soleus, strongest with bent knees"),
    SHINS("calves_front", Muscle.CALVES, "Shins", "Shins", "Tibialis anterior, lifts the foot");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String?): MusclePart? = id?.let { byId[it.trim().lowercase()] }

        /** The parts of [muscle]; empty for a muscle that is not divided. */
        fun of(muscle: Muscle?): List<MusclePart> = entries.filter { it.muscle == muscle }

        /** The parts that make up [muscle]: holding still is another way to work all of the abs, and the shins work against the calves. */
        fun wholeOf(muscle: Muscle): List<MusclePart> = of(muscle) - setOf(ABS_STABILITY, SHINS)
    }
}

enum class Equipment(val id: String, val label: String) {
    BARBELL("barbell", "Barbell"),
    DUMBBELL("dumbbell", "Dumbbell"),
    EZ_BAR("ez_bar", "EZ Bar"),
    CABLE("cable", "Cable"),
    MACHINE("machine", "Machine"),
    SMITH("smith", "Smith Machine"),
    BODYWEIGHT("bodyweight", "Bodyweight"),
    KETTLEBELL("kettlebell", "Kettlebell"),
    PLATE("plate", "Weight Plate"),
    AB_WHEEL("ab_wheel", "Ab Wheel");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String?): Equipment = byId[id?.trim()?.lowercase()] ?: BODYWEIGHT
    }
}

enum class Category(val id: String, val label: String) {
    PUSH("push", "Push"),
    PULL("pull", "Pull"),
    LEGS("legs", "Legs"),
    CORE("core", "Core");

    companion object {
        fun fromId(id: String?): Category = entries.firstOrNull { it.id == id?.lowercase() } ?: CORE
    }
}
