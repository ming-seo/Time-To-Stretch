package com.example.tts.stretch

import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.LocalizedText
import com.example.tts.stretch.catalog.Posture
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.StretchCatalog
import com.example.tts.stretch.catalog.Variant
import com.example.tts.stretch.pose.Joint
import com.example.tts.stretch.pose.JointPoint
import com.example.tts.stretch.routine.AppStretchConfig
import com.example.tts.stretch.routine.MoveJudge
import com.example.tts.stretch.routine.RoutinePhase
import com.example.tts.stretch.routine.RoutineSession
import com.example.tts.stretch.routine.RoutineStatus
import com.example.tts.stretch.routine.RoutineStep
import com.example.tts.stretch.routine.StepKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

class RoutineSessionTest {

    private var t = 0L

    private fun RoutineSession.feed(ms: Long, joints: Map<Joint, JointPoint>): RoutineStatus {
        var last: RoutineStatus? = null
        val end = t + ms
        while (t < end) {
            t += 100
            last = update(t, joints)
        }
        return last!!
    }

    /**
     * A front-facing person in image coordinates (y down), hips at the origin. The image is not mirrored: the person's
     * right side is at -x. [headTiltRightDeg] rolls the head toward the person's right shoulder.
     */
    private fun person(
        headTiltRightDeg: Double = 0.0,
        noseDrop: Double = 0.0,
        shrug: Double = 0.0,
        armsUp: Boolean = false,
        rightWristAcrossTo: Double? = null,
        leanLeftDeg: Double = 0.0,
        rightKneeLift: Double = 0.0,
        hipDrop: Double = 0.0,
    ): Map<Joint, JointPoint> {
        val j = mutableMapOf<Joint, JointPoint>()
        val shoulderY = -50.0 - shrug
        j[Joint.RIGHT_SHOULDER] = JointPoint(-20.0, shoulderY)
        j[Joint.LEFT_SHOULDER] = JointPoint(20.0, shoulderY)
        val a = Math.toRadians(headTiltRightDeg)
        // Eyes 10 px either side of the head center; tilting right lowers the right eye (at -x).
        j[Joint.RIGHT_EYE] = JointPoint(-10.0 * cos(a), -75.0 + 10.0 * sin(a))
        j[Joint.LEFT_EYE] = JointPoint(10.0 * cos(a), -75.0 - 10.0 * sin(a))
        j[Joint.NOSE] = JointPoint(0.0, -70.0 + noseDrop)
        if (armsUp) {
            j[Joint.RIGHT_ELBOW] = JointPoint(-8.0, -85.0); j[Joint.LEFT_ELBOW] = JointPoint(8.0, -85.0)
            j[Joint.RIGHT_WRIST] = JointPoint(-3.0, -110.0); j[Joint.LEFT_WRIST] = JointPoint(3.0, -110.0)
        } else {
            j[Joint.RIGHT_ELBOW] = JointPoint(-22.0, -25.0); j[Joint.LEFT_ELBOW] = JointPoint(22.0, -25.0)
            j[Joint.RIGHT_WRIST] = JointPoint(-24.0, 0.0); j[Joint.LEFT_WRIST] = JointPoint(24.0, 0.0)
        }
        rightWristAcrossTo?.let { j[Joint.RIGHT_WRIST] = JointPoint(it, -45.0) }
        // Lean the upper body toward the person's left (+x) around the hip midpoint.
        val l = Math.toRadians(leanLeftDeg)
        for (k in j.keys.toList()) {
            val p = j.getValue(k)
            j[k] = JointPoint(p.x * cos(l) - p.y * sin(l), p.x * sin(l) + p.y * cos(l))
        }
        j[Joint.RIGHT_HIP] = JointPoint(-12.0, hipDrop); j[Joint.LEFT_HIP] = JointPoint(12.0, hipDrop)
        j[Joint.RIGHT_KNEE] = JointPoint(-12.0, 45.0 - rightKneeLift); j[Joint.LEFT_KNEE] = JointPoint(12.0, 45.0)
        return j
    }

    private val variant = Variant(
        posture = Posture.BOTH, rom = LocalizedText("", ""), holdSec = 3, reps = 2, sets = 1,
        involved = emptyList(), images = emptyList(), adjusted = false, basis = emptyList(),
    )

    private fun hold(id: String, side: Side? = null, reps: Int = 2) =
        RoutineStep(id, Intensity.MEDIUM, side, variant, StepKind.Hold(3_000, reps), MoveJudge.forExercise(id, Intensity.MEDIUM, side))

    private fun session(vararg steps: RoutineStep) = RoutineSession(steps.toList())

