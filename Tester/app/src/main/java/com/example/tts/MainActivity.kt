package com.example.tts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.tts.neck.NeckActivity
import com.example.tts.neck.NeckCollectActivity
import com.example.tts.neck.NeckDebtCalculator
import com.example.tts.neck.NeckLiveState
import com.example.tts.stretch.Stretch
import com.example.tts.stretch.StretchActivity
import com.example.tts.stretch.StretchKind
import com.example.tts.study.Study
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlin.math.roundToInt

/** Setup and status home. Monitoring itself runs in NeckSensingService, independent of this screen. */
class MainActivity : AppCompatActivity() {

    private lateinit var tracker: SedentaryTracker
    private lateinit var statusDot: View
    private lateinit var tvStatus: TextView
    private lateinit var tvNeckTotal: TextView
    private lateinit var progressNeck: LinearProgressIndicator
    private lateinit var tvSitTotal: TextView
    private lateinit var progressSit: LinearProgressIndicator
    private lateinit var switchMonitoring: SwitchCompat
    private lateinit var tvNeckUntil: TextView
    private lateinit var tvSitUntil: TextView
    private lateinit var btnStretchNeck: MaterialButton
    private lateinit var btnStretchBody: MaterialButton

    /** Set while refreshUi syncs the switch, so the change isn't taken as a user tap. */
    private var syncingSwitch = false

    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshUi()
            refreshHandler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        // CAMERA is optional: without it the neck estimate falls back to phone tilt only.
        if (results.filterKeys { it != Manifest.permission.CAMERA }.values.all { it }) {
            startMonitoring()
        } else {
            Toast.makeText(this, R.string.permission_missing, Toast.LENGTH_LONG).show()
            refreshUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applyEdgeToEdge()

        tracker = SedentaryTracker(this)
        statusDot = findViewById(R.id.statusDot)
        tvStatus = findViewById(R.id.tvStatus)
        tvNeckTotal = findViewById(R.id.tvNeckValue)
        tvNeckUntil = findViewById(R.id.tvNeckUntil)
        progressNeck = findViewById(R.id.progressNeck)
        tvSitTotal = findViewById(R.id.tvSitValue)
        tvSitUntil = findViewById(R.id.tvSitUntil)
        progressSit = findViewById(R.id.progressSit)
        switchMonitoring = findViewById(R.id.switchMonitoring)
        switchMonitoring.setOnCheckedChangeListener { _, checked ->
            if (syncingSwitch) return@setOnCheckedChangeListener
            if (checked) turnOn() else {
                Stretch.disable(this)
                refreshUi()
            }
        }
        findViewById<View>(R.id.blockNeck).setOnClickListener { startActivity(Intent(this, NeckActivity::class.java)) }
        findViewById<View>(R.id.blockSit).setOnClickListener { startActivity(Intent(this, SittingActivity::class.java)) }
        findViewById<View>(R.id.rowCalibNotice).setOnClickListener {
            startActivity(Intent(this, NeckCollectActivity::class.java))
        }
        findViewById<View>(R.id.rowPersonalize).setOnClickListener {
            startActivity(Intent(this, PersonalizeActivity::class.java))
        }
        btnStretchNeck = findViewById(R.id.btnStretchNeck)
        btnStretchBody = findViewById(R.id.btnStretchBody)
        btnStretchNeck.setOnClickListener { startActivity(StretchActivity.intent(this, StretchKind.NECK)) }
        btnStretchBody.setOnClickListener { startActivity(StretchActivity.intent(this, StretchKind.BODY)) }
        // Debug builds only: long-press a stretch button for the test screen (every move, skippable, criteria shown).
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            btnStretchNeck.setOnLongClickListener { startActivity(StretchActivity.testIntent(this, StretchKind.NECK)); true }
            btnStretchBody.setOnLongClickListener { startActivity(StretchActivity.testIntent(this, StretchKind.BODY)); true }
            // Long-press the neck or sitting block to get that reminder now, without waiting for the debt to build up.
            findViewById<View>(R.id.blockNeck).setOnLongClickListener { Stretch.sendTestReminder(this, StretchKind.NECK); true }
            findViewById<View>(R.id.blockSit).setOnLongClickListener { Stretch.sendTestReminder(this, StretchKind.BODY); true }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshHandler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        refreshHandler.removeCallbacks(refreshRunnable)
    }

