package com.example.tts.stretch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PointF
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.tts.R
import com.example.tts.neck.KeypointOverlayView
import com.example.tts.neck.NeckLiveState
import com.example.tts.stretch.catalog.Category
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Posture
import com.example.tts.stretch.catalog.Routine
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.catalog.StretchCatalog
import com.example.tts.stretch.pose.Joint
import com.example.tts.stretch.pose.JointPoint
import com.example.tts.stretch.routine.PersonalRoutine
import com.example.tts.study.Study
import com.example.tts.study.StudyLog
import com.example.tts.stretch.routine.RoutinePhase
import com.example.tts.stretch.routine.RoutineSession
import com.example.tts.stretch.routine.RoutineStatus
import com.example.tts.stretch.routine.StepKind
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Runs one of the catalog's basic routines (neck → neck_sitting, full body → full_body_standing) with the phone propped
 * up facing the user, and checks each step on device from ML Kit pose joints ([RoutineSession], [MoveJudge]). Steps
 * are shown with the catalog's figures and text and spoken aloud. Finishing pays back that kind's debt.
 */
class StretchActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var kind: StretchKind
    private lateinit var catalog: StretchCatalog
    private lateinit var routine: Routine
    private lateinit var session: RoutineSession

    private lateinit var previewView: PreviewView
    private lateinit var overlayView: KeypointOverlayView
    private lateinit var ivGuide: ImageView
    private lateinit var tvStep: TextView
    private lateinit var tvInstruction: TextView
    private lateinit var tvHint: TextView
    private lateinit var tvCount: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var progressHold: LinearProgressIndicator
    private lateinit var btnClose: MaterialButton
    private lateinit var btnPain: MaterialButton

    /** Debug test screen: every catalog move of one category, free to skip, with the judge's criteria spelled out. */
    private var testMode = false
    private var testIntensity = Intensity.MEDIUM
    private lateinit var tvDebug: TextView
    private lateinit var btnDebugIntensity: MaterialButton
    private val debugPanel = StretchDebugPanel()
    private var likelihoods: Map<Joint, Float> = emptyMap()
    private var lastDebugMs = 0L

    private var completed = false
    private var lastLogMs = 0L
    /** What was last spoken, so each step / release / finish is announced once. */
    private var spokenKey: String? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    // The accurate model holds up better against busy backgrounds; stretches are slow, so its frame rate is enough.
    private val poseDetector: PoseDetector = PoseDetection.getClient(
        AccuratePoseDetectorOptions.Builder().setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE).build()
    )

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else {
            Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_stretch)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        kind = intent.getStringExtra(EXTRA_KIND)?.let { StretchKind.valueOf(it) } ?: Stretch.recommendedKind(this)
        testMode = intent.getBooleanExtra(EXTRA_TEST, false)
        setTitle(if (kind == StretchKind.NECK) R.string.stretch_screen_title else R.string.stretch_body_title)

        catalog = StretchCatalog.load(this)
        val timed = Study.isTimed(this)
        // The moves the user chose (Settings), at their intensity, with moves using a body part they marked as hard
        // to move swapped for similar ones.
        routine = PersonalRoutine.routine(
            catalog,
            baseRoutine(catalog, kind),
            categoryOf(kind),
            // Condition B (comparison) has no personalization: medium intensity, the basic routine.
            if (timed) Intensity.MEDIUM else Personalization.intensity(this),
            if (timed) emptySet() else Personalization.hardParts(this),
            if (timed) null else Personalization.moves(this, kind),
        )
        if (!testMode && routine.items.isEmpty()) {
            Toast.makeText(this, R.string.stretch_no_moves, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        session = newSession()
        if (!testMode) {
            StudyLog.event(
                this, "stretch_open", kind,
                (if (intent.getBooleanExtra(EXTRA_FROM_REMINDER, false)) "reminder" else "app") + ";" +
                    routine.items.joinToString("|") { it.exerciseId + (it.side?.let { s -> ":" + s.name } ?: "") },
            )
        }

        previewView = findViewById(R.id.previewView)
        overlayView = findViewById(R.id.overlayView)
        ivGuide = findViewById(R.id.ivGuide)
        tvStep = findViewById(R.id.tvStep)
        tvInstruction = findViewById(R.id.tvInstruction)
        tvHint = findViewById(R.id.tvHint)
        tvCount = findViewById(R.id.tvCount)
        tvFeedback = findViewById(R.id.tvFeedback)
        progressHold = findViewById(R.id.progressHold)
        btnClose = findViewById(R.id.btnClose)
        btnClose.setOnClickListener { finish() }
        btnPain = findViewById(R.id.btnPain)
        btnPain.setOnClickListener { onPain() }
        if (testMode) setUpTestControls()

        // The phone sits on a desk or stand an arm's length or more away: keep the key text readable from there.
        tvInstruction.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        tvFeedback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        tvCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        tts = TextToSpeech(this, this)

        render(session.update(System.currentTimeMillis(), emptyMap()))
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun newSession(): RoutineSession = RoutineSession(
        if (testMode) {
            RoutineSession.testSteps(catalog, if (kind == StretchKind.NECK) Category.NECK else Category.FULL_BODY, testIntensity)
        } else {
            RoutineSession.steps(catalog, routine)
        },
    )

    private fun setUpTestControls() {
        title = "[테스트] $title"
        tvDebug = findViewById(R.id.tvDebug)
        tvDebug.visibility = View.VISIBLE
        findViewById<View>(R.id.debugControls).visibility = View.VISIBLE
        btnDebugIntensity = findViewById(R.id.btnDebugIntensity)
        btnDebugIntensity.text = "강도: ${StretchDebugPanel.ko(testIntensity)}"
        findViewById<View>(R.id.btnDebugPrev).setOnClickListener {
            session.jumpTo(currentStepIndex() - 1)
            spokenKey = null
        }
        findViewById<View>(R.id.btnDebugNext).setOnClickListener {
            session.jumpTo(currentStepIndex() + 1)
            spokenKey = null
        }
        findViewById<View>(R.id.btnDebugBaseline).setOnClickListener { session.rebaseline() }
        // A new intensity means new targets and hold times: rebuild the steps, stay on the same one, retake the baseline.
        btnDebugIntensity.setOnClickListener {
            val at = currentStepIndex()
            testIntensity = Intensity.values()[(testIntensity.ordinal + 1) % Intensity.values().size]
            btnDebugIntensity.text = "강도: ${StretchDebugPanel.ko(testIntensity)}"
            session = newSession()
            session.jumpTo(at)
            session.rebaseline()
            spokenKey = null
        }
    }

    private var lastStatus: RoutineStatus? = null

    /** The step on screen; after the last one, the last step (so "previous" goes back from the end). */
    private fun currentStepIndex(): Int = lastStatus?.let { if (it.phase == RoutinePhase.DONE) it.stepCount else it.stepIndex } ?: 0

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        engine.language = resources.configuration.locales[0]
        ttsReady = true
        pendingSpeech?.let { speak(it) }
    }

    // The background service's own camera bursts skip while this flag is set, so the two never fight for the camera.
    override fun onResume() {
        super.onResume()
        NeckLiveState.collectScreenOpen = true
    }

    override fun onPause() {
        super.onPause()
        NeckLiveState.collectScreenOpen = false
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!testMode && !completed && ::session.isInitialized) StudyLog.event(this, "stretch_quit", kind, lastStatus?.step?.exerciseId.orEmpty())
        analysisExecutor.shutdown()
        poseDetector.close()
        tts?.shutdown()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor, ::analyze) }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                Toast.makeText(this, getString(R.string.camera_open_failed, e.message), Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image ?: run { imageProxy.close(); return }
        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightW = if (rotation % 180 == 0) imageProxy.width else imageProxy.height
        val uprightH = if (rotation % 180 == 0) imageProxy.height else imageProxy.width
        val main = ContextCompat.getMainExecutor(this)
        poseDetector.process(InputImage.fromMediaImage(mediaImage, rotation))
            .addOnSuccessListener(main) { onFrame(it, uprightW, uprightH) }
            .addOnFailureListener(main) { onFrame(null, uprightW, uprightH) }
            .addOnCompleteListener { imageProxy.close() }
    }

    private fun onFrame(pose: Pose?, imageW: Int, imageH: Int) {
        if (completed) return
        val joints = buildMap {
            for ((joint, type) in LANDMARKS) {
                val lm = pose?.getPoseLandmark(type) ?: continue
                if (lm.inFrameLikelihood >= MIN_LIKELIHOOD) put(joint, JointPoint(lm.position3D.x.toDouble(), lm.position3D.y.toDouble(), lm.position3D.z.toDouble()))
            }
        }
        val now = System.currentTimeMillis()
        val status = session.update(now, joints)
        lastStatus = status
        overlayView.setPoints(imageW, imageH, status.joints.values.map { PointF(it.x.toFloat(), it.y.toFloat()) })
        render(status)
        if (testMode) {
            debugPanel.record(now, joints)
            likelihoods = LANDMARKS.mapNotNull { (joint, type) ->
                pose?.getPoseLandmark(type)?.let { joint to it.inFrameLikelihood }
            }.toMap()
            if (now - lastDebugMs >= DEBUG_INTERVAL_MS) {
                lastDebugMs = now
                tvDebug.text = debugPanel.text(status, session, { id -> catalog.exercise(id)?.name?.get(this).orEmpty() }, likelihoods)
            }
        }
        if (now - lastLogMs >= LOG_INTERVAL_MS) {
            lastLogMs = now
            logStatus(status)
        }
        if (status.phase == RoutinePhase.DONE && !testMode) complete()
    }

    /** Once a second: which step, which needed joints are missing, and the measure against its target (for tuning). */
    private fun logStatus(s: RoutineStatus) {
        val step = s.step
        val judge = step?.judge
        val missing = judge?.required?.filterNot { it in s.joints.keys }.orEmpty()
        Log.d(
            TAG,
            "phase=${s.phase} step=${step?.exerciseId}/${step?.intensity}/${step?.side} reps=${s.repsDone}/${s.repCount} " +
                "visible=${s.visible} missing=$missing inPose=${s.inPose} release=${s.needRelease} " +
                "measure=${s.measure?.let { "%.2f".format(it) }} target=${judge?.target} seen=${s.joints.keys.size}",
        )
    }

    /**
     * "It hurts": skip the move now and go on; the routine still counts as done at the end. Each skip is recorded
     * per move (not on the test screen) so later personalization can leave out moves that keep hurting.
     */
    private fun onPain() {
        val step = lastStatus?.step ?: return
        session.skip()
        if (!testMode) {
            Stretch.recordPainSkip(this, step.exerciseId)
            Personalization.recordPainSkip(this, PainSkip(System.currentTimeMillis(), step.exerciseId, step.side, kind))
        }
        if (!testMode) StudyLog.event(this, "pain_skip", kind, step.exerciseId + (step.side?.let { ":" + it.name } ?: ""))
        Log.d(TAG, "pain skip ${step.exerciseId}/${step.side}")
        Toast.makeText(this, R.string.stretch_pain_skipped, Toast.LENGTH_SHORT).show()
    }

    private fun complete() {
        completed = true
        if (!testMode) StudyLog.event(this, "stretch_done", kind)
        Stretch.onStretchCompleted(this, kind) {
            if (isDestroyed) return@onStretchCompleted
            tvHint.setText(if (kind == StretchKind.NECK) R.string.stretch_done_hint_neck else R.string.stretch_done_hint_body)
            btnClose.visibility = View.VISIBLE
        }
    }

    private fun render(s: RoutineStatus) {
        btnPain.visibility = if (s.phase == RoutinePhase.STEP) View.VISIBLE else View.GONE
        progressHold.setProgressCompat((s.progress * progressHold.max).toInt(), true)
        progressHold.setIndicatorColor(ContextCompat.getColor(this, if (s.inPose) R.color.green_dot else R.color.tint))
        tvFeedback.setTextColor(ContextCompat.getColor(this, if (s.inPose) R.color.green else R.color.secondary_label))
        when (s.phase) {
            RoutinePhase.BASELINE -> renderBaseline(s)
            RoutinePhase.STEP -> renderStep(s)
            RoutinePhase.DONE -> {
                ivGuide.visibility = View.GONE
                tvStep.text = ""
                tvInstruction.setText(R.string.stretch_done_title)
                tvCount.text = ""
                tvFeedback.text = ""
                announce("done", getString(R.string.stretch_done_title))
            }
        }
    }

    private fun renderBaseline(s: RoutineStatus) {
        val sitting = if (testMode) kind == StretchKind.NECK else routine.posture == Posture.SITTING
        ivGuide.visibility = View.GONE
        tvStep.text = ""
        tvInstruction.setText(if (sitting) R.string.routine_baseline_sitting else R.string.body_baseline)
        tvHint.setText(if (sitting) R.string.routine_baseline_sitting_hint else R.string.body_baseline_hint)
        tvCount.text = ""
        tvFeedback.text = if (s.visible) "" else getString(R.string.body_step_back)
        announce("baseline", tvInstruction.text.toString())
    }

    private fun renderStep(s: RoutineStatus) {
        val step = s.step ?: return
        val exercise = requireNotNull(catalog.exercise(step.exerciseId))
        val name = exercise.name.get(this)
        val title = step.side?.let { getString(R.string.step_title_side, name, sideLabel(it)) } ?: name
        tvStep.text = getString(R.string.stretch_step, s.stepIndex + 1, s.stepCount)
        tvInstruction.text = title
        tvHint.text = step.variant.rom.get(this)
        tvCount.text = when (val k = step.kind) {
            is StepKind.Hold -> getString(R.string.count_hold, (s.repsDone + 1).coerceAtMost(k.reps), k.reps, (k.holdMs / 1000).toInt())
            is StepKind.Reps -> getString(R.string.count_reps, s.repsDone, k.reps)
            is StepKind.Timed -> getString(R.string.count_timed, (k.durationMs / 1000).toInt())
        }
        showGuide(step.variant.images, step.actingSide)
        val judge = step.judge
        tvFeedback.text = when {
            judge == null || step.kind is StepKind.Timed -> getString(R.string.follow_picture)
            !s.visible -> getString(R.string.body_not_visible)
            s.needRelease -> getString(R.string.release_pose)
            s.inPose -> getString(R.string.stretch_hold)
            else -> getString(R.string.stretch_more, ((s.measure ?: 0.0) / judge.target * 100).roundToInt().coerceIn(0, 99))
        }
        announce("step${s.stepIndex}", title)
        if (s.needRelease) announce("release${s.stepIndex}-${s.repsDone}", getString(R.string.release_pose))
    }

    /**
     * The catalog draws the working side as the figure's own right, photo-style (it appears on the viewer's left).
     * The camera preview is a mirror, where the user's right appears on the right, so the figure is flipped for the
     * right side and left as drawn for the left. Dynamic moves alternate their start and end figures.
     */
    private fun showGuide(images: List<String>, side: Side?) {
        if (images.isEmpty()) {
            ivGuide.visibility = View.GONE
            return
        }
        val name = images[((System.currentTimeMillis() / FIGURE_FLIP_MS) % images.size).toInt()]
        val resId = resources.getIdentifier(name, "drawable", packageName)
        if (resId == 0) {
            ivGuide.visibility = View.GONE
            return
        }
        ivGuide.setImageResource(resId)
        ivGuide.scaleX = if (side == Side.RIGHT) -1f else 1f
        ivGuide.visibility = View.VISIBLE
    }

    private fun sideLabel(side: Side) = getString(if (side == Side.RIGHT) R.string.side_right else R.string.side_left)

    private fun announce(key: String, text: String) {
        if (key == spokenKey) return
        spokenKey = key
        speak(text)
    }

    private fun speak(text: String) {
        val engine = tts
        if (!ttsReady || engine == null) {
            pendingSpeech = text
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, text)
    }

    companion object {
        private const val TAG = "StretchActivity"
        private const val EXTRA_KIND = "kind"
        private const val NECK_ROUTINE = "neck_sitting"
        private const val BODY_ROUTINE = "full_body_standing"

        /** The basic routine of [kind]: its posture and default moves. */
        fun baseRoutine(catalog: StretchCatalog, kind: StretchKind) =
            catalog.routines.first { it.id == if (kind == StretchKind.NECK) NECK_ROUTINE else BODY_ROUTINE }

        fun categoryOf(kind: StretchKind) = if (kind == StretchKind.NECK) Category.NECK else Category.FULL_BODY
        private const val MIN_LIKELIHOOD = 0.4f
        private const val FIGURE_FLIP_MS = 900L
        private const val LOG_INTERVAL_MS = 1000L
        private const val DEBUG_INTERVAL_MS = 200L
        private const val EXTRA_TEST = "test"
        private const val EXTRA_FROM_REMINDER = "from_reminder"

        fun intent(context: Context, kind: StretchKind, fromReminder: Boolean = false): Intent =
            Intent(context, StretchActivity::class.java).putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_FROM_REMINDER, fromReminder)

        /** Debug test screen: every catalog move of [kind]'s category, skippable, criteria shown. Pays back no debt. */
        fun testIntent(context: Context, kind: StretchKind): Intent = intent(context, kind).putExtra(EXTRA_TEST, true)

        private val LANDMARKS = mapOf(
            Joint.NOSE to PoseLandmark.NOSE,
            Joint.LEFT_EYE to PoseLandmark.LEFT_EYE, Joint.RIGHT_EYE to PoseLandmark.RIGHT_EYE,
            Joint.LEFT_EAR to PoseLandmark.LEFT_EAR, Joint.RIGHT_EAR to PoseLandmark.RIGHT_EAR,
            Joint.LEFT_SHOULDER to PoseLandmark.LEFT_SHOULDER, Joint.RIGHT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            Joint.LEFT_ELBOW to PoseLandmark.LEFT_ELBOW, Joint.RIGHT_ELBOW to PoseLandmark.RIGHT_ELBOW,
            Joint.LEFT_WRIST to PoseLandmark.LEFT_WRIST, Joint.RIGHT_WRIST to PoseLandmark.RIGHT_WRIST,
            Joint.LEFT_HIP to PoseLandmark.LEFT_HIP, Joint.RIGHT_HIP to PoseLandmark.RIGHT_HIP,
            Joint.LEFT_KNEE to PoseLandmark.LEFT_KNEE, Joint.RIGHT_KNEE to PoseLandmark.RIGHT_KNEE,
            Joint.LEFT_ANKLE to PoseLandmark.LEFT_ANKLE, Joint.RIGHT_ANKLE to PoseLandmark.RIGHT_ANKLE,
            Joint.LEFT_PINKY to PoseLandmark.LEFT_PINKY, Joint.RIGHT_PINKY to PoseLandmark.RIGHT_PINKY,
            Joint.LEFT_INDEX to PoseLandmark.LEFT_INDEX, Joint.RIGHT_INDEX to PoseLandmark.RIGHT_INDEX,
            Joint.LEFT_THUMB to PoseLandmark.LEFT_THUMB, Joint.RIGHT_THUMB to PoseLandmark.RIGHT_THUMB,
        )
    }
}