    @Test
    fun neckSideBendCountsOnlyTowardTheGivenSide() {
        val s = session(hold("c02", Side.RIGHT, reps = 1))
        assertEquals(RoutinePhase.STEP, s.feed(2_100, person()).phase)
        assertFalse(s.feed(1_000, person(headTiltRightDeg = -25.0)).inPose)
        assertTrue(s.feed(500, person(headTiltRightDeg = 25.0)).inPose)
        assertEquals(RoutinePhase.DONE, s.feed(3_500, person(headTiltRightDeg = 25.0)).phase)
    }

    @Test
    fun eachHoldNeedsAReleaseBeforeTheNextCounts() {
        val s = session(hold("c02", Side.LEFT, reps = 2))
        s.feed(2_100, person())
        val first = s.feed(3_500, person(headTiltRightDeg = -25.0))
        assertEquals(1, first.repsDone)
        assertTrue(first.needRelease)
        // Staying in the pose does not start the second hold.
        val stayed = s.feed(2_000, person(headTiltRightDeg = -25.0))
        assertEquals(1, stayed.repsDone)
        assertEquals(0.0, stayed.progress, 1e-9)
        s.feed(1_000, person())
        assertEquals(RoutinePhase.DONE, s.feed(3_500, person(headTiltRightDeg = -25.0)).phase)
    }

    @Test
    fun shrugsAreCountedUpAndDown() {
        val step = RoutineStep("c06", Intensity.MEDIUM, null, variant, StepKind.Reps(3),
            MoveJudge.forExercise("c06", Intensity.MEDIUM, null))
        val s = session(step)
        s.feed(2_100, person())
        repeat(2) {
            s.feed(600, person(shrug = 8.0))
            s.feed(600, person())
        }
        val two = s.feed(100, person())
        assertEquals(2, two.repsDone)
        s.feed(600, person(shrug = 8.0))
        assertEquals(RoutinePhase.DONE, s.feed(600, person()).phase)
    }

    @Test
    fun armsOverheadNeedStraightElbowsAndHandsUp() {
        val judge = MoveJudge.forExercise("c14", Intensity.MEDIUM, null)!!
        val base = person()
        assertEquals(0.0, judge.measure(person(), base), 1e-9)
        assertTrue(judge.measure(person(armsUp = true), base) >= judge.target)
    }

    @Test
    fun crossBodyArmMeasuresHowFarTheWristCrosses() {
        val judge = MoveJudge.forExercise("c08", Intensity.MEDIUM, Side.RIGHT)!!
        val base = person()
        assertTrue(judge.measure(person(), base) < 0)
        // Half a shoulder width past the midline (shoulders are 40 px apart).
        assertTrue(judge.measure(person(rightWristAcrossTo = 20.0), base) >= judge.target)
    }

    @Test
    fun sideBendLeansAwayFromTheRaisedWorkingArm() {
        val judge = MoveJudge.forExercise("c21", Intensity.MEDIUM, Side.RIGHT)!!
        val base = person()
        // Right arm up and leaning to the person's left counts; leaning right does not.
        assertTrue(judge.measure(person(armsUp = true, leanLeftDeg = 20.0), base) >= judge.target)
        assertTrue(judge.measure(person(armsUp = true, leanLeftDeg = -20.0), base) < 0)
        assertEquals(0.0, judge.measure(person(leanLeftDeg = 20.0), base), 1e-9)
    }

    @Test
    fun raisingTheArmWithoutBendingDoesNotCountEvenIfTheShoulderPointShifts() {
        val judge = MoveJudge.forExercise("c21", Intensity.MEDIUM, Side.RIGHT)!!
        val base = person()
        // The detector drags the raised side's shoulder point up and in, toward the person's left.
        val shifted = person(armsUp = true).toMutableMap().apply {
            put(Joint.RIGHT_SHOULDER, JointPoint(-8.0, -62.0))
        }
        assertTrue(judge.measure(shifted, base) < judge.target / 2)
    }

    @Test
    fun lightSideBendRaisesOnlyTheWorkingArmAndMeasuresFromThatHip() {
        val judge = MoveJudge.forExercise("c21", Intensity.LOW, Side.LEFT)!!
        val base = person()
        // Left arm straight up above the left shoulder (+x side), upright: about 0.
        val upright = person().toMutableMap().apply {
            put(Joint.LEFT_ELBOW, JointPoint(16.0, -80.0)); put(Joint.LEFT_WRIST, JointPoint(14.0, -110.0))
        }
        assertTrue(kotlin.math.abs(judge.measure(upright, base)) < 4)
        // Bending to the person's right (away from the raised left arm) counts.
        val bent = upright.mapValues { (k, p) ->
            if (k in setOf(Joint.LEFT_HIP, Joint.RIGHT_HIP, Joint.LEFT_KNEE, Joint.RIGHT_KNEE)) p
            else JointPoint(p.x * cos(Math.toRadians(-15.0)) - p.y * sin(Math.toRadians(-15.0)),
                p.x * sin(Math.toRadians(-15.0)) + p.y * cos(Math.toRadians(-15.0)))
        }
        assertTrue(judge.measure(bent, base) >= judge.target)
    }

