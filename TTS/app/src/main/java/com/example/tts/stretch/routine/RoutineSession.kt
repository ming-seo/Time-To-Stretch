package com.example.tts.stretch.routine

import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.ExerciseType
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.RepsUnit
import com.example.tts.stretch.catalog.LocalizedText
import com.example.tts.stretch.catalog.Routine
import com.example.tts.stretch.catalog.RoutineItem
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.StretchCatalog
import com.example.tts.stretch.catalog.Variant
import com.example.tts.stretch.pose.Joint
import com.example.tts.stretch.pose.JointPoint
import com.example.tts.stretch.pose.JointTracker

/** How a step is done: hold a pose [reps] times, repeat a movement [reps] times, or just follow along for a time. */
sealed interface StepKind {
    data class Hold(val holdMs: Long, val reps: Int) : StepKind
    data class Reps(val reps: Int) : StepKind
    /** For moves the camera can't check; the step simply runs for [durationMs]. */
    data class Timed(val durationMs: Long) : StepKind
}

data class RoutineStep(
    val exerciseId: String,
    val intensity: Intensity,
    val side: Side?,
    val variant: Variant,
    val kind: StepKind,
    val judge: MoveJudge?,
    /**
     * The catalog side the figure and the judge use for this step. Usually [side]; for
     * [AppStretchConfig.SIDE_SWAPPED] moves, the other one (see there).
     */
    val actingSide: Side? = side,
)

enum class RoutinePhase { BASELINE, STEP, DONE }

data class RoutineStatus(
    val phase: RoutinePhase,
    val stepIndex: Int,
    val stepCount: Int,
    val step: RoutineStep?,
    /** Holds or repetitions finished in the current step. */
    val repsDone: Int,
    val repCount: Int,
    /** Current hold (Hold), reps done (Reps), elapsed time (Timed), or baseline progress; 0..1. */
    val progress: Double,
    val inPose: Boolean,
    /** A hold just finished: the user must ease out of the pose before the next one counts. */
    val needRelease: Boolean,
    /** The joints this step needs are in view. */
    val visible: Boolean,
    /** The judge's current measure, null when not judging. */
    val measure: Double?,
    /** The smoothed joints this frame was judged on (what the screen should draw). */
    val joints: Map<Joint, JointPoint>,
)

/**
 * Runs a catalog routine against pose frames. First a neutral baseline (the joints every judge measures from), then
 * each step in order: a static move counts its hold time only while in pose and needs a release between holds, a
 * dynamic move counts a repetition each time the measure goes past its target and back, and a move with no judge runs
 * on a timer. Losing the needed joints pauses the step; nothing resets. Pure logic.
 */
