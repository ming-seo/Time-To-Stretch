package com.example.tts.stretch

import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.pose.Joint
import com.example.tts.stretch.pose.JointPoint
import com.example.tts.stretch.pose.PoseGeometry
import com.example.tts.stretch.routine.MetricUnit
import com.example.tts.stretch.routine.MoveJudge
import com.example.tts.stretch.routine.RoutinePhase
import com.example.tts.stretch.routine.RoutineSession
import com.example.tts.stretch.routine.RoutineStatus
import com.example.tts.stretch.routine.StepKind
import kotlin.math.sqrt

/**
 * Debug test screen only (not in the shipped flow): spells out, line by line, which of the current judge's criteria
 * hold and which don't, plus which joints are missing, how much each one jitters and how sure the detector is.
 * Korean only on purpose — it is a tuning tool for the team.
 */
class StretchDebugPanel {
    /** Raw (unsmoothed) detections over the last [JITTER_WINDOW_MS], per joint, for the jitter line. */
    private val history = mutableMapOf<Joint, ArrayDeque<Pair<Long, JointPoint>>>()

    fun record(timeMs: Long, raw: Map<Joint, JointPoint>) {
        for ((joint, p) in raw) history.getOrPut(joint) { ArrayDeque() }.addLast(timeMs to p)
        for (q in history.values) while (q.isNotEmpty() && timeMs - q.first().first > JITTER_WINDOW_MS) q.removeFirst()
    }

    fun text(
        s: RoutineStatus,
        session: RoutineSession,
        exerciseName: (String) -> String,
        likelihood: Map<Joint, Float>,
    ): String = buildString {
        when (s.phase) {
            RoutinePhase.BASELINE -> {
                appendLine("[기준 자세] 가만히 정면 보기 ${(s.progress * 100).toInt()}%")
                val needs = session.baselineNeeds
                val missing = needs.filterNot { it in s.joints }
                appendLine("필요 관절: ${needs.joinToString { ko(it) }}")
                if (missing.isNotEmpty()) appendLine("✘ 안 보임: ${missing.joinToString { ko(it) }}")
                appendJointQuality(needs, s.joints, likelihood)
            }
            RoutinePhase.DONE -> appendLine("[끝] 모든 동작을 지났어요. ◀ 이전으로 돌아갈 수 있어요.")
            RoutinePhase.STEP -> {
                val step = s.step ?: return@buildString
                val side = step.side?.let { if (it == Side.RIGHT) " · 오른쪽" else " · 왼쪽" }.orEmpty()
                appendLine("[${s.stepIndex + 1}/${s.stepCount}] ${step.exerciseId} ${exerciseName(step.exerciseId)}$side · ${ko(step.intensity)}")
                val judge = step.judge
                val kind = step.kind
                if (judge == null || kind is StepKind.Timed) {
                    val sec = ((kind as? StepKind.Timed)?.durationMs ?: 0L) / 1000
                    appendLine("판정 기준 없음 → 타이머 ${sec}초로 진행 (${(s.progress * 100).toInt()}%)")
                    return@buildString
                }
                appendLine(
                    when (kind) {
                        is StepKind.Hold -> "유지 ${kind.holdMs / 1000}초 × ${kind.reps}회 · ${s.repsDone}회 완료 · 이번 유지 ${(s.progress * 100).toInt()}%"
                        is StepKind.Reps -> "반복 ${s.repsDone}/${kind.reps}회"
                        is StepKind.Timed -> ""
                    },
                )
                val missing = judge.required.filterNot { it in s.joints }
                val missingBase = judge.baselineJoints.filterNot { it in session.baseline }
                if (missingBase.isNotEmpty()) appendLine("✘ 기준 자세에 없던 관절: ${missingBase.joinToString { ko(it) }} → 기준 다시")
                if (missing.isNotEmpty()) {
                    appendLine("✘ 안 보임: ${missing.joinToString { ko(it) }} (판정 멈춤)")
                } else if (missingBase.isEmpty()) {
                    appendMeasure(judge, s, step.exerciseId, kind)
                    for (c in judge.explain(s.joints, session.baseline)) {
                        val mark = when (c.ok) {
                            true -> "✔"
                            false -> "✘"
                            null -> "–"
                        }
                        appendLine("$mark ${c.label}${if (c.detail.isNotEmpty()) " — ${c.detail}" else ""}")
                    }
                }
                appendJointQuality(judge.required, s.joints, likelihood)
            }
        }
    }.trimEnd()

