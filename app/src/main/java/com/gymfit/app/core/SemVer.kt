package com.gymfit.app.core

/**
 * Minimal semantic version (MAJOR.MINOR.PATCH[-pre]) used to compare the
 * running app with GitHub release tags such as "v1.4.0".
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        compareValues(major, other.major).let { if (it != 0) return it }
        compareValues(minor, other.minor).let { if (it != 0) return it }
        compareValues(patch, other.patch).let { if (it != 0) return it }
        // A release (no pre-release tag) ranks above any pre-release of the same version.
        return when {
            preRelease == other.preRelease -> 0
            preRelease == null -> 1
            other.preRelease == null -> -1
            else -> preRelease.compareTo(other.preRelease)
        }
    }

    override fun toString(): String =
        "$major.$minor.$patch" + (preRelease?.let { "-$it" } ?: "")

    companion object {
        fun parse(raw: String?): SemVer? {
            if (raw.isNullOrBlank()) return null
            val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
            val core = clean.substringBefore('-')
            val pre = clean.substringAfter('-', "").ifBlank { null }
            val nums = core.split('.')
            val major = nums.getOrNull(0)?.toIntOrNull() ?: return null
            return SemVer(
                major = major,
                minor = nums.getOrNull(1)?.toIntOrNull() ?: 0,
                patch = nums.getOrNull(2)?.toIntOrNull() ?: 0,
                preRelease = pre,
            )
        }

        /** True when [candidate] is strictly newer than [current]. */
        fun isNewer(candidate: String?, current: String?): Boolean {
            val c = parse(candidate) ?: return false
            val cur = parse(current) ?: return true
            return c > cur
        }
    }
}
