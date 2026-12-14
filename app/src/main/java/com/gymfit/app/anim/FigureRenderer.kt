package com.gymfit.app.anim

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.gymfit.app.data.model.Equipment
import com.gymfit.app.data.model.Muscle
import kotlin.math.atan2
import kotlin.math.max

data class FigureColors(
    val body: Color,
    val bodyFar: Color,
    val primary: Color,
    val secondary: Color,
    val metal: Color,
    val metalDark: Color,
    val plate: Color,
    val plateInner: Color,
    val pad: Color,
    val floor: Color,
    val cable: Color,
)

data class MuscleHighlight(val primary: Set<Muscle>, val secondary: Set<Muscle>) {
    fun colorOf(m: Muscle, c: FigureColors): Color? = when (m) {
        in primary -> c.primary
        in secondary -> c.secondary
        else -> null
    }

    companion object {
        val None = MuscleHighlight(emptySet(), emptySet())
    }
}

private enum class Seg { TORSO, UPPER_ARM, FOREARM, THIGH, SHIN }

/** Side-view overlay: segment, side (+1 front, -1 back, 0 centre), fraction range, offset & radius factors. */
private class Overlay(val seg: Seg, val sign: Int, val f0: Float, val f1: Float, val off: Float, val rf: Float)

private val SIDE_OVERLAYS: Map<Muscle, List<Overlay>> = mapOf(
    Muscle.CHEST to listOf(Overlay(Seg.TORSO, 1, .58f, .9f, .5f, .55f)),
    Muscle.ABS to listOf(Overlay(Seg.TORSO, 1, .1f, .52f, .55f, .45f)),
    Muscle.OBLIQUES to listOf(Overlay(Seg.TORSO, 0, .12f, .5f, 0f, .42f)),
    Muscle.LATS to listOf(Overlay(Seg.TORSO, -1, .42f, .86f, .45f, .55f)),
    Muscle.UPPER_BACK to listOf(Overlay(Seg.TORSO, -1, .7f, .97f, .45f, .52f)),
    Muscle.TRAPS to listOf(Overlay(Seg.TORSO, -1, .9f, 1.06f, .35f, .5f)),
    Muscle.LOWER_BACK to listOf(Overlay(Seg.TORSO, -1, .04f, .42f, .5f, .45f)),
    Muscle.BICEPS to listOf(Overlay(Seg.UPPER_ARM, 1, .18f, .88f, .42f, .62f)),
    Muscle.TRICEPS to listOf(Overlay(Seg.UPPER_ARM, -1, .12f, .88f, .42f, .62f)),
    Muscle.FOREARMS to listOf(Overlay(Seg.FOREARM, 0, .06f, .7f, 0f, .8f)),
    Muscle.QUADS to listOf(Overlay(Seg.THIGH, 1, .12f, .9f, .38f, .66f)),
    Muscle.HAMSTRINGS to listOf(Overlay(Seg.THIGH, -1, .2f, .92f, .4f, .6f)),
    Muscle.GLUTES to listOf(Overlay(Seg.THIGH, -1, -.06f, .2f, .5f, .78f)),
    Muscle.ADDUCTORS to listOf(Overlay(Seg.THIGH, 0, .1f, .55f, 0f, .45f)),
    Muscle.ABDUCTORS to listOf(Overlay(Seg.THIGH, 0, -.04f, .22f, 0f, .62f)),
    Muscle.CALVES to listOf(Overlay(Seg.SHIN, -1, .08f, .55f, .45f, .7f)),
)
private val DELT_SIGN = mapOf(Muscle.FRONT_DELTS to 1, Muscle.SIDE_DELTS to 0, Muscle.REAR_DELTS to -1)

