package com.example.tts

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.tts.neck.NeckLiveState
import com.example.tts.stretch.Stretch

/** Sitting time in detail: whether you are still now, sitting minutes, minutes to the reminder, and the activity log. */
class SittingActivity : AppCompatActivity() {

    private lateinit var tracker: SedentaryTracker
    private lateinit var tvState: TextView
    private lateinit var tvMinutes: TextView
    private lateinit var tvUntil: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvOff: TextView

    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshUi()
            refreshHandler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sitting)
        setTitle(R.string.sit_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        tracker = SedentaryTracker(this)
        tvState = findViewById(R.id.tvSitState)
        tvMinutes = findViewById(R.id.tvSitMinutes)
        tvUntil = findViewById(R.id.tvSitUntil)
        tvLog = findViewById(R.id.tvLog)
        tvOff = findViewById(R.id.tvOff)
        findViewById<TextView>(R.id.btnClearLog).setOnClickListener {
            tracker.clearLog()
            refreshUi()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onResume() {
        super.onResume()
        refreshHandler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        refreshHandler.removeCallbacks(refreshRunnable)
    }

    private fun refreshUi() {
        // Same notice as the neck screen: off, or switched on but the service hasn't started yet.
        tvOff.visibility = if (NeckLiveState.running) View.GONE else View.VISIBLE
        tvOff.setText(if (Stretch.isEnabled(this)) R.string.neck_tracking_starting else R.string.neck_tracking_off)
        val ds = tracker.getDebt()
        tvState.text = getString(
            when {
                !tracker.isMonitoring() -> R.string.sit_state_off
                tracker.isStill() -> R.string.sit_state_still
                else -> R.string.sit_state_moving
            },
        )
        tvMinutes.text = getString(R.string.minutes, Stretch.sittingMinutes(ds))
        tvUntil.text = Stretch.sittingUntilText(this, ds)
        tvLog.text = tracker.getLog().lines().filter { it.isNotBlank() }
            .joinToString("\n") { describeLogLine(it) }
            .ifBlank { getString(R.string.no_records) }
    }

    /** Stored lines look like "STILL ENTER @ 18:59:33"; show them in plain words. */
    private fun describeLogLine(line: String): String {
        val (event, time) = line.split(" @ ").let { it[0] to it.getOrElse(1) { "" } }
        val label = LOG_LABELS[event]?.let { getString(it) } ?: event
        return if (time.isEmpty()) label else "$time   $label"
    }

    companion object {
        private const val REFRESH_MS = 1000L
        private val LOG_LABELS = mapOf(
            "STILL ENTER" to R.string.log_still_enter,
            "STILL EXIT" to R.string.log_still_exit,
            "WALKING ENTER" to R.string.log_walking_enter,
            "RUNNING ENTER" to R.string.log_running_enter,
        )
    }
}
