package com.gymfit.app.anim

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Body segment lengths of the mannequin, in world units (standing height ~85). */
object Body {
    const val TORSO = 26f
    const val NECK = 3.2f
    const val HEAD_R = 5.4f
    const val UPPER_ARM = 15f
    const val FOREARM = 13.5f
    const val THIGH = 21f
    const val SHIN = 20.5f
    const val SHOULDER_INSET = 2.2f
    const val SHOULDER_HALF = 7.0f
    const val HIP_HALF = 4.2f
    const val FLOOR = 89f
}

enum class Side { N, F }

/** Solved joint positions for one frame. */
class Joints(
    val view: AnimView,
    val hip: Vec,
    val neck: Vec,
    val head: Vec,
    val headDir: Vec,
    /** Unit vector hip -> neck. */
    val td: Vec,
    /** Anterior (chest-facing) normal of the torso in side view. */
    val front: Vec,
    /** Left-to-right axis across the torso in front/back view. */
    val perp: Vec,
    val ts: Float,
    private val shoulders: Array<Vec>,
    private val hips: Array<Vec>,
    private val elbows: Array<Vec>,
    private val hands: Array<Vec>,
    private val knees: Array<Vec>,
    private val ankles: Array<Vec>,
    private val feet: FloatArray,
) {
    fun shoulder(s: Side) = shoulders[s.ordinal]
    fun hipJoint(s: Side) = hips[s.ordinal]
    fun elbow(s: Side) = elbows[s.ordinal]
    fun hand(s: Side) = hands[s.ordinal]
    fun knee(s: Side) = knees[s.ordinal]
    fun ankle(s: Side) = ankles[s.ordinal]
    fun footAngle(s: Side) = feet[s.ordinal]
}

object PoseSolver {

    private fun limbDir(angle: Float, side: Side, view: AnimView, tilt: Float): Vec = when {
        view == AnimView.SIDE -> dirOf(angle)
        side == Side.N -> dirOf(tilt - angle)
        else -> dirOf(tilt + angle)
    }

    /** Two-bone inverse kinematics; returns (middle joint, end effector). */
    private fun ik2(root: Vec, target: Vec, l1: Float, l2: Float, bend: Float): Pair<Vec, Vec> {
        val d0 = target - root
        val d = d0.length.coerceIn(abs(l1 - l2) + 0.01f, l1 + l2 - 0.001f)
        val base = atan2(d0.y, d0.x)
        val cosA = ((l1 * l1 + d * d - l2 * l2) / (2f * l1 * d)).coerceIn(-1f, 1f)
        val ang = base + bend * acos(cosA)
        val mid = root + Vec(cos(ang) * l1, sin(ang) * l1)
        val end = root + Vec(cos(base) * d, sin(base) * d)
        return mid to end
    }

    private fun solveLimb(root: Vec, limb: Limb, l1: Float, l2: Float, side: Side, view: AnimView, tilt: Float): Pair<Vec, Vec> {
        if (limb.ik) return ik2(root, limb.target, l1 * limb.s0, l2 * limb.s1, limb.bend)
        val mid = root + limbDir(limb.a0, side, view, tilt) * (l1 * limb.s0)
        val end = mid + limbDir(limb.a1, side, view, tilt) * (l2 * limb.s1)
        return mid to end
    }

    fun solve(p: Pose, view: AnimView): Joints {
        val td = dirOf(p.torso)
        val tl = Body.TORSO * p.ts
        val neck = p.hip + td * tl
        val shoulderCenter = p.hip + td * (tl - Body.SHOULDER_INSET * p.ts)
        val headDir = dirOf(p.head)
        val head = neck + headDir * (Body.NECK + Body.HEAD_R)
        val front = Vec(-td.y, td.x)
        val perp = Vec(-td.y, td.x)

        val shoulders: Array<Vec>
        val hips: Array<Vec>
        if (view == AnimView.SIDE) {
            shoulders = arrayOf(shoulderCenter, shoulderCenter + AnimationParser.DEPTH)
            hips = arrayOf(p.hip, p.hip + AnimationParser.DEPTH)
        } else {
            shoulders = arrayOf(shoulderCenter - perp * Body.SHOULDER_HALF, shoulderCenter + perp * Body.SHOULDER_HALF)
            hips = arrayOf(p.hip - perp * Body.HIP_HALF, p.hip + perp * Body.HIP_HALF)
        }
        val tilt = p.torso - 180f
        val (elbowN, handN) = solveLimb(shoulders[0], p.armN, Body.UPPER_ARM, Body.FOREARM, Side.N, view, tilt)
        val (elbowF, handF) = solveLimb(shoulders[1], p.armF, Body.UPPER_ARM, Body.FOREARM, Side.F, view, tilt)
        val (kneeN, ankleN) = solveLimb(hips[0], p.legN, Body.THIGH, Body.SHIN, Side.N, view, tilt)
        val (kneeF, ankleF) = solveLimb(hips[1], p.legF, Body.THIGH, Body.SHIN, Side.F, view, tilt)

        return Joints(
            view = view, hip = p.hip, neck = neck, head = head, headDir = headDir, td = td,
            front = front, perp = perp, ts = p.ts,
            shoulders = shoulders, hips = hips,
            elbows = arrayOf(elbowN, elbowF), hands = arrayOf(handN, handF),
            knees = arrayOf(kneeN, kneeF), ankles = arrayOf(ankleN, ankleF),
            feet = floatArrayOf(p.legN.a2, p.legF.a2),
        )
    }
}
