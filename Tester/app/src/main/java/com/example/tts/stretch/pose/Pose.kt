package com.example.tts.stretch.pose

import kotlin.math.sqrt

/** Pose joints the stretch judges use. Left/right are the person's own (anatomical), as the detector labels them. */
enum class Joint {
    NOSE, LEFT_EYE, RIGHT_EYE, LEFT_EAR, RIGHT_EAR,
    LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST,
    LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE,
    /** Rough hand points (the detector's pinky / index / thumb knuckles), not finger joints. */
    LEFT_PINKY, RIGHT_PINKY, LEFT_INDEX, RIGHT_INDEX, LEFT_THUMB, RIGHT_THUMB,
}

/**
 * Image-space point (y grows downward). [z] is the detector's depth estimate, roughly in the same pixel scale, larger =
 * further from the camera, measured from the hip midpoint; coarse, so judges only use it for front/back direction.
 * [length] and [dot] are 2D.
 */
data class JointPoint(val x: Double, val y: Double, val z: Double = 0.0) {
    operator fun minus(o: JointPoint) = JointPoint(x - o.x, y - o.y, z - o.z)
    fun length() = sqrt(x * x + y * y)
    fun dot(o: JointPoint) = x * o.x + y * o.y
}

/**
 * Steadies detector output: a joint dropped for a moment (busy background, motion blur) keeps its last position for
 * [memoryMs], and each new detection is eased toward by [smoothing] (1 = no smoothing). Keypoints jitter by a few
 * pixels per frame; this costs ~0.1–0.2 s of lag, nothing for slow stretches.
 */
class JointTracker(private val memoryMs: Long = 500, private val smoothing: Double = 0.5) {
    private val lastSeen = mutableMapOf<Joint, Pair<Long, JointPoint>>()

    fun update(timeMs: Long, detected: Map<Joint, JointPoint>): Map<Joint, JointPoint> {
        for ((joint, point) in detected) {
            // A joint seen recently is eased toward its new position; one that was gone longer starts fresh.
            val prev = lastSeen[joint]?.takeIf { (seenAt, _) -> timeMs - seenAt <= memoryMs }?.second
            val eased = prev?.let {
                JointPoint(
                    it.x + smoothing * (point.x - it.x),
                    it.y + smoothing * (point.y - it.y),
                    it.z + smoothing * (point.z - it.z),
                )
            } ?: point
            lastSeen[joint] = timeMs to eased
        }
        return lastSeen.filterValues { (seenAt, _) -> timeMs - seenAt <= memoryMs }.mapValues { it.value.second }
    }
}

/** Geometry shared by the judges. Every function expects the joints it reads to be present. */
object PoseGeometry {
    fun mid(a: JointPoint, b: JointPoint) = JointPoint((a.x + b.x) / 2, (a.y + b.y) / 2, (a.z + b.z) / 2)

    fun shoulderMid(j: Map<Joint, JointPoint>) = mid(j.getValue(Joint.LEFT_SHOULDER), j.getValue(Joint.RIGHT_SHOULDER))

    fun hipMid(j: Map<Joint, JointPoint>) = mid(j.getValue(Joint.LEFT_HIP), j.getValue(Joint.RIGHT_HIP))

    fun eyeMid(j: Map<Joint, JointPoint>) = mid(j.getValue(Joint.LEFT_EYE), j.getValue(Joint.RIGHT_EYE))

    fun shoulderWidth(j: Map<Joint, JointPoint>) = (j.getValue(Joint.LEFT_SHOULDER) - j.getValue(Joint.RIGHT_SHOULDER)).length()

    fun hipWidth(j: Map<Joint, JointPoint>) = (j.getValue(Joint.LEFT_HIP) - j.getValue(Joint.RIGHT_HIP)).length()

    /** Head tilt toward the person's right shoulder, degrees (eye line vs. horizontal). */
    fun headTiltRight(j: Map<Joint, JointPoint>): Double {
        val l = j.getValue(Joint.LEFT_EYE)
        val r = j.getValue(Joint.RIGHT_EYE)
        return Math.toDegrees(kotlin.math.atan2(r.y - l.y, kotlin.math.abs(l.x - r.x)))
    }

    /** Torso tilt toward the person's left, degrees: hip-midpoint→shoulder-midpoint against the hip line's normal. */
    fun torsoLeanLeft(j: Map<Joint, JointPoint>): Double = leanLeftOf(j, hipMid(j), shoulderMid(j))

    /**
     * Tilt toward the person's left, degrees, of the line [from]→[top], measured against the normal of the hip line
     * (so a phone propped at a slight roll doesn't count as a lean).
     */
    fun leanLeftOf(j: Map<Joint, JointPoint>, from: JointPoint, top: JointPoint): Double {
        val v = top - from
        val left = j.getValue(Joint.LEFT_HIP) - j.getValue(Joint.RIGHT_HIP)
        val leftLen = left.length()
        if (v.length() == 0.0 || leftLen == 0.0) return 0.0
        val sin = (v.dot(left) / leftLen / v.length()).coerceIn(-1.0, 1.0)
        return Math.toDegrees(kotlin.math.asin(sin))
    }

    /** Angle ABC at B, degrees, 0..180. */
    fun angleAt(a: JointPoint, b: JointPoint, c: JointPoint): Double {
        val ba = a - b
        val bc = c - b
        val norm = ba.length() * bc.length()
        if (norm == 0.0) return 0.0
        return Math.toDegrees(kotlin.math.acos((ba.dot(bc) / norm).coerceIn(-1.0, 1.0)))
    }
}