/** Front/back torso overlays: (u across, v along, radius u, radius v) in torso-local units. */
private val FRONT_TORSO: Map<Muscle, List<FloatArray>> = mapOf(
    Muscle.CHEST to listOf(floatArrayOf(-.45f, .78f, 3.3f, 2.6f), floatArrayOf(.45f, .78f, 3.3f, 2.6f)),
    Muscle.ABS to listOf(floatArrayOf(0f, .36f, 2.4f, 5.2f)),
    Muscle.OBLIQUES to listOf(floatArrayOf(-.68f, .3f, 1.6f, 3.6f), floatArrayOf(.68f, .3f, 1.6f, 3.6f)),
    Muscle.LATS to listOf(floatArrayOf(-.82f, .62f, 1.6f, 4.2f), floatArrayOf(.82f, .62f, 1.6f, 4.2f)),
    Muscle.TRAPS to listOf(floatArrayOf(0f, .99f, 4.2f, 1.6f)),
)
private val BACK_TORSO: Map<Muscle, List<FloatArray>> = mapOf(
    Muscle.TRAPS to listOf(floatArrayOf(0f, .9f, 3.6f, 3.2f)),
    Muscle.UPPER_BACK to listOf(floatArrayOf(-.42f, .74f, 2.4f, 2.8f), floatArrayOf(.42f, .74f, 2.4f, 2.8f)),
    Muscle.LATS to listOf(floatArrayOf(-.62f, .55f, 2.4f, 4.6f), floatArrayOf(.62f, .55f, 2.4f, 4.6f)),
    Muscle.LOWER_BACK to listOf(floatArrayOf(-.2f, .2f, 1.4f, 4.0f), floatArrayOf(.2f, .2f, 1.4f, 4.0f)),
    Muscle.GLUTES to listOf(floatArrayOf(-.4f, -.06f, 3.1f, 3.0f), floatArrayOf(.4f, -.06f, 3.1f, 3.0f)),
)

private object R {
    const val TORSO_HIP = 4.6f
    const val TORSO_CHEST = 5.1f
    const val TORSO_NECK = 3.4f
    const val NECK = 1.9f
    const val UPPER_ARM = 2.35f
    const val FOREARM = 1.95f
    const val HAND = 1.7f
    const val THIGH = 3.5f
    const val KNEE = 2.7f
    const val SHIN = 2.5f
    const val FOOT = 1.35f
}

private fun Vec.o() = Offset(x, y)

/**
 * Draws one frame of an exercise animation into the current DrawScope,
 * scaled so the animation's camera box fills the smaller canvas dimension.
 */
