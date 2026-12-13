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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.tts.neck.NeckActivity
import com.example.tts.neck.NeckDebtCalculator
import com.example.tts.neck.NeckLiveState
import com.example.tts.stretch.Stretch
import com.example.tts.stretch.StretchActivity
import com.example.tts.stretch.StretchKind
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Locale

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
    private lateinit var tvNeckDebt: TextView
    private lateinit var tvSitDebt: TextView
    private lateinit var tvSitState: TextView
    private lateinit var tvLastEval: TextView
    private lateinit var tvLog: TextView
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
        tvNeckTotal = findViewById(R.id.tvNeckTotal)
        progressNeck = findViewById(R.id.progressNeck)
        tvSitTotal = findViewById(R.id.tvSitTotal)
        progressSit = findViewById(R.id.progressSit)
        switchMonitoring = findViewById(R.id.switchMonitoring)
        tvNeckDebt = findViewById(R.id.tvNeckDebt)
        tvSitDebt = findViewById(R.id.tvSitDebt)
        tvSitState = findViewById(R.id.tvSitState)
        tvLastEval = findViewById(R.id.tvLastEval)
        tvLog = findViewById(R.id.tvLog)

        findViewById<TextView>(R.id.tvNeckThreshold).text = "/ %.0f".format(Stretch.THRESHOLD_N)
        findViewById<TextView>(R.id.tvSitThreshold).text = "/ %.0f".format(Stretch.THRESHOLD_S)
        findViewById<TextView>(R.id.tvTotalCaption).text =
            getString(R.string.main_total_caption, Stretch.THRESHOLD_N.toInt(), Stretch.THRESHOLD_S.toInt())
        switchMonitoring.setOnCheckedChangeListener { _, checked ->
            if (syncingSwitch) return@setOnCheckedChangeListener
            if (checked) turnOn() else {
                Stretch.disable(this)
                refreshUi()
            }
        }
        findViewById<View>(R.id.rowOpenNeck).setOnClickListener {
            startActivity(Intent(this, NeckActivity::class.java))
        }
        findViewById<View>(R.id.btnLanguage).setOnClickListener { AppLanguage.toggle(this) }
        btnStretchNeck = findViewById(R.id.btnStretchNeck)
        btnStretchBody = findViewById(R.id.btnStretchBody)
        btnStretchNeck.setOnClickListener { startActivity(StretchActivity.intent(this, StretchKind.NECK)) }
        btnStretchBody.setOnClickListener { startActivity(StretchActivity.intent(this, StretchKind.BODY)) }
        // Debug builds only: long-press opens the stretch test screen (every catalog move, skippable, criteria shown).
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            btnStretchNeck.setOnLongClickListener { startActivity(StretchActivity.testIntent(this, StretchKind.NECK)); true }
            btnStretchBody.setOnLongClickListener { startActivity(StretchActivity.testIntent(this, StretchKind.BODY)); true }
        }
        findViewById<View>(R.id.rowResetDebts).setOnClickListener { confirmResetDebts() }
        findViewById<View>(R.id.btnClearLog).setOnClickListener {
            tracker.clearLog()
            refreshUi()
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

    private fun confirmResetDebts() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.reset_d_title)
            .setMessage(R.string.reset_d_message)
            .setPositiveButton(R.string.reset) { _, _ -> resetDebts() }
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(this, R.color.red))
    }

    private fun resetDebts() {
        Stretch.resetDebtsSafely(this) {
            Toast.makeText(this, R.string.reset_d_done, Toast.LENGTH_SHORT).show()
            refreshUi()
        }
    }

    private fun refreshUi() {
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
        showProgress(dn, Stretch.THRESHOLD_N, tvNeckTotal, progressNeck)
        showProgress(ds, Stretch.THRESHOLD_S, tvSitTotal, progressSit)
        val neckFirst = Stretch.recommendedKind(this) == StretchKind.NECK
        emphasize(btnStretchNeck, neckFirst)
        emphasize(btnStretchBody, !neckFirst)

        tvNeckDebt.text = ONE_DECIMAL.format(dn)
        tvSitDebt.text = ONE_DECIMAL.format(ds)
        tvSitState.text = when {
            !tracker.isMonitoring() -> getString(R.string.tracking_off)
            tracker.isStill() -> getString(R.string.sit_still)
            else -> getString(R.string.sit_moving)
        }
        tvLastEval.text = Stretch.lastEvalAt(this).takeIf { it > 0 }
            ?.let { getString(R.string.last_eval, TIME_FORMAT.format(it)) } ?: getString(R.string.not_calculated)

        tvLog.text = tracker.getLog().lines().filter { it.isNotBlank() }
            .joinToString("\n") { describeLogLine(it) }
            .ifBlank { getString(R.string.no_records) }
    }

    /** One debt toward its own reminder threshold: value, bar, and orange once it is near. */
    private fun showProgress(debt: Double, threshold: Double, value: TextView, bar: LinearProgressIndicator) {
        val fraction = (debt / threshold).coerceIn(0.0, 1.0)
        value.text = ONE_DECIMAL.format(debt)
        bar.setProgressCompat((fraction * bar.max).toInt(), false)
        bar.setIndicatorColor(
            ContextCompat.getColor(this, if (fraction >= WARN_FRACTION) R.color.orange else R.color.tint)
        )
    }

    /** Filled for the suggested stretch, tinted for the other (one main action per screen). */
    private fun emphasize(button: MaterialButton, primary: Boolean) {
        button.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (primary) R.color.tint else R.color.tint_fill)
        )
        button.setTextColor(ContextCompat.getColor(this, if (primary) R.color.on_tint else R.color.tint_ink))
    }

    /** Stored lines look like "STILL ENTER @ 18:59:33"; show them in plain words. */
    private fun describeLogLine(line: String): String {
        val (event, time) = line.split(" @ ").let { it[0] to it.getOrElse(1) { "" } }
        val label = LOG_LABELS[event]?.let { getString(it) } ?: event
        return if (time.isEmpty()) label else "$time   $label"
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 1000L
        private const val WARN_FRACTION = 0.8
        private const val ONE_DECIMAL = "%.1f"
        private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        private val LOG_LABELS = mapOf(
            "STILL ENTER" to R.string.log_still_enter,
            "STILL EXIT" to R.string.log_still_exit,
            "WALKING ENTER" to R.string.log_walking_enter,
            "RUNNING ENTER" to R.string.log_running_enter,
        )
    }
}