    /** Draw behind the system bars on every API level and pad the scroll content by their size instead. */
    private fun applyEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        // Otherwise 3-button navigation gets a white scrim that doesn't match the grouped background.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }
    }

    private fun turnOn() {
        val missing = (requiredPermissions() + Manifest.permission.CAMERA).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startMonitoring() else permissionLauncher.launch(missing.toTypedArray())
    }

    private fun requiredPermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun startMonitoring() {
        Stretch.enable(this)
        requestBatteryExemption()
        refreshHandler.postDelayed({ refreshUi() }, 300)
    }

    /** Without this, Samsung and other OEMs kill the service a while after the screen turns off. */
    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        val power = getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(packageName)) return
        startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        )
    }

    private fun refreshUi() {
        findViewById<View>(R.id.rowCalibNotice).visibility =
            if (NeckCollectActivity.isCalibrated(this)) View.GONE else View.VISIBLE
        val enabled = Stretch.isEnabled(this)
        val running = NeckLiveState.running

        syncingSwitch = true
        switchMonitoring.isChecked = enabled
        syncingSwitch = false

        val green = ContextCompat.getColor(this, R.color.green)
        val secondary = ContextCompat.getColor(this, R.color.secondary_label)
        statusDot.background.mutate().setTint(
            ContextCompat.getColor(this, if (running) R.color.green_dot else R.color.gray)
        )
        val (state, detail) = when {
            running -> getString(R.string.status_tracking) to " · " + getString(R.string.status_tracking_detail)
            enabled -> getString(R.string.status_starting) to ""
            else -> getString(R.string.status_off) to " · " + getString(R.string.status_off_detail)
        }
        tvStatus.setTextColor(secondary)
        tvStatus.text = SpannableString(state + detail).apply {
            if (running) setSpan(ForegroundColorSpan(green), 0, state.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        val dn = getSharedPreferences(NeckDebtCalculator.PREFS, MODE_PRIVATE)
            .getFloat(NeckDebtCalculator.KEY_DEBT, 0f).toDouble()
        val ds = tracker.getDebt()
        // The big numbers are what people understand (neck angle now, minutes sat); the debt toward the reminder
        // is the bar and the small line under it.
        val neckDeg = NeckLiveState.currentNeckDeg()
        tvNeckTotal.text = neckDeg?.let { getString(R.string.degrees, it.roundToInt()) } ?: "-"
        // No angle while the phone is down or not in use: say so, so the dash doesn't look broken.
        tvNeckUntil.text = Stretch.neckUntilText(this, dn).let {
            if (neckDeg == null && running) getString(R.string.neck_angle_waiting) + " · " + it else it
        }
        showProgress(dn, Stretch.THRESHOLD_N, progressNeck)
        tvSitTotal.text = getString(R.string.minutes, Stretch.sittingMinutes(ds))
        tvSitUntil.text = Stretch.sittingUntilText(this, ds)
        showProgress(ds, Stretch.THRESHOLD_S, progressSit)
        // Condition B: no posture numbers, only the timer to the next reminder.
        val timed = Study.isTimed(this)
        // The title is the study mode, so a participant can confirm it at a glance (conditions are not named).
        findViewById<TextView>(R.id.tvTitle).setText(if (timed) R.string.study_mode_b else R.string.study_mode_a)
        findViewById<View>(R.id.blockNeck).visibility = if (timed) View.GONE else View.VISIBLE
        findViewById<View>(R.id.blockSit).visibility = if (timed) View.GONE else View.VISIBLE
        findViewById<View>(R.id.blockTimer).visibility = if (timed) View.VISIBLE else View.GONE
        if (timed) {
            findViewById<TextView>(R.id.tvTimerValue).text =
                if (running) getString(R.string.minutes, Study.minutesLeft(this)) else "-"
            findViewById<TextView>(R.id.tvTimerNext).setText(
                if (Study.nextKind(this) == StretchKind.NECK) R.string.timer_next_neck else R.string.timer_next_body
            )
        }
        val neckFirst = Stretch.recommendedKind(this) == StretchKind.NECK
        emphasize(btnStretchNeck, neckFirst)
        emphasize(btnStretchBody, !neckFirst)
    }

    /** Bar toward the reminder: green while far, orange from halfway, red once it is near. */
    private fun showProgress(debt: Double, threshold: Double, bar: LinearProgressIndicator) {
        val fraction = (debt / threshold).coerceIn(0.0, 1.0)
        bar.setProgressCompat((fraction * bar.max).toInt(), false)
        val color = when {
            fraction >= RED_FRACTION -> R.color.red
            fraction >= ORANGE_FRACTION -> R.color.orange
            else -> R.color.green_dot
        }
        bar.setIndicatorColor(ContextCompat.getColor(this, color))
    }

    /** Monochrome: solid label color for the suggested stretch, light gray for the other (one main action per screen). */
    private fun emphasize(button: MaterialButton, primary: Boolean) {
        button.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (primary) R.color.label else R.color.track)
        )
        button.setTextColor(ContextCompat.getColor(this, if (primary) R.color.secondary_grouped_bg else R.color.label))
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 1000L
        private const val ORANGE_FRACTION = 0.5
        private const val RED_FRACTION = 0.8
    }
}