fun DrawScope.drawFigure(
    anim: ExerciseAnim,
    pose: Pose,
    equipment: Equipment,
    highlight: MuscleHighlight,
    colors: FigureColors,
) {
    val j = PoseSolver.solve(pose, anim.view)
    val scale = size.minDimension / anim.boxSize
    val dx = (size.width - anim.boxSize * scale) / 2f - anim.boxX * scale
    val dy = (size.height - anim.boxSize * scale) / 2f - anim.boxY * scale
    withTransform({
        translate(dx, dy)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        FigurePainter(this, anim, j, equipment, highlight, colors).paint()
    }
}

private class FigurePainter(
    val d: DrawScope,
    val anim: ExerciseAnim,
    val j: Joints,
    val equipment: Equipment,
    val hl: MuscleHighlight,
    val c: FigureColors,
) {
    val side = j.view == AnimView.SIDE
    val barbellLike = equipment == Equipment.BARBELL || equipment == Equipment.EZ_BAR || equipment == Equipment.SMITH

    fun paint() {
        if (anim.floor) line(Vec(anim.boxX + 2, Body.FLOOR + 0.8f), Vec(anim.boxX + anim.boxSize - 2, Body.FLOOR + 0.8f), 1.2f, c.floor)
        anim.props.filter { !it.front }.forEach { prop(it) }
        implementBack()
        if (side) {
            arm(Side.F, c.bodyFar, 0.7f)
            leg(Side.F, c.bodyFar, 0.7f)
            torsoSide()
            head()
            leg(Side.N, c.body, 1f)
            val gripHands = anim.grip == "hands"
            if (gripHands && barbellLike) implementFront()
            anim.props.filter { it.front }.forEach { prop(it) }
            arm(Side.N, c.body, 1f)
            if (!(gripHands && barbellLike)) implementFront()
        } else {
            leg(Side.N, c.body, 1f)
            leg(Side.F, c.body, 1f)
            torsoFront()
            head()
            anim.props.filter { it.front }.forEach { prop(it) }
            arm(Side.N, c.body, 1f)
            arm(Side.F, c.body, 1f)
            implementFront()
        }
    }

    // ---------------------------------------------------------------- primitives
    fun circle(p: Vec, r: Float, color: Color) = d.drawCircle(color, r, p.o())

    fun line(a: Vec, b: Vec, w: Float, color: Color) =
        d.drawLine(color, a.o(), b.o(), strokeWidth = w, cap = StrokeCap.Round)

    fun capsule(a: Vec, b: Vec, r1: Float, r2: Float, color: Color) {
        val dir = (b - a).normalized()
        val n = Vec(-dir.y, dir.x)
        val path = Path().apply {
            moveTo(a.x + n.x * r1, a.y + n.y * r1)
            lineTo(b.x + n.x * r2, b.y + n.y * r2)
            lineTo(b.x - n.x * r2, b.y - n.y * r2)
            lineTo(a.x - n.x * r1, a.y - n.y * r1)
            close()
        }
        d.drawPath(path, color)
        circle(a, r1, color)
        circle(b, r2, color)
    }

    fun smoothPath(pts: List<Vec>): Path = Path().apply {
        val n = pts.size
        for (i in 0 until n) {
            val p0 = pts[(i - 1 + n) % n]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % n]
            val p3 = pts[(i + 2) % n]
            if (i == 0) moveTo(p1.x, p1.y)
            cubicTo(
                p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                p2.x, p2.y,
            )
        }
        close()
    }

    // ---------------------------------------------------------------- body
    fun segment(s: Seg, sd: Side): Triple<Vec, Vec, Float> = when (s) {
        Seg.TORSO -> Triple(j.hip, j.neck, R.TORSO_CHEST)
        Seg.UPPER_ARM -> Triple(j.shoulder(sd), j.elbow(sd), R.UPPER_ARM)
        Seg.FOREARM -> Triple(j.elbow(sd), j.hand(sd), R.FOREARM)
        Seg.THIGH -> Triple(j.hipJoint(sd), j.knee(sd), R.THIGH)
        Seg.SHIN -> Triple(j.knee(sd), j.ankle(sd), R.SHIN)
    }

    fun sideOverlays(s: Seg, sd: Side, alpha: Float) {
        for ((muscle, list) in SIDE_OVERLAYS) {
            val col = hl.colorOf(muscle, c) ?: continue
            for (ov in list) {
                if (ov.seg != s) continue
                val (a, b, r) = segment(s, sd)
                val dir = (b - a).normalized()
                val ant = if (s == Seg.TORSO) Vec(-dir.y, dir.x) else Vec(dir.y, -dir.x)
                val off = ant * (ov.sign * ov.off * r)
                capsule(lerp(a, b, ov.f0) + off, lerp(a, b, ov.f1) + off, r * ov.rf, r * ov.rf, col.copy(alpha = alpha))
            }
        }
    }

    fun deltOverlay(sd: Side, alpha: Float) {
        val sh = j.shoulder(sd)
        val dir = (j.elbow(sd) - sh).normalized()
        val ant = Vec(dir.y, -dir.x)
        for ((muscle, sign) in DELT_SIGN) {
            val col = hl.colorOf(muscle, c) ?: continue
            circle(sh + dir * 1.4f + ant * (sign * 1.5f), 2.6f, col.copy(alpha = alpha))
        }
    }

    fun frontLimbOverlays(sd: Side, isArm: Boolean) {
        val back = j.view == AnimView.BACK
        if (isArm) {
            val sh = j.shoulder(sd); val el = j.elbow(sd); val hd = j.hand(sd)
            hl.colorOf(if (back) Muscle.TRICEPS else Muscle.BICEPS, c)?.let {
                capsule(lerp(sh, el, .25f), lerp(sh, el, .85f), R.UPPER_ARM * .7f, R.UPPER_ARM * .6f, it)
            }
            hl.colorOf(Muscle.FOREARMS, c)?.let { capsule(lerp(el, hd, .08f), lerp(el, hd, .7f), R.FOREARM * .75f, R.FOREARM * .6f, it) }
            val delts = if (back) listOf(Muscle.REAR_DELTS, Muscle.SIDE_DELTS) else listOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS)
            delts.firstNotNullOfOrNull { hl.colorOf(it, c) }?.let { circle(sh + (el - sh).normalized() * 1.2f, 2.9f, it) }
        } else {
            val hp = j.hipJoint(sd); val kn = j.knee(sd); val an = j.ankle(sd)
            val upper = if (back) listOf(Muscle.HAMSTRINGS, Muscle.ADDUCTORS) else listOf(Muscle.QUADS, Muscle.ADDUCTORS)
            upper.firstNotNullOfOrNull { hl.colorOf(it, c) }?.let {
                capsule(lerp(hp, kn, .15f), lerp(hp, kn, .88f), R.THIGH * .68f, R.THIGH * .55f, it)
            }
            hl.colorOf(Muscle.ABDUCTORS, c)?.let {
                val s = if (sd == Side.N) -1f else 1f
                capsule(hp + j.perp * (s * 2f), lerp(hp, kn, .35f) + j.perp * (s * 1.6f), 1.8f, 1.4f, it)
            }
            hl.colorOf(Muscle.CALVES, c)?.let { capsule(lerp(kn, an, .1f), lerp(kn, an, .55f), R.SHIN * .8f, R.SHIN * .6f, it) }
        }
    }

    fun foot(sd: Side, col: Color) {
        val ank = j.ankle(sd)
        if (side) {
            val fd = dirOf(j.footAngle(sd))
            val fdown = Vec(-fd.y, fd.x)
            capsule(ank + fd * -1.8f + fdown * 1.35f, ank + fd * 6.2f + fdown * 1.35f, R.FOOT, R.FOOT * .85f, col)
        } else {
            val s = if (sd == Side.N) -1f else 1f
            val down = j.td * -1f
            capsule(ank, ank + j.perp * (s * 1.2f) + down * 1.6f, R.FOOT * 1.15f, R.FOOT * 1.1f, col)
        }
    }

    fun leg(sd: Side, col: Color, alpha: Float) {
        capsule(j.hipJoint(sd), j.knee(sd), R.THIGH, R.KNEE, col)
        capsule(j.knee(sd), j.ankle(sd), R.KNEE * .95f, R.SHIN * .72f, col)
        foot(sd, col)
        if (side) {
            sideOverlays(Seg.THIGH, sd, alpha)
            sideOverlays(Seg.SHIN, sd, alpha)
        } else frontLimbOverlays(sd, isArm = false)
    }

    fun arm(sd: Side, col: Color, alpha: Float) {
        capsule(j.shoulder(sd), j.elbow(sd), R.UPPER_ARM * 1.08f, R.UPPER_ARM * .9f, col)
        capsule(j.elbow(sd), j.hand(sd), R.FOREARM, R.FOREARM * .8f, col)
        circle(j.hand(sd), R.HAND, col)
        if (side) {
            sideOverlays(Seg.UPPER_ARM, sd, alpha)
            sideOverlays(Seg.FOREARM, sd, alpha)
            deltOverlay(sd, alpha)
        } else frontLimbOverlays(sd, isArm = true)
    }

    fun torsoSide() {
        val chest = lerp(j.hip, j.neck, .72f)
        capsule(j.hip, chest, R.TORSO_HIP, R.TORSO_CHEST, c.body)
        capsule(chest, j.neck, R.TORSO_CHEST, R.TORSO_NECK, c.body)
        sideOverlays(Seg.TORSO, Side.N, 1f)
    }

    fun torsoFront() {
        val contour = listOf(0f to 5.6f, .35f to 5.0f, .72f to 7.4f, .9f to 8.1f, 1f to 3.6f)
        val tl = (j.neck - j.hip).length
        val pts = ArrayList<Vec>()
        for ((f, w) in contour) pts += j.hip + j.td * (f * tl) + j.perp * -w
        for ((f, w) in contour.reversed()) pts += j.hip + j.td * (f * tl) + j.perp * w
        d.drawPath(smoothPath(pts), c.body)

        val map = if (j.view == AnimView.BACK) BACK_TORSO else FRONT_TORSO
        val angle = Math.toDegrees(atan2(j.td.y, j.td.x).toDouble()).toFloat() + 90f
        for ((muscle, ellipses) in map) {
            val col = hl.colorOf(muscle, c) ?: continue
            for (e in ellipses) {
                val p = j.hip + j.td * (e[1] * tl) + j.perp * (e[0] * 7f)
                val rv = e[3] * max(.45f, j.ts)
                d.rotate(angle, pivot = p.o()) {
                    drawOval(col, topLeft = Offset(p.x - e[2], p.y - rv), size = Size(e[2] * 2, rv * 2))
                }
            }
        }
    }

    fun head() {
        capsule(lerp(j.hip, j.neck, .9f), j.neck + j.headDir * 2.6f, R.NECK, R.NECK, c.body)
        circle(j.head, Body.HEAD_R, c.body)
        if (side) {
            val fwd = Vec(-j.headDir.y, j.headDir.x)
            circle(j.head + fwd * (Body.HEAD_R - .6f), 1.1f, c.body)
        }
    }

    // ---------------------------------------------------------------- props & implements
    fun prop(p: Prop) {
        when (p.type) {
            "bench" -> {
                line(Vec(p.x1 + 3, p.y + 1.5f), Vec(p.x1 + 3, Body.FLOOR), 1.4f, c.metalDark)
                line(Vec(p.x2 - 3, p.y + 1.5f), Vec(p.x2 - 3, Body.FLOOR), 1.4f, c.metalDark)
                line(Vec(p.x1, p.y + 1.4f), Vec(p.x2, p.y + 1.4f), 2.8f, c.pad)
            }
            "pad" -> if (p.p1 != null && p.p2 != null) line(p.p1, p.p2, if (p.w > 0) p.w else 2.8f, c.pad)
            "post" -> if (p.p1 != null && p.p2 != null) line(p.p1, p.p2, if (p.w > 0) p.w else 1.3f, if (p.dark) c.metalDark else c.metal)
            "bar" -> p.p?.let { circle(it, if (p.r > 0) p.r else 1.3f, c.metal) }
            "disc" -> p.p?.let { circle(it, if (p.r > 0) p.r else 2f, if (p.dark) c.metalDark else c.pad) }
            "box" -> d.drawRect(if (p.dark) c.metalDark else c.pad, topLeft = Offset(p.x, p.y), size = Size(p.w, p.h))
            "stack" -> {
                val x = p.x
                line(Vec(x - 2.6f, p.top), Vec(x - 2.6f, Body.FLOOR), 1.1f, c.metalDark)
                line(Vec(x + 2.6f, p.top), Vec(x + 2.6f, Body.FLOOR), 1.1f, c.metalDark)
                line(Vec(x - 4f, p.top), Vec(x + 4f, p.top), 1.4f, c.metalDark)
                for (i in 0 until 6) {
                    d.drawRect(c.plate, topLeft = Offset(x - 2.3f, Body.FLOOR - 3 - i * 2.2f), size = Size(4.6f, 1.8f))
                }
            }
        }
    }

    fun farAnchor(n: Vec, explicit: Vec?): Vec = explicit ?: if (side) n + AnimationParser.DEPTH else reflect(n, j.hip, j.td)

    fun implementBack() {
        val g = anim.grip
        if (g == "none" || equipment == Equipment.BODYWEIGHT) return
        val cable = anim.cable
        if (equipment == Equipment.CABLE && cable != null) {
            val sides = if (g == "handN") listOf(Side.N) else listOf(Side.N, Side.F)
            for (s in sides) {
                val a = if (s == Side.N) cable else farAnchor(cable, anim.cableF)
                line(a, j.hand(s), .5f, c.cable)
                circle(a, 1.6f, c.metalDark)
            }
        }
        val pivot = anim.pivot
        if (equipment == Equipment.MACHINE && pivot != null && (g == "hands" || g == "handN")) {
            val list = if (side) listOf(Side.N to pivot) else listOf(Side.N to pivot, Side.F to farAnchor(pivot, anim.pivotF))
            for ((s, pv) in list) {
                line(pv, j.hand(s), 2f, c.metalDark)
                circle(pv, 1.8f, c.metal)
            }
        }
        if (side && (equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL) && g == "hands") dumbbellSide(j.hand(Side.F), true)
    }

    fun dumbbellSide(p: Vec, far: Boolean) {
        circle(p, 3.3f, if (far) c.plate.copy(alpha = .75f) else c.plate)
        circle(p, 1f, c.metal)
    }

    fun barbellSide(p: Vec, small: Boolean) {
        circle(p, if (small) 6f else 9f, c.plate)
        circle(p, if (small) 4.2f else 6.8f, c.plateInner)
        circle(p, 1.1f, c.metal)
    }

    fun implementFront() {
        val g = anim.grip
        if (g == "none") return
        if (g == "feet") {
            for (s in listOf(Side.F, Side.N)) {
                val fd = dirOf(j.footAngle(s))
                val fdown = Vec(-fd.y, fd.x)
                val ank = j.ankle(s)
                line(ank + fd * -5f + fdown * 3.2f, ank + fd * 11f + fdown * 3.2f, 2.2f, c.metalDark)
            }
            anim.pivot?.let { line(it, j.ankle(Side.N) + dirOf(j.footAngle(Side.N)) * 3f, 1.6f, c.metal) }
            return
        }
        if (g == "ankles" || g == "knees" || g == "shoulders") {
            val sides = if (side) listOf(Side.N) else listOf(Side.N, Side.F)
            for (s in sides) {
                val pt = when (g) {
                    "ankles" -> {
                        val kn = j.knee(s); val an = j.ankle(s)
                        val dir = (an - kn).normalized()
                        val ant = Vec(dir.y, -dir.x)
                        lerp(kn, an, .88f) + ant * ((if (anim.pad == "back") -1f else 1f) * 3.6f)
                    }
                    "knees" -> if (side) lerp(j.hipJoint(s), j.knee(s), .85f) + Vec(0f, -4.2f)
                    else j.knee(s) + j.perp * ((if (s == Side.N) -1f else 1f) * (if (anim.pad == "inner") -3.2f else 3.4f))
                    else -> j.shoulder(s) + j.td * 3.2f
                }
                anim.pivot?.let { pv0 ->
                    val pv = if (s == Side.N || side) pv0 else farAnchor(pv0, anim.pivotF)
                    line(pv, pt, 1.8f, c.metalDark)
                    circle(pv, 1.6f, c.metal)
                }
                circle(pt, 2.4f, c.pad)
            }
            return
        }
        if (equipment == Equipment.BODYWEIGHT) return
        val pos = when (g) {
            "back" -> j.shoulder(Side.N) + j.front * -2.6f + j.td * .9f
            "chest" -> lerp(j.hand(Side.N), j.hand(Side.F), .5f)
            "hips" -> j.hip + j.front * 6.5f
            else -> j.hand(Side.N)
        }
        when (equipment) {
            Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH -> {
                if (side) {
                    if (equipment == Equipment.SMITH) line(Vec(pos.x + 1.2f, 4f), Vec(pos.x + 1.2f, Body.FLOOR), 1f, c.metalDark)
                    barbellSide(pos, equipment == Equipment.EZ_BAR)
                } else {
                    val a = if (g == "hands") j.hand(Side.N) else pos - j.perp * 6f
                    val b = if (g == "hands") j.hand(Side.F) else pos + j.perp * 6f
                    val dir = (b - a).normalized()
                    val n = Vec(-dir.y, dir.x)
                    val e1 = a - dir * 9f
                    val e2 = b + dir * 9f
                    line(e1, e2, 1.1f, c.metal)
                    for (e in listOf(e1, e2)) line(e + n * -6.5f, e + n * 6.5f, 2.6f, c.plate)
                    if (equipment == Equipment.SMITH) {
                        line(Vec(e1.x + 1, 4f), Vec(e1.x + 1, Body.FLOOR), 1f, c.metalDark)
                        line(Vec(e2.x - 1, 4f), Vec(e2.x - 1, Body.FLOOR), 1f, c.metalDark)
                    }
                }
            }
            Equipment.DUMBBELL, Equipment.KETTLEBELL -> {
                if (g == "chest") {
                    line(pos + Vec(0f, -3f), pos + Vec(0f, 3f), 1.2f, c.metal)
                    line(pos + Vec(-2.6f, -3.4f), pos + Vec(2.6f, -3.4f), 2.2f, c.plate)
                    line(pos + Vec(-2.6f, 3.4f), pos + Vec(2.6f, 3.4f), 2.2f, c.plate)
                } else if (side) {
                    dumbbellSide(j.hand(Side.N), false)
                } else {
                    val sides = if (g == "handN") listOf(Side.N) else listOf(Side.N, Side.F)
                    for (s in sides) {
                        val h = j.hand(s)
                        val dir = (h - j.elbow(s)).normalized()
                        val n = Vec(-dir.y, dir.x)
                        line(h + n * -3f, h + n * 3f, 1f, c.metal)
                        line(h + n * -3.2f + dir * -2f, h + n * -3.2f + dir * 2f, 2f, c.plate)
                        line(h + n * 3.2f + dir * -2f, h + n * 3.2f + dir * 2f, 2f, c.plate)
                    }
                }
            }
            Equipment.CABLE, Equipment.MACHINE -> {
                if (!side && anim.handle == "bar") {
                    val dir = (j.hand(Side.F) - j.hand(Side.N)).normalized()
                    line(j.hand(Side.N) - dir * 4f, j.hand(Side.F) + dir * 4f, 1.3f, c.metal)
                }
                val sides = if (side || g == "handN") listOf(Side.N) else listOf(Side.N, Side.F)
                for (s in sides) circle(j.hand(s), 1.4f, c.metalDark)
            }
            Equipment.PLATE -> {
                // A weight plate held at both edges, face toward the camera in front view.
                val p = lerp(j.hand(Side.N), j.hand(Side.F), .5f)
                circle(p, 4.2f, c.plate)
                circle(p, 1f, c.metal)
            }
            Equipment.AB_WHEEL -> {
                val p = lerp(j.hand(Side.N), j.hand(Side.F), .5f) + Vec(0f, 1.2f)
                circle(p, 3.6f, c.plate)
                circle(p, 1f, c.metal)
            }
            Equipment.BODYWEIGHT -> Unit
        }
    }
}
