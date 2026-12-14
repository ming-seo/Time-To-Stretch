package com.example.tts.stretch.routine

import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.pose.Joint
import com.example.tts.stretch.pose.JointPoint
import com.example.tts.stretch.pose.PoseGeometry.angleAt
import com.example.tts.stretch.pose.PoseGeometry.eyeMid
import com.example.tts.stretch.pose.PoseGeometry.headTiltRight
import com.example.tts.stretch.pose.PoseGeometry.hipMid
import com.example.tts.stretch.pose.PoseGeometry.hipWidth
import com.example.tts.stretch.pose.PoseGeometry.leanLeftOf
import com.example.tts.stretch.pose.PoseGeometry.mid
import com.example.tts.stretch.pose.PoseGeometry.shoulderMid
import com.example.tts.stretch.pose.PoseGeometry.shoulderWidth
import kotlin.math.abs

typealias Joints = Map<Joint, JointPoint>

/** How a judge's measure reads on screen. */
enum class MetricUnit { DEGREES, PERCENT, SHOULDER_WIDTHS }

/**
 * One condition a judge applies besides its main measure, for the debug test screen: what it is and whether it holds.
 * [ok] is null when it couldn't be checked (an optional joint out of view) and was let through.
 */
data class JudgeCheck(val label: String, val ok: Boolean?, val detail: String = "")

/**
 * A precondition of a move (hands together, hands above the head...). [check] returns null when the joints it needs
 * are out of view, which lets the move through rather than blocking it on what the camera can't see.
 */
class Gate(val label: String, val check: (now: Joints, base: Joints) -> Pair<Boolean, String>?)

/**
 * Turns one catalog exercise at one intensity (and side) into a single number from 2D pose joints, the way
 * OffiStretch (Adolf et al. 2025) checks a few joint angles / segment positions against a target: the further into the
 * stretch, the larger the number, and the move counts once it reaches [target]. Measures are relative to the user's
 * own neutral pose ([baselineJoints], taken at the start) or normalized by shoulder width, so distance to the phone
 * and body size drop out. [gates] must all hold (or be uncheckable) for the measure to count at all.
 */