    @Test
    fun armsOverheadCountWithTheHandsOutOfFrame() {
        val judge = MoveJudge.forExercise("c14", Intensity.MEDIUM, null)!!
        val base = person()
        val handsCut = person(armsUp = true) - setOf(Joint.LEFT_WRIST, Joint.RIGHT_WRIST)
        assertTrue(judge.required.none { it == Joint.LEFT_WRIST || it == Joint.RIGHT_WRIST })
        assertTrue(judge.measure(handsCut, base) >= judge.target)
        assertEquals(0.0, judge.measure(person() - setOf(Joint.LEFT_WRIST, Joint.RIGHT_WRIST), base), 1e-9)
    }

    @Test
    fun kneeLiftAndHipDropAreInShoulderWidths() {
        val base = person()
        val knee = MoveJudge.forExercise("c30", Intensity.MEDIUM, Side.RIGHT)!!
        assertTrue(knee.measure(person(rightKneeLift = 35.0), base) >= knee.target)
        val squat = MoveJudge.forExercise("c37", Intensity.MEDIUM, null)!!
        assertTrue(squat.measure(person(hipDrop = 25.0), base) >= squat.target)
    }

    @Test
    fun missingJointsPauseTheStep() {
        val s = session(hold("c02", Side.RIGHT, reps = 1))
        s.feed(2_100, person())
        s.feed(1_500, person(headTiltRightDeg = 25.0))
        val noEyes = person(headTiltRightDeg = 25.0) - setOf(Joint.LEFT_EYE, Joint.RIGHT_EYE)
        // The tracker keeps lost joints for 0.5 s, so compare only once they are really gone.
        val gone = s.feed(700, noEyes)
        assertFalse(gone.visible)
        val stillGone = s.feed(1_000, noEyes)
        assertEquals(gone.progress, stillGone.progress, 1e-9)
        assertEquals(RoutinePhase.STEP, stillGone.phase)
    }

    @Test
    fun movesTheCameraCannotCheckRunOnATimer() {
        assertNull(MoveJudge.forExercise("c03", Intensity.MEDIUM, null))
        val timed = RoutineStep("c24", Intensity.MEDIUM, null, variant, StepKind.Timed(2_000), null)
        val s = session(timed)
        s.feed(2_100, person())
        assertEquals(RoutinePhase.STEP, s.feed(1_000, emptyMap()).phase)
        assertEquals(RoutinePhase.DONE, s.feed(1_100, emptyMap()).phase)
    }

    @Test
    fun catalogRoutinesExpandToJudgedOrTimedSteps() {
        val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
        for (routine in catalog.routines) {
            val steps = RoutineSession.steps(catalog, routine)
            assertEquals(routine.items.size, steps.size)
            for (step in steps) {
                assertNotNull("${routine.id} ${step.exerciseId} should be judged", step.judge)
            }
        }
        val neck = RoutineSession.steps(catalog, catalog.routines.first { it.id == "neck_sitting" })
        // c01 medium holds 10 s; the routine itself sets one hold instead of the variant's two.
        assertEquals(StepKind.Hold(10_000, 1), neck.first().kind)
    }

    @Test
    fun testStepsCoverEveryCatalogMoveSplitByCategory() {
        val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
        for (category in Category.values()) {
            val steps = RoutineSession.testSteps(catalog, category, Intensity.LOW)
            val exercises = catalog.exercises.filter { category in AppStretchConfig.categories(it) && it.id !in AppStretchConfig.UNUSED }
            assertEquals(exercises.map { it.id }.toSet(), steps.map { it.exerciseId }.toSet())
            assertEquals(exercises.sumOf { if (it.sided) 2 else 1 }, steps.size)
            assertTrue(steps.all { it.intensity == Intensity.LOW })
        }
    }

    @Test
    fun testScreenCanSkipAndGoBackWithoutFinishing() {
        val s = session(hold("c02", Side.RIGHT), hold("c02", Side.LEFT))
        s.feed(2_100, person())
        assertEquals(0, s.feed(100, person()).stepIndex)
        s.jumpTo(1)
        assertEquals(1, s.feed(100, person()).stepIndex)
        s.jumpTo(5)
        assertEquals(1, s.feed(100, person()).stepIndex)
        s.jumpTo(0)
        val back = s.feed(100, person())
        assertEquals(0, back.stepIndex)
        assertEquals(RoutinePhase.STEP, back.phase)
        s.rebaseline()
        assertEquals(RoutinePhase.BASELINE, s.feed(100, person()).phase)
    }

