package com.gymfit.app.ui.coach

/** Link only named catalog movements. Prefer a specific name over a shorter prefix. */
internal fun firstExerciseMention(text: String, names: List<String>): String? {
    var best: String? = null
    var position = text.length
    for (name in names) {
        if (name.isBlank()) continue
        var start = 0
        while (start <= position) {
            val i = text.indexOf(name, start, ignoreCase = true)
            if (i < 0 || i > position) break
            val end = i + name.length
            if (text.getOrNull(i - 1)?.isLetterOrDigit() != true && text.getOrNull(end)?.isLetterOrDigit() != true) {
                if (i < position || name.length > best.orEmpty().length) {
                    position = i
                    best = name
                }
                break
            }
            start = i + 1
        }
    }
    return best
}
