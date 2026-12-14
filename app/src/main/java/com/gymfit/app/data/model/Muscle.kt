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
    FRONT_DELTS("front_delts", "Front Delts", "Anterior deltoid", MuscleGroup.SHOULDERS),
    SIDE_DELTS("side_delts", "Side Delts", "Lateral deltoid", MuscleGroup.SHOULDERS),
    REAR_DELTS("rear_delts", "Rear Delts", "Posterior deltoid", MuscleGroup.SHOULDERS),
    TRAPS("traps", "Traps", "Trapezius", MuscleGroup.BACK),
    LATS("lats", "Lats", "Latissimus dorsi", MuscleGroup.BACK),
    UPPER_BACK("upper_back", "Upper Back", "Rhomboids, mid traps & teres", MuscleGroup.BACK),
    LOWER_BACK("lower_back", "Lower Back", "Erector spinae", MuscleGroup.BACK),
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