    @Test
    fun everyUsedCatalogMoveHasAJudgeAndDroppedOnesAreLeftOut() {
        val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
        val steps = Category.values().flatMap { RoutineSession.testSteps(catalog, it, Intensity.MEDIUM) }
        assertTrue(steps.none { it.exerciseId in AppStretchConfig.UNUSED })
        for (step in steps) assertNotNull("${step.exerciseId} should be judged", step.judge)
    }

    @Test
    fun sideBendAndTwistShowAndJudgeTheCatalogsOtherSide() {
        val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
        val steps = RoutineSession.testSteps(catalog, Category.FULL_BODY, Intensity.MEDIUM)
        for (id in listOf("c21", "c22")) {
            val right = steps.first { it.exerciseId == id && it.side == Side.RIGHT }
            assertEquals(Side.LEFT, right.actingSide)
        }
        val c08 = steps.first { it.exerciseId == "c08" && it.side == Side.RIGHT }
        assertEquals(Side.RIGHT, c08.actingSide)
    }

    @Test
    fun kneeToChestIgnoresTheWholeBodyMovingInFrame() {
        val knee = MoveJudge.forExercise("c30", Intensity.MEDIUM, Side.RIGHT)!!
        val base = person()
        // Stepping back / tilting the phone shifts every joint up; only one knee rising above the other counts.
        val shifted = person().mapValues { (_, p) -> JointPoint(p.x, p.y - 30.0) }
        assertTrue(knee.measure(shifted, base) < knee.target * 0.4)
        assertTrue(knee.measure(person(rightKneeLift = 35.0), base) >= knee.target)
    }

    @Test
    fun trunkTwistNeedsTheWorkingShoulderToGoBack() {
        val twist = MoveJudge.forExercise("c22", Intensity.MEDIUM, Side.RIGHT)!!
        val base = person()
        fun turned(rightZ: Double) = person().toMutableMap().apply {
            put(Joint.RIGHT_SHOULDER, JointPoint(-14.0, -50.0, rightZ))
            put(Joint.LEFT_SHOULDER, JointPoint(14.0, -50.0, -rightZ))
        }
        assertTrue(twist.measure(turned(8.0), base) >= twist.target)
        assertEquals(0.0, twist.measure(turned(-8.0), base), 1e-9)
    }

    @Test
    fun appRepsAndCategoriesFollowTheTeamSheet() {
        val catalog = StretchCatalog.parse(File("src/main/assets/${StretchCatalog.ASSET}").readText())
        val strong = RoutineSession.testSteps(catalog, Category.FULL_BODY, Intensity.HIGH)
        val light = RoutineSession.testSteps(catalog, Category.FULL_BODY, Intensity.LOW)
        // Holds once at every level; dynamic moves 5/5/7, per direction for circles.
        assertEquals(StepKind.Hold(15_000, 1), strong.first { it.exerciseId == "c23" }.kind)
        assertEquals(StepKind.Hold(7_000, 1), light.first { it.exerciseId == "c23" }.kind)
        assertEquals(StepKind.Reps(14), strong.first { it.exerciseId == "c24" }.kind)
        assertEquals(StepKind.Reps(10), light.first { it.exerciseId == "c24" }.kind)
        assertEquals(StepKind.Reps(7), strong.first { it.exerciseId == "c37" }.kind)
        // c08 answers sitting time only now; c01 neck only.
        val neck = RoutineSession.testSteps(catalog, Category.NECK, Intensity.MEDIUM).map { it.exerciseId }.toSet()
        assertTrue("c08" !in neck)
        assertTrue("c01" in neck)
        assertTrue(strong.none { it.exerciseId == "c01" })
    }

    @Test
    fun painSkipMovesOnAndFinishesTheRoutine() {
        val s = session(hold("c02", Side.RIGHT), hold("c02", Side.LEFT))
        s.skip() // still taking the baseline: ignored
        s.feed(2_100, person())
        assertEquals(0, s.feed(100, person()).stepIndex)
        s.skip()
        assertEquals(1, s.feed(100, person()).stepIndex)
        s.skip()
        assertEquals(RoutinePhase.DONE, s.feed(100, person()).phase)
        assertEquals(listOf(Side.RIGHT, Side.LEFT), s.skipped.map { it.side })
    }
}
