package com.gymfit.app.anim

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Data model for assets/animations.json — a keyframed 2D mannequin.
 *
 * World units: a 100 x 100 box, y grows downwards, floor at y = 89.
 * Angles (degrees) describe a direction: 0 = down, 90 = forward (+x), 180 = up.
 * Side view: angles are absolute. Front/back view: angles are relative to the
 * torso and mirrored for the figure's right ("N") side.
 * Limbs are forward kinematics ({"a": [...]}) or two-bone IK ({"ik": [x, y]}).
 * tools/animation-preview.html renders the same file in a browser.
 */

data class Vec(val x: Float, val y: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec(x * s, y * s)
    val length: Float get() = hypot(x, y)
    fun normalized(): Vec {
        val l = length
        return if (l < 1e-4f) Vec(0f, 1f) else Vec(x / l, y / l)
    }

    companion object {
        val Zero = Vec(0f, 0f)
    }
}

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun lerp(a: Vec, b: Vec, t: Float) = Vec(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

/** Unit vector for an angle in the animation convention (0 = down, 90 = +x). */
fun dirOf(deg: Float): Vec {
    val r = Math.toRadians(deg.toDouble())
    return Vec(sin(r).toFloat(), cos(r).toFloat())
}

/** Mirrors [p] across the line through [origin] with direction [axis]. */
fun reflect(p: Vec, origin: Vec, axis: Vec): Vec {
    val v = p - origin
    val k = 2f * (v.x * axis.x + v.y * axis.y)
    return origin + (axis * k - v)
}

enum class AnimView { SIDE, FRONT, BACK }

/** One limb: FK angles (a0, a1, foot a2) with bone scales, or an IK target. */
data class Limb(
    val ik: Boolean,
    val target: Vec = Vec.Zero,
    val bend: Float = 1f,
    val a0: Float = 0f,
    val a1: Float = 0f,
    val a2: Float = 90f,
    val s0: Float = 1f,
    val s1: Float = 1f,
) {
    fun lerpTo(o: Limb, t: Float) = Limb(
        ik = ik,
        target = lerp(target, o.target, t),
        bend = bend,
        a0 = lerp(a0, o.a0, t), a1 = lerp(a1, o.a1, t), a2 = lerp(a2, o.a2, t),
        s0 = lerp(s0, o.s0, t), s1 = lerp(s1, o.s1, t),
    )
}

data class Pose(
    val hip: Vec,
    val torso: Float,
    val head: Float,
    val ts: Float,
    val armN: Limb,
    val armF: Limb,
    val legN: Limb,
    val legF: Limb,
) {
    fun lerpTo(o: Pose, t: Float) = Pose(
        hip = lerp(hip, o.hip, t),
        torso = lerp(torso, o.torso, t),
        head = lerp(head, o.head, t),
        ts = lerp(ts, o.ts, t),
        armN = armN.lerpTo(o.armN, t), armF = armF.lerpTo(o.armF, t),
        legN = legN.lerpTo(o.legN, t), legF = legF.lerpTo(o.legF, t),
    )
}

/** Static scenery: benches, pads, machine frames, cable stacks. */
data class Prop(
    val type: String,
    val x1: Float = 0f, val x2: Float = 0f, val y: Float = 0f,
    val p1: Vec? = null, val p2: Vec? = null, val p: Vec? = null,
    val r: Float = 0f, val w: Float = 0f,
    val x: Float = 0f, val top: Float = 10f, val h: Float = 0f,
    val dark: Boolean = false,
    val front: Boolean = false,
)

data class ExerciseAnim(
    val id: String,
    val view: AnimView,
    val cycle: Boolean,
    val tempo: IntArray,
    val segmentMs: Int,
    val grip: String,
    val cable: Vec?,
    val cableF: Vec?,
    val pivot: Vec?,
    val pivotF: Vec?,
    val handle: String?,
    val pad: String?,
    val boxX: Float,
    val boxY: Float,
    val boxSize: Float,
    val floor: Boolean,
    val props: List<Prop>,
    val frames: List<Pose>,
) {
    private fun ease(x: Float): Float = (0.5 - 0.5 * cos(Math.PI * x.coerceIn(0f, 1f))).toFloat()

    /** Pose along the movement: 0 = start (stretched), 1 = end (contracted). */
    fun poseAtProgress(u: Float): Pose {
        if (frames.size == 1) return frames[0]
        val x = u.coerceIn(0f, 1f) * (frames.size - 1)
        val i = minOf(x.toInt(), frames.size - 2)
        return frames[i].lerpTo(frames[i + 1], x - i)
    }

    /** Pose at a point in time, following the rep tempo (lift, hold, lower, hold). */
    fun poseAt(ms: Float): Pose {
        if (frames.size == 1) return frames[0]
        if (cycle) {
            val total = segmentMs * frames.size
            val t = ((ms % total) + total) % total
            val i = (t / segmentMs).toInt().coerceIn(0, frames.size - 1)
            val u = ease((t - i * segmentMs) / segmentMs)
            return frames[i].lerpTo(frames[(i + 1) % frames.size], u)
        }
        val (c, h1, e, h2) = tempo
        val total = (c + h1 + e + h2).toFloat()
        val t = ((ms % total) + total) % total
        val u = when {
            t < c -> ease(t / c)
            t < c + h1 -> 1f
            t < c + h1 + e -> 1f - ease((t - c - h1) / e)
            else -> 0f
        }
        return poseAtProgress(u)
    }

    override fun equals(other: Any?) = other is ExerciseAnim && other.id == id
    override fun hashCode() = id.hashCode()
}

object AnimationParser {
    val DEPTH = Vec(-1.1f, -0.8f)

    fun parse(text: String): Map<String, ExerciseAnim> {
        val root = Json.parseToJsonElement(text).jsonObject
        val anims = root["animations"]?.jsonObject ?: return emptyMap()
        return anims.mapNotNull { (id, el) ->
            runCatching { id to parseAnim(id, el.jsonObject) }.getOrNull()
        }.toMap()
    }

    private fun JsonElement.f(): Float = jsonPrimitive.floatOrNull ?: 0f
    private fun JsonObject.f(key: String, def: Float): Float = this[key]?.jsonPrimitive?.floatOrNull ?: def
    private fun JsonObject.s(key: String): String? = this[key]?.jsonPrimitive?.content
    private fun JsonObject.b(key: String, def: Boolean): Boolean = this[key]?.jsonPrimitive?.booleanOrNull ?: def
    private fun vec(el: JsonElement?): Vec? = (el as? JsonArray)?.let { Vec(it[0].f(), it[1].f()) }

    private fun parseAnim(id: String, o: JsonObject): ExerciseAnim {
        val view = when (o.s("view")) {
            "front" -> AnimView.FRONT
            "back" -> AnimView.BACK
            else -> AnimView.SIDE
        }
        val tempo = (o["tempo"] as? JsonArray)?.map { it.jsonPrimitive.intOrNull ?: 1000 }?.toIntArray()
            ?.takeIf { it.size == 4 } ?: intArrayOf(1000, 350, 1400, 350)
        val box = (o["box"] as? JsonArray)?.map { it.f() } ?: listOf(0f, 0f, 100f)
        return ExerciseAnim(
            id = id,
            view = view,
            cycle = o.s("loop") == "cycle",
            tempo = tempo,
            segmentMs = o.f("segment", 900f).toInt(),
            grip = o.s("grip") ?: "hands",
            cable = vec(o["cable"]),
            cableF = vec(o["cableF"]),
            pivot = vec(o["pivot"]),
            pivotF = vec(o["pivotF"]),
            handle = o.s("handle"),
            pad = o.s("pad"),
            boxX = box[0], boxY = box[1], boxSize = box[2],
            floor = o.b("floor", true),
            props = (o["props"] as? JsonArray)?.map { parseProp(it.jsonObject) } ?: emptyList(),
            frames = o["frames"]!!.jsonArray.map { parseFrame(it.jsonObject, view) },
        )
    }

    private fun parseProp(o: JsonObject) = Prop(
        type = o.s("type") ?: "post",
        x1 = o.f("x1", 0f), x2 = o.f("x2", 0f), y = o.f("y", 0f),
        p1 = vec(o["p1"]), p2 = vec(o["p2"]), p = vec(o["p"]),
        r = o.f("r", 0f), w = o.f("w", 0f),
        x = o.f("x", 0f), top = o.f("top", 10f), h = o.f("h", 0f),
        dark = o.b("dark", false), front = o.b("front", false),
    )

    private fun parseFrame(o: JsonObject, view: AnimView): Pose {
        val hip = vec(o["hip"]) ?: Vec(50f, 44.9f)
        val torso = o.f("torso", 180f)
        val armN = parseLimb(o["armN"]!!)
        val legN = parseLimb(o["legN"]!!)
        return Pose(
            hip = hip,
            torso = torso,
            head = o.f("head", torso),
            ts = o.f("ts", 1f),
            armN = armN,
            armF = o["armF"]?.let { parseLimb(it) } ?: deriveFar(armN, view, hip, torso),
            legN = legN,
            legF = o["legF"]?.let { parseLimb(it) } ?: deriveFar(legN, view, hip, torso),
        )
    }

    private fun parseLimb(el: JsonElement): Limb {
        if (el is JsonArray) {
            return Limb(ik = false, a0 = el[0].f(), a1 = el[1].f(), a2 = el.getOrNull(2)?.f() ?: 90f)
        }
        val o = el.jsonObject
        val scales = (o["s"] as? JsonArray)?.map { it.f() } ?: listOf(1f, 1f)
        val ik = vec(o["ik"])
        if (ik != null) {
            return Limb(ik = true, target = ik, bend = o.f("bend", 1f), a2 = o.f("foot", 90f), s0 = scales[0], s1 = scales[1])
        }
        val a = o["a"]!!.jsonArray
        return Limb(ik = false, a0 = a[0].f(), a1 = a[1].f(), a2 = a.getOrNull(2)?.f() ?: 90f, s0 = scales[0], s1 = scales[1])
    }

    private fun deriveFar(n: Limb, view: AnimView, hip: Vec, torso: Float): Limb {
        if (!n.ik) return n
        return if (view == AnimView.SIDE) n.copy(target = n.target + DEPTH)
        else n.copy(target = reflect(n.target, hip, dirOf(torso)), bend = -n.bend)
    }
}