class RoutineSession(
    private val steps: List<RoutineStep>,
    private val baselineMs: Long = 2_000,
    /** A held pose ends only once the measure falls below this fraction of the target (no flicker at the edge). */
    private val holdRelease: Double = DEFAULT_HOLD_RELEASE,
    /** Between holds, and to finish a repetition, the measure must drop below this fraction of the target. */
    private val restFraction: Double = DEFAULT_REST_FRACTION,
    private val maxFrameGapMs: Long = 500,
    private val tracker: JointTracker = JointTracker(),
) {
    /** Joints the neutral baseline needs in view: every judge's baseline joints plus the shoulders. */
    val baselineNeeds: Set<Joint> =
        steps.flatMap { it.judge?.baselineJoints.orEmpty() }.toSet() + setOf(Joint.LEFT_SHOULDER, Joint.RIGHT_SHOULDER)

    private var phase = RoutinePhase.BASELINE
    private var lastTimeMs: Long? = null
    private var baselineElapsedMs = 0L
    private val sums = mutableMapOf<Joint, Triple<Double, Double, Double>>()
    private var frames = 0
    /** The neutral pose every judge measures from; empty until the baseline phase ends. */
    var baseline: Map<Joint, JointPoint> = emptyMap()
        private set

    private var stepIndex = 0
    private var repsDone = 0
    private var heldMs = 0L
    private var holding = false
    private var up = false
    private var needRelease = false
    private var elapsedMs = 0L

    fun update(timeMs: Long, detected: Map<Joint, JointPoint>): RoutineStatus {
        val joints = tracker.update(timeMs, detected)
        val dt = lastTimeMs?.let { (timeMs - it).coerceIn(0, maxFrameGapMs) } ?: 0L
        lastTimeMs = timeMs
        return when (phase) {
            RoutinePhase.DONE -> status(joints, visible = true, measure = null)
            RoutinePhase.BASELINE -> baselineFrame(joints, dt)
            RoutinePhase.STEP -> stepFrame(joints, dt)
        }
    }

    private fun baselineFrame(joints: Map<Joint, JointPoint>, dt: Long): RoutineStatus {
        if (!joints.keys.containsAll(baselineNeeds)) return status(joints, visible = false, measure = null)
        baselineElapsedMs += dt
        frames++
        for (joint in baselineNeeds) {
            val p = joints.getValue(joint)
            val (sx, sy, sz) = sums[joint] ?: Triple(0.0, 0.0, 0.0)
            sums[joint] = Triple(sx + p.x, sy + p.y, sz + p.z)
        }
        if (baselineElapsedMs >= baselineMs) {
            baseline = sums.mapValues { (_, s) -> JointPoint(s.first / frames, s.second / frames, s.third / frames) }
            phase = if (steps.isEmpty()) RoutinePhase.DONE else RoutinePhase.STEP
        }
        return status(joints, visible = true, measure = null)
    }

    private fun stepFrame(joints: Map<Joint, JointPoint>, dt: Long): RoutineStatus {
        val step = steps[stepIndex]
        val judge = step.judge
        if (step.kind is StepKind.Timed || judge == null) {
            elapsedMs += dt
            val duration = (step.kind as? StepKind.Timed)?.durationMs ?: 0L
            val s = status(joints, visible = true, measure = null)
            if (elapsedMs >= duration) advance()
            return s
        }
        if (!joints.keys.containsAll(judge.required)) {
            holding = false
            return status(joints, visible = false, measure = null)
        }
        val m = judge.measure(joints, baseline)
        when (val kind = step.kind) {
            is StepKind.Hold -> {
                if (needRelease) {
                    if (m < judge.target * restFraction) needRelease = false
                } else {
                    holding = m >= if (holding) judge.target * holdRelease else judge.target
                    if (holding) heldMs += dt
                    if (heldMs >= kind.holdMs) {
                        repsDone++
                        heldMs = 0
                        holding = false
                        if (repsDone >= kind.reps) {
                            val s = status(joints, visible = true, measure = m)
                            advance()
                            return s
                        }
                        needRelease = true
                    }
                }
            }
            is StepKind.Reps -> {
                if (!up && m >= judge.target) up = true
                if (up && m <= judge.target * restFraction) {
                    up = false
                    repsDone++
                    if (repsDone >= kind.reps) {
                        val s = status(joints, visible = true, measure = m)
                        advance()
                        return s
                    }
                }
            }
            is StepKind.Timed -> Unit
        }
        return status(joints, visible = true, measure = m)
    }

    /** Moves skipped with the pain button, in order. */
    val skipped = mutableListOf<RoutineStep>()

    /** The pain button: drop the current step and go on to the next (or finish). Ignored outside a step. */
    fun skip() {
        if (phase != RoutinePhase.STEP) return
        skipped += steps[stepIndex]
        advance()
    }

    /** Debug test screen: start step [index] over, keeping the baseline (or still taking it). */
    fun jumpTo(index: Int) {
        stepIndex = index.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        resetStep()
        if (phase == RoutinePhase.DONE) phase = RoutinePhase.STEP
    }

    /** Debug test screen: take the neutral baseline again, then go on with the current step from its start. */
    fun rebaseline() {
        phase = RoutinePhase.BASELINE
        baselineElapsedMs = 0
        frames = 0
        sums.clear()
        resetStep()
    }

    private fun resetStep() {
        repsDone = 0
        heldMs = 0
        holding = false
        up = false
        needRelease = false
        elapsedMs = 0
    }

    private fun advance() {
        stepIndex++
        resetStep()
        if (stepIndex >= steps.size) phase = RoutinePhase.DONE
    }

    private fun status(joints: Map<Joint, JointPoint>, visible: Boolean, measure: Double?): RoutineStatus {
        val step = steps.getOrNull(stepIndex).takeIf { phase == RoutinePhase.STEP }
        val repCount = when (val k = step?.kind) {
            is StepKind.Hold -> k.reps
            is StepKind.Reps -> k.reps
            else -> 0
        }
        val progress = when {
            phase == RoutinePhase.BASELINE -> (baselineElapsedMs.toDouble() / baselineMs).coerceIn(0.0, 1.0)
            phase == RoutinePhase.DONE -> 1.0
            step?.kind is StepKind.Hold -> heldMs.toDouble() / (step.kind as StepKind.Hold).holdMs
            step?.kind is StepKind.Reps -> repsDone.toDouble() / repCount
            step?.kind is StepKind.Timed -> elapsedMs.toDouble() / (step.kind as StepKind.Timed).durationMs
            else -> 0.0
        }.coerceIn(0.0, 1.0)
        return RoutineStatus(
            phase = phase,
            stepIndex = stepIndex,
            stepCount = steps.size,
            step = step,
            repsDone = repsDone,
            repCount = repCount,
            progress = progress,
            inPose = holding || up,
            needRelease = needRelease,
            visible = visible,
            measure = measure,
            joints = joints,
        )
    }

    companion object {
        /** Seconds one repetition of a camera-unchecked dynamic move is given (the catalog has no per-rep time). */
        const val TIMED_SEC_PER_REP = 2
        const val DEFAULT_HOLD_RELEASE = 0.85
        const val DEFAULT_REST_FRACTION = 0.4

        /**
         * Debug test screen: every exercise of [category] in catalog order, each at [intensity] and both sides for
         * one-sided ones (right, then left), with the variant's own reps.
         */
        fun testSteps(catalog: StretchCatalog, category: Category, intensity: Intensity): List<RoutineStep> {
            val items = catalog.exercises
                .filter { category in AppStretchConfig.categories(it) && it.id !in AppStretchConfig.UNUSED }
                .flatMap { e ->
                if (e.sided) listOf(Side.RIGHT, Side.LEFT).map { RoutineItem(e.id, intensity, it, null) }
                else listOf(RoutineItem(e.id, intensity, null, null))
            }
            return steps(catalog, Routine("test", LocalizedText("", ""), category, null, items))
        }

        /** Expands a catalog routine into steps (dataset doc §6.6): the routine's reps win over the variant's. */
        fun steps(catalog: StretchCatalog, routine: Routine, intensity: Intensity? = null): List<RoutineStep> =
            routine.items.map { it.copy(intensity = intensity ?: it.intensity) }.map { item ->
            val exercise = requireNotNull(catalog.exercise(item.exerciseId)) { "unknown exercise ${item.exerciseId}" }
            val variant = exercise.variant(item.intensity)
            val reps = item.reps
                ?: AppStretchConfig.reps(exercise, item.intensity, variant.reps, exercise.type == ExerciseType.STATIC)
            val directions = if (exercise.repsUnit == RepsUnit.PER_DIRECTION) 2 else 1
            val acting = if (exercise.id in AppStretchConfig.SIDE_SWAPPED) item.side?.let { if (it == Side.RIGHT) Side.LEFT else Side.RIGHT } else item.side
            val judge = MoveJudge.forExercise(exercise.id, item.intensity, acting)
            val kind = when {
                judge == null && exercise.type == ExerciseType.STATIC ->
                    StepKind.Timed(requireNotNull(variant.holdSec) * reps * 1000L)
                judge == null -> StepKind.Timed(TIMED_SEC_PER_REP * reps * directions * 1000L)
                exercise.type == ExerciseType.STATIC -> StepKind.Hold(requireNotNull(variant.holdSec) * 1000L, reps)
                else -> StepKind.Reps(reps * directions)
            }
            RoutineStep(exercise.id, item.intensity, item.side, variant, kind, judge, acting)
        }
    }
}