class MoveJudge(
    /** Joints that must be in view to judge this move. */
    val required: Set<Joint>,
    /** Joints the measure reads from the neutral baseline. */
    val baselineJoints: Set<Joint>,
    val target: Double,
    val unit: MetricUnit,
    private val gates: List<Gate> = emptyList(),
    private val raw: (now: Joints, base: Joints) -> Double,
) {
    /** The raw measure, or 0 while any gate fails. */
    fun measure(now: Joints, base: Joints): Double =
        if (gates.all { it.check(now, base)?.first != false }) raw(now, base) else 0.0

    /** Each gate's result, for the debug test screen. Joints in [required] must be present. */
    fun explain(now: Joints, base: Joints): List<JudgeCheck> = gates.map { g ->
        val r = g.check(now, base)
        JudgeCheck(g.label, r?.first, r?.second ?: "관절이 안 보여 확인 못 함 (통과로 처리)")
    }

    companion object {
        /**
         * Targets by intensity (LOW, MEDIUM, HIGH). First versions from geometry; tune them on the debug test screen.
         * c14 is lower than geometry says: long sleeves make the detector read the elbow more bent than it is.
         */
        private val TARGETS = mapOf(
            "c01" to doubleArrayOf(0.15, 0.25, 0.35),
            "c02" to doubleArrayOf(12.0, 18.0, 24.0),
            "c04" to doubleArrayOf(0.30, 0.50, 0.70),
            "c05" to doubleArrayOf(0.15, 0.20, 0.25),
            "c06" to doubleArrayOf(0.10, 0.15, 0.20),
            "c07" to doubleArrayOf(0.20, 0.35, 0.50),
            "c08" to doubleArrayOf(0.25, 0.45, 0.55),
            "c09" to doubleArrayOf(0.40, 0.50, 0.40),
            "c11" to doubleArrayOf(0.10, 0.20, 0.30),
            "c14" to doubleArrayOf(100.0, 135.0, 145.0),
            "c21" to doubleArrayOf(8.0, 10.0, 12.0),
            "c22" to doubleArrayOf(0.12, 0.20, 0.28),
            // Same for every level (holding a deep back bend is too hard); the levels differ by hold time only.
            // Any visible bend back counts.
            "c23" to doubleArrayOf(0.02, 0.02, 0.02),
            // Same for every level (bigger circles weren't picked up); the levels differ by repetitions only.
            "c24" to doubleArrayOf(0.05, 0.05, 0.05),
            "c27" to doubleArrayOf(0.15, 0.25, 0.35),
            "c28" to doubleArrayOf(0.20, 0.35, 0.50),
            "c29" to doubleArrayOf(0.20, 0.35, 0.45),
            "c30" to doubleArrayOf(0.30, 0.60, 0.80),
            "c31" to doubleArrayOf(0.60, 0.90, 1.10),
            "c36" to doubleArrayOf(0.15, 0.25, 0.30),
            "c37" to doubleArrayOf(0.30, 0.50, 0.70),
        )

        /** What each judge's main number is, for the debug test screen. */
        val MEASURE_LABELS = mapOf(
            "c01" to "코가 어깨선 쪽으로 내려간 정도",
            "c02" to "눈 선이 그쪽으로 기운 각도",
            "c04" to "코가 눈 높이 쪽으로 올라간 정도(고개 젖힘)",
            "c05" to "코가 오른쪽으로 간 거리 (한 바퀴에 한 번)",
            "c06" to "어깨→눈 거리가 줄어든 정도",
            "c07" to "팔꿈치 높이 (어깨 아래 0.3에서 0)",
            "c08" to "손목이 몸 가운데를 넘어간 거리",
            "c09" to "하는 쪽 팔꿈치가 어깨선 위로 올라간 높이",
            "c11" to "팔꿈치가 어깨보다 뒤로 간 깊이(z)",
            "c14" to "덜 펴진 쪽 팔꿈치 각도",
            "c21" to "엉덩이→든 손 선이 반대쪽으로 기운 각도",
            "c22" to "어깨폭이 엉덩이폭보다 좁아진 정도",
            "c23" to "상체(어깨~엉덩이)가 짧아 보이는 정도",
            "c24" to "엉덩이가 무릎보다 오른쪽으로 간 거리 (한 바퀴에 한 번)",
            "c27" to "상체(어깨~엉덩이)가 짧아 보이는 정도",
            "c28" to "상체(어깨~엉덩이)가 짧아 보이는 정도",
            "c29" to "상체(어깨~엉덩이)가 짧아 보이는 정도",
            "c30" to "하는 쪽 무릎이 반대 무릎보다 올라간 높이",
            "c31" to "하는 쪽 발목이 반대 발목보다 올라간 높이",
            "c36" to "하는 쪽 어깨가 반대 어깨보다 내려간 정도",
            "c37" to "엉덩이가 내려간 높이",
        )

        private val SHOULDERS = setOf(Joint.LEFT_SHOULDER, Joint.RIGHT_SHOULDER)
        private val HIPS = setOf(Joint.LEFT_HIP, Joint.RIGHT_HIP)
        private val EYES = setOf(Joint.LEFT_EYE, Joint.RIGHT_EYE)
        private val ELBOWS = setOf(Joint.LEFT_ELBOW, Joint.RIGHT_ELBOW)
        private val KNEES = setOf(Joint.LEFT_KNEE, Joint.RIGHT_KNEE)
        private val ANKLES = setOf(Joint.LEFT_ANKLE, Joint.RIGHT_ANKLE)

        /** The judge for [exerciseId], or null when there is none (the step then runs on a timer). */
        fun forExercise(exerciseId: String, intensity: Intensity, side: Side?): MoveJudge? {
            val target = TARGETS[exerciseId]?.get(intensity.ordinal) ?: return null
            val working = side ?: Side.RIGHT
            val r = working == Side.RIGHT
            val wShoulder = if (r) Joint.RIGHT_SHOULDER else Joint.LEFT_SHOULDER
            val oShoulder = if (r) Joint.LEFT_SHOULDER else Joint.RIGHT_SHOULDER
            val wElbow = if (r) Joint.RIGHT_ELBOW else Joint.LEFT_ELBOW
            val wWrist = if (r) Joint.RIGHT_WRIST else Joint.LEFT_WRIST
            val oWrist = if (r) Joint.LEFT_WRIST else Joint.RIGHT_WRIST
            val wHip = if (r) Joint.RIGHT_HIP else Joint.LEFT_HIP
            val wKnee = if (r) Joint.RIGHT_KNEE else Joint.LEFT_KNEE
            val oKnee = if (r) Joint.LEFT_KNEE else Joint.RIGHT_KNEE
            val wAnkle = if (r) Joint.RIGHT_ANKLE else Joint.LEFT_ANKLE
            val oAnkle = if (r) Joint.LEFT_ANKLE else Joint.RIGHT_ANKLE
            val toward = if (r) 1.0 else -1.0
            val sideKo = if (r) "오른" else "왼"
            val low = intensity == Intensity.LOW
            return when (exerciseId) {
                // Neck forward flexion: the nose drops toward the shoulder line.
                "c01" -> MoveJudge(SHOULDERS + Joint.NOSE, SHOULDERS + Joint.NOSE, target, MetricUnit.PERCENT) { j, b ->
                    1 - noseHeight(j) / noseHeight(b)
                }
                // Neck side bend toward the working side: the eye line tilts that way.
                "c02" -> MoveJudge(EYES, EYES, target, MetricUnit.DEGREES) { j, b ->
                    toward * (headTiltRight(j) - headTiltRight(b))
                }
                // Neck extension: tipping the head back brings the nose tip up toward the eye line (seen from the
                // front, the nose sticks out of the face, so it rises as the face turns up).
                "c04" -> MoveJudge(EYES + Joint.NOSE, EYES + Joint.NOSE, target, MetricUnit.PERCENT) { j, b ->
                    val g0 = noseBelowEyes(b)
                    if (g0 <= 0) 0.0 else 1 - noseBelowEyes(j) / g0
                }
                // Neck circles: each circle swings the nose out to the person's right once.
                "c05" -> MoveJudge(SHOULDERS + Joint.NOSE, SHOULDERS + Joint.NOSE, target, MetricUnit.SHOULDER_WIDTHS) { j, b ->
                    rightward(noseOffset(j) - noseOffset(b), j)
                }
                // Shrug: shoulders rise toward the eyes.
                "c06" -> MoveJudge(SHOULDERS + EYES, SHOULDERS + EYES, target, MetricUnit.PERCENT) { j, b ->
                    1 - shoulderToEyes(j) / shoulderToEyes(b)
                }
                // Hands on shoulders, elbow circles: the elbows come up past the shoulders once per circle.
                "c07" -> MoveJudge(
                    SHOULDERS + ELBOWS, SHOULDERS, target, MetricUnit.SHOULDER_WIDTHS,
                    gates = listOf(handOnShoulder(Side.LEFT), handOnShoulder(Side.RIGHT)),
                ) { j, _ ->
                    (shoulderMid(j).y + 0.3 * shoulderWidth(j) - mid(j.getValue(Joint.LEFT_ELBOW), j.getValue(Joint.RIGHT_ELBOW)).y) /
                        shoulderWidth(j)
                }
                // Arm across the chest: the working wrist crosses the body midline toward the other shoulder.
                "c08" -> MoveJudge(SHOULDERS + wWrist, SHOULDERS, target, MetricUnit.SHOULDER_WIDTHS) { j, _ ->
                    val across = j.getValue(oShoulder) - j.getValue(wShoulder)
                    (j.getValue(wWrist) - shoulderMid(j)).dot(across) / across.length() / shoulderWidth(j)
                }
                // Arm folded behind the head: the working elbow points up above the shoulder line, its hand behind the
                // head; from MEDIUM the other hand holds that elbow.
                "c09" -> MoveJudge(
                    SHOULDERS + Joint.NOSE + wElbow + (if (low) emptySet() else setOf(oWrist)), SHOULDERS, target,
                    MetricUnit.SHOULDER_WIDTHS,
                    gates = listOfNotNull(
                        Gate("${sideKo} 손이 어깨선 위(머리 뒤)") { j, _ ->
                            j[wWrist]?.let { w -> (w.y < shoulderMid(j).y) to "어깨선보다 ${pct(shoulderMid(j).y - w.y, j)} 위" }
                        },
                        if (low) null else Gate("반대 손이 ${sideKo}팔꿈치를 잡음") { j, _ ->
                            val d = (j.getValue(oWrist) - j.getValue(wElbow)).length() / shoulderWidth(j)
                            (d <= 0.6) to "손-팔꿈치 거리 %.2f / 0.60 어깨폭 이하".format(d)
                        },
                    ),
                ) { j, _ -> (shoulderMid(j).y - j.getValue(wElbow).y) / shoulderWidth(j) }
                // Arms raised to the sides at a right angle, pulled back: elbows at shoulder height, then behind the
                // shoulders in depth (z).
                "c11" -> MoveJudge(
                    SHOULDERS + ELBOWS, SHOULDERS, target, MetricUnit.SHOULDER_WIDTHS,
                    gates = listOfNotNull(
                        Gate("팔꿈치가 어깨 높이") { j, _ ->
                            val off = maxOf(
                                abs(j.getValue(Joint.LEFT_ELBOW).y - j.getValue(Joint.LEFT_SHOULDER).y),
                                abs(j.getValue(Joint.RIGHT_ELBOW).y - j.getValue(Joint.RIGHT_SHOULDER).y),
                            ) / shoulderWidth(j)
                            (off <= 0.4) to "어깨와 높이 차 %.2f / 0.40 어깨폭 이하".format(off)
                        },
                        if (low) null else Gate("팔꿈치 직각(손이 위로)") { j, _ ->
                            val lw = j[Joint.LEFT_WRIST]
                            val rw = j[Joint.RIGHT_WRIST]
                            if (lw == null || rw == null) return@Gate null
                            val la = angleAt(j.getValue(Joint.LEFT_SHOULDER), j.getValue(Joint.LEFT_ELBOW), lw)
                            val ra = angleAt(j.getValue(Joint.RIGHT_SHOULDER), j.getValue(Joint.RIGHT_ELBOW), rw)
                            val up = lw.y < j.getValue(Joint.LEFT_ELBOW).y && rw.y < j.getValue(Joint.RIGHT_ELBOW).y
                            (up && la in 50.0..130.0 && ra in 50.0..130.0) to
                                "왼 %.0f° 오른 %.0f° (50~130°), 손이 팔꿈치 위 %s".format(la, ra, if (up) "예" else "아니오")
                        },
                    ),
                ) { j, _ ->
                    (mid(j.getValue(Joint.LEFT_ELBOW), j.getValue(Joint.RIGHT_ELBOW)).z - shoulderMid(j).z) / shoulderWidth(j)
                }
                // Clasped arms overhead: both wrists above the head and together; the measure is the less straight
                // elbow angle of the two. Sitting close to the phone, raised hands often leave the top of the frame,
                // so wrists are optional: with them out of view, both elbows above the head (only possible with the
                // arms up and fairly straight) count as reaching the target.
                "c14" -> MoveJudge(
                    SHOULDERS + Joint.NOSE + ELBOWS, SHOULDERS + Joint.NOSE, target, MetricUnit.DEGREES,
                    gates = listOf(
                        Gate("두 손목이 머리 위") { j, _ ->
                            val lw = j[Joint.LEFT_WRIST]
                            val rw = j[Joint.RIGHT_WRIST]
                            if (lw == null || rw == null) return@Gate null
                            val nose = j.getValue(Joint.NOSE)
                            (lw.y < nose.y && rw.y < nose.y) to "왼 ${pct(nose.y - lw.y, j)} · 오른 ${pct(nose.y - rw.y, j)} 코보다 위"
                        },
                        handsTogether(0.8),
                        Gate("(손목 안 보일 때) 두 팔꿈치가 머리 위") { j, _ ->
                            if (Joint.LEFT_WRIST in j && Joint.RIGHT_WRIST in j) return@Gate null
                            val nose = j.getValue(Joint.NOSE)
                            val le = j.getValue(Joint.LEFT_ELBOW)
                            val re = j.getValue(Joint.RIGHT_ELBOW)
                            (le.y < nose.y && re.y < nose.y) to "왼 ${pct(nose.y - le.y, j)} · 오른 ${pct(nose.y - re.y, j)} 코보다 위"
                        },
                    ),
                ) { j, _ ->
                    val lw = j[Joint.LEFT_WRIST]
                    val rw = j[Joint.RIGHT_WRIST]
                    if (lw == null || rw == null) {
                        target
                    } else {
                        minOf(
                            angleAt(j.getValue(Joint.LEFT_SHOULDER), j.getValue(Joint.LEFT_ELBOW), lw),
                            angleAt(j.getValue(Joint.RIGHT_SHOULDER), j.getValue(Joint.RIGHT_ELBOW), rw),
                        )
                    }
                }
                // Arm up, bending away from it. Measured on the hip→raised-hand line, not hip→shoulders: a raised arm
                // drags the detector's shoulder point up and in, which read as a bend with no bend at all. LOW raises
                // only the working arm, measured from that side's hip; MEDIUM/HIGH clasp both hands over the middle,
                // measured from the hip midpoint. Either way upright reads about 0.
                "c21" -> MoveJudge(
                    HIPS + Joint.NOSE + wWrist, HIPS, target, MetricUnit.DEGREES,
                    gates = listOf(
                        Gate("${sideKo} 손이 머리 위") { j, _ ->
                            val nose = j.getValue(Joint.NOSE)
                            val hand = j.getValue(wWrist)
                            (hand.y < nose.y) to "손목이 코보다 ${pct(nose.y - hand.y, j)} 위"
                        },
                    ),
                ) { j, _ ->
                    val from = if (low) j.getValue(wHip) else hipMid(j)
                    toward * leanLeftOf(j, from, j.getValue(wWrist))
                }
                // Trunk twist toward the working side: the shoulders turn, so they look narrower against the hips;
                // which way they turned comes from depth (the working shoulder goes back).
                "c22" -> MoveJudge(
                    SHOULDERS + HIPS, SHOULDERS + HIPS, target, MetricUnit.PERCENT,
                    gates = listOf(
                        Gate("${sideKo}쪽으로 돌아감(${sideKo}어깨가 뒤로)") { j, b ->
                            val turn = ((j.getValue(wShoulder).z - j.getValue(oShoulder).z) -
                                (b.getValue(wShoulder).z - b.getValue(oShoulder).z)) / shoulderWidth(j)
                            (turn >= 0.1) to "앞뒤 차 %.2f / 0.10 어깨폭 이상".format(turn)
                        },
                    ),
                ) { j, b -> 1 - (shoulderWidth(j) / hipWidth(j)) / (shoulderWidth(b) / hipWidth(b)) }
                // Standing back bend, hands on the lower back: the torso looks shorter from the front; the face isn't
                // bowed (which would be a forward bend) and the hands stay at the hips.
                "c23" -> MoveJudge(
                    SHOULDERS + HIPS + EYES + Joint.NOSE, SHOULDERS + HIPS + EYES + Joint.NOSE, target, MetricUnit.PERCENT,
                    gates = listOf(
                        Gate("고개를 숙이지 않음") { j, b ->
                            val g = noseBelowEyes(j) / noseBelowEyes(b)
                            (g <= 1.15) to "코-눈 간격 기준의 %.0f%% / 115%% 이하".format(g * 100)
                        },
                        handsAtHips(),
                    ),
                ) { j, b -> torsoShortening(j, b) }
                // Hip circles: the hips swing out to the person's right of the knees once per circle.
                "c24" -> MoveJudge(SHOULDERS + HIPS + KNEES, SHOULDERS + HIPS + KNEES, target, MetricUnit.SHOULDER_WIDTHS) { j, b ->
                    rightward(hipOverKnees(j) - hipOverKnees(b), j)
                }
                // Forward bends (one foot forward / legs crossed / hands clasped behind): the torso looks shorter
                // from the front and the hands go below the hips (or, c29, stay together behind the back).
                "c27" -> MoveJudge(
                    SHOULDERS + HIPS, SHOULDERS + HIPS, target, MetricUnit.PERCENT,
                    gates = listOf(
                        handsBelowHips(),
                        Gate("${sideKo} 발이 앞(발목이 더 아래)") { j, _ ->
                            val wa = j[wAnkle] ?: return@Gate null
                            val oa = j[oAnkle] ?: return@Gate null
                            val d = (wa.y - oa.y) / shoulderWidth(j)
                            (d >= 0.03) to "발목 높이 차 %.2f / 0.03 어깨폭 이상".format(d)
                        },
                    ),
                ) { j, b -> torsoShortening(j, b) }
                "c28" -> MoveJudge(
                    SHOULDERS + HIPS, SHOULDERS + HIPS, target, MetricUnit.PERCENT,
                    gates = listOf(
                        handsBelowHips(),
                        Gate("다리 교차") { j, _ ->
                            val la = j[Joint.LEFT_ANKLE]
                            val ra = j[Joint.RIGHT_ANKLE]
                            val hips = j.getValue(Joint.LEFT_HIP).x - j.getValue(Joint.RIGHT_HIP).x
                            if (la != null && ra != null) {
                                val crossed = (la.x - ra.x) * hips < 0
                                crossed to "발목 좌우가 ${if (crossed) "바뀜" else "그대로"}"
                            } else {
                                val lk = j[Joint.LEFT_KNEE] ?: return@Gate null
                                val rk = j[Joint.RIGHT_KNEE] ?: return@Gate null
                                val gap = (lk.x - rk.x) / hips
                                (gap <= 0.5) to "무릎 간격 엉덩이폭의 %.0f%% / 50%% 이하".format(gap * 100)
                            }
                        },
                    ),
                ) { j, b -> torsoShortening(j, b) }
                "c29" -> MoveJudge(
                    SHOULDERS + HIPS, SHOULDERS + HIPS, target, MetricUnit.PERCENT,
                    gates = listOf(handsTogether(0.6)),
                ) { j, b -> torsoShortening(j, b) }
                // Knee to chest: the working knee rises above the other knee (measured against the standing knee, not
                // the baseline alone, so stepping toward or away from the phone doesn't read as a lift), with the
                // hands holding it.
                "c30" -> MoveJudge(
                    SHOULDERS + KNEES, SHOULDERS + KNEES, target, MetricUnit.SHOULDER_WIDTHS,
                    gates = listOf(
                        Gate("손이 ${sideKo}무릎을 잡음") { j, _ ->
                            val knee = j.getValue(wKnee)
                            val d = listOfNotNull(j[Joint.LEFT_WRIST], j[Joint.RIGHT_WRIST]).minOfOrNull { (it - knee).length() }
                                ?: return@Gate null
                            (d / shoulderWidth(j) <= 0.7) to "가까운 손-무릎 거리 %.2f / 0.70 어깨폭 이하".format(d / shoulderWidth(j))
                        },
                    ),
                ) { j, b ->
                    ((j.getValue(oKnee).y - j.getValue(wKnee).y) - (b.getValue(oKnee).y - b.getValue(wKnee).y)) / shoulderWidth(j)
                }
                // Standing quad stretch: the working foot comes up behind toward the buttock, above the other ankle,
                // while that knee stays pointing down.
                "c31" -> MoveJudge(
                    SHOULDERS + HIPS + ANKLES + wKnee, SHOULDERS, target, MetricUnit.SHOULDER_WIDTHS,
                    gates = listOf(
                        Gate("${sideKo}무릎이 아래를 향함") { j, _ ->
                            val ok = j.getValue(wKnee).y > j.getValue(wHip).y + 0.3 * shoulderWidth(j)
                            ok to "무릎이 엉덩이보다 ${pct(j.getValue(wKnee).y - j.getValue(wHip).y, j)} 아래"
                        },
                    ),
                ) { j, _ -> (j.getValue(oAnkle).y - j.getValue(wAnkle).y) / shoulderWidth(j) }
                // Wide stance, shoulder pushed in: the legs are wide and the working shoulder dips below the other.
                "c36" -> MoveJudge(
                    SHOULDERS + KNEES + HIPS, SHOULDERS, target, MetricUnit.SHOULDER_WIDTHS,
                    gates = listOf(
                        Gate("다리를 넓게 벌림") { j, _ ->
                            val w = abs(j.getValue(Joint.LEFT_KNEE).x - j.getValue(Joint.RIGHT_KNEE).x) / hipWidth(j)
                            (w >= 1.6) to "무릎 간격 엉덩이폭의 %.0f%% / 160%% 이상".format(w * 100)
                        },
                    ),
                ) { j, b ->
                    ((j.getValue(wShoulder).y - j.getValue(oShoulder).y) - (b.getValue(wShoulder).y - b.getValue(oShoulder).y)) /
                        shoulderWidth(j)
                }
                // Knee bend: the hips drop, in shoulder widths.
                "c37" -> MoveJudge(SHOULDERS + HIPS, SHOULDERS + HIPS, target, MetricUnit.SHOULDER_WIDTHS) { j, b ->
                    (hipMid(j).y - hipMid(b).y) / shoulderWidth(b)
                }
                else -> null
            }
        }


        /** [dy] image pixels as a percentage of shoulder width. */
        private fun pct(dy: Double, j: Joints) = "%.0f%%".format(dy / shoulderWidth(j) * 100)

        /** A horizontal image offset as a move toward the person's right (their right is image −x), in shoulder widths. */
        private fun rightward(dx: Double, j: Joints) = -dx / shoulderWidth(j)

        private fun noseOffset(j: Joints) = j.getValue(Joint.NOSE).x - shoulderMid(j).x

        private fun hipOverKnees(j: Joints) = hipMid(j).x - mid(j.getValue(Joint.LEFT_KNEE), j.getValue(Joint.RIGHT_KNEE)).x

        private fun handsTogether(maxSw: Double) = Gate("두 손 모음") { j, _ ->
            val lw = j[Joint.LEFT_WRIST] ?: return@Gate null
            val rw = j[Joint.RIGHT_WRIST] ?: return@Gate null
            val d = (lw - rw).length() / shoulderWidth(j)
            (d <= maxSw) to "간격 %.2f / %.2f 어깨폭 이하".format(d, maxSw)
        }

        private fun handOnShoulder(side: Side): Gate {
            val wrist = if (side == Side.RIGHT) Joint.RIGHT_WRIST else Joint.LEFT_WRIST
            val shoulder = if (side == Side.RIGHT) Joint.RIGHT_SHOULDER else Joint.LEFT_SHOULDER
            return Gate("${if (side == Side.RIGHT) "오른" else "왼"}손이 어깨 위") { j, _ ->
                val w = j[wrist] ?: return@Gate null
                val d = (w - j.getValue(shoulder)).length() / shoulderWidth(j)
                (d <= 0.7) to "손-어깨 거리 %.2f / 0.70 어깨폭 이하".format(d)
            }
        }

        private fun handsAtHips() = Gate("손이 허리에") { j, _ ->
            val ws = listOfNotNull(j[Joint.LEFT_WRIST], j[Joint.RIGHT_WRIST])
            if (ws.isEmpty()) return@Gate null
            val off = ws.maxOf { abs(it.y - hipMid(j).y) } / shoulderWidth(j)
            (off <= 0.6) to "엉덩이와 높이 차 %.2f / 0.60 어깨폭 이하".format(off)
        }

        private fun handsBelowHips() = Gate("손이 엉덩이 아래(앞으로 숙임)") { j, _ ->
            val ws = listOfNotNull(j[Joint.LEFT_WRIST], j[Joint.RIGHT_WRIST])
            if (ws.isEmpty()) return@Gate null
            val below = (ws.minOf { it.y } - hipMid(j).y) / shoulderWidth(j)
            (below >= 0.1) to "엉덩이보다 %.2f 어깨폭 아래 / 0.10 이상".format(below)
        }

        /** 1 − (shoulder-to-hip height / hip width) against the neutral pose: bending either way shortens it. */
        private fun torsoShortening(j: Joints, b: Joints): Double {
            fun ratio(p: Joints) = (hipMid(p).y - shoulderMid(p).y) / hipWidth(p)
            return 1 - ratio(j) / ratio(b)
        }

        /** How far the nose tip sits below the eye line, in eye spans. */
        private fun noseBelowEyes(j: Joints) =
            (j.getValue(Joint.NOSE).y - eyeMid(j).y) / (j.getValue(Joint.LEFT_EYE) - j.getValue(Joint.RIGHT_EYE)).length()

        private fun noseHeight(j: Joints) = (shoulderMid(j).y - j.getValue(Joint.NOSE).y) / shoulderWidth(j)

        private fun shoulderToEyes(j: Joints) = (shoulderMid(j).y - eyeMid(j).y) / shoulderWidth(j)
    }
}