    private fun StringBuilder.appendMeasure(judge: MoveJudge, s: RoutineStatus, id: String, kind: StepKind) {
        val m = s.measure ?: return
        val pct = (m / judge.target * 100).toInt()
        appendLine("측정: ${MoveJudge.MEASURE_LABELS[id] ?: id} (아래 ✘ 조건이 있으면 0)")
        val ok = m >= judge.target
        appendLine("${if (ok) "✔" else "✘"} ${fmt(m, judge.unit)} / 목표 ${fmt(judge.target, judge.unit)} ($pct%)")
        if (m < -0.3 * judge.target) appendLine("✘ 반대 방향으로 움직이고 있어요")
        val restAt = fmt(judge.target * RESTF, judge.unit)
        when {
            s.needRelease -> appendLine("⏸ 풀기 필요: ${restAt} 아래로 내려와야 다음 회 시작")
            s.inPose && kind is StepKind.Hold -> appendLine("● 유지 중 (${fmt(judge.target * HOLDF, judge.unit)} 아래로 떨어지면 끊김)")
            s.inPose && kind is StepKind.Reps -> appendLine("● 올라감 → ${restAt} 아래로 돌아오면 1회")
        }
    }

    /** Joints whose raw position wobbles most over the last second (in shoulder widths) and the least sure ones. */
    private fun StringBuilder.appendJointQuality(joints: Collection<Joint>, now: Map<Joint, JointPoint>, likelihood: Map<Joint, Float>) {
        val sw = if (Joint.LEFT_SHOULDER in now && Joint.RIGHT_SHOULDER in now) PoseGeometry.shoulderWidth(now) else 0.0
        if (sw > 0) {
            val wobble = joints.mapNotNull { j -> history[j]?.let { q -> spread(q)?.let { j to it / sw } } }
                .sortedByDescending { it.second }.take(3)
            if (wobble.isNotEmpty()) {
                val flag = if (wobble.first().second > JITTER_WARN) "✘" else " "
                appendLine("$flag 흔들림(1초, 어깨폭): ${wobble.joinToString { "${ko(it.first)} %.2f".format(it.second) }}")
            }
        }
        val unsure = joints.mapNotNull { j -> likelihood[j]?.let { j to it } }.filter { it.second < LIKELIHOOD_WARN }
        if (unsure.isNotEmpty()) appendLine("✘ 인식 불확실: ${unsure.joinToString { "${ko(it.first)} %.2f".format(it.second) }}")
    }

    /** Root-mean-square distance from the mean position, pixels; null with too few samples. */
    private fun spread(q: ArrayDeque<Pair<Long, JointPoint>>): Double? {
        if (q.size < 3) return null
        val mx = q.sumOf { it.second.x } / q.size
        val my = q.sumOf { it.second.y } / q.size
        return sqrt(q.sumOf { (it.second.x - mx) * (it.second.x - mx) + (it.second.y - my) * (it.second.y - my) } / q.size)
    }

    private fun fmt(v: Double, unit: MetricUnit) = when (unit) {
        MetricUnit.DEGREES -> "%.1f°".format(v)
        MetricUnit.PERCENT -> "%.0f%%".format(v * 100)
        MetricUnit.SHOULDER_WIDTHS -> "%.2f어깨폭".format(v)
    }

    companion object {
        private const val JITTER_WINDOW_MS = 1000L
        /** Above this (shoulder widths) a joint wobbles enough to flip a judge on its own. */
        private const val JITTER_WARN = 0.05
        private const val LIKELIHOOD_WARN = 0.7f
        private val HOLDF = RoutineSession.DEFAULT_HOLD_RELEASE
        private val RESTF = RoutineSession.DEFAULT_REST_FRACTION

        fun ko(i: Intensity) = when (i) {
            Intensity.LOW -> "약"
            Intensity.MEDIUM -> "중"
            Intensity.HIGH -> "강"
        }

        fun ko(j: Joint) = when (j) {
            Joint.NOSE -> "코"
            Joint.LEFT_EYE -> "왼눈"
            Joint.RIGHT_EYE -> "오른눈"
            Joint.LEFT_EAR -> "왼귀"
            Joint.RIGHT_EAR -> "오른귀"
            Joint.LEFT_SHOULDER -> "왼어깨"
            Joint.RIGHT_SHOULDER -> "오른어깨"
            Joint.LEFT_ELBOW -> "왼팔꿈치"
            Joint.RIGHT_ELBOW -> "오른팔꿈치"
            Joint.LEFT_WRIST -> "왼손목"
            Joint.RIGHT_WRIST -> "오른손목"
            Joint.LEFT_HIP -> "왼엉덩이"
            Joint.RIGHT_HIP -> "오른엉덩이"
            Joint.LEFT_KNEE -> "왼무릎"
            Joint.RIGHT_KNEE -> "오른무릎"
            Joint.LEFT_ANKLE -> "왼발목"
            Joint.RIGHT_ANKLE -> "오른발목"
            Joint.LEFT_PINKY -> "왼새끼"
            Joint.RIGHT_PINKY -> "오른새끼"
            Joint.LEFT_INDEX -> "왼검지"
            Joint.RIGHT_INDEX -> "오른검지"
            Joint.LEFT_THUMB -> "왼엄지"
            Joint.RIGHT_THUMB -> "오른엄지"
        }
    }
}
