package com.example.tts.neck

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.tts.R
import com.example.tts.stretch.Stretch

/**
 * "My neck posture": what the background sensing reads right now and over the last minute, in plain words, and how
 * close the neck reminder is. Calibration (NeckCollectActivity) is opened from Settings.
 */
class NeckActivity : AppCompatActivity() {

    private lateinit var tvTilt: TextView
    private lateinit var tvThetaC: TextView
    private lateinit var tvScreenInUse: TextView
    private lateinit var tvLastCycle: TextView
    private lateinit var tvDebt: TextView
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
        setContentView(R.layout.activity_neck)
        setTitle(R.string.neck_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        tvTilt = findViewById(R.id.tvTilt)
        tvThetaC = findViewById(R.id.tvThetaC)
        tvScreenInUse = findViewById(R.id.tvScreenInUse)
        tvLastCycle = findViewById(R.id.tvLastCycle)
        tvDebt = findViewById(R.id.tvDebt)
        tvOff = findViewById(R.id.tvOff)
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
        val state = NeckLiveState
        val dash = getString(R.string.neck_none)
        tvOff.visibility = if (state.running) View.GONE else View.VISIBLE
        tvOff.setText(if (Stretch.isEnabled(this)) R.string.neck_tracking_starting else R.string.neck_tracking_off)
        tvThetaC.text = state.currentNeckDeg()?.let { deg(it) } ?: dash
        tvTilt.text = state.currentTilt?.let { deg(it) } ?: dash
        tvScreenInUse.text = if (!state.running) dash else getString(if (state.screenInUse) R.string.yes else R.string.no)
        tvLastCycle.text = state.lastState?.let { getString(stateLabel(it)) } ?: dash
        val debt = getSharedPreferences(NeckDebtCalculator.PREFS, MODE_PRIVATE).getFloat(NeckDebtCalculator.KEY_DEBT, 0f)
        tvDebt.text = Stretch.neckUntilText(this, debt.toDouble())
    }

    private fun stateLabel(s: NeckState): Int = when (s) {
        NeckState.BENT -> R.string.neck_state_bent
        NeckState.UPRIGHT -> R.string.neck_state_upright
        NeckState.NOT_IN_USE -> R.string.neck_state_not_in_use
        NeckState.STATIC_DEVICE -> R.string.neck_state_static
        NeckState.SUPINE_LIKE, NeckState.SIDE_LYING_LIKE -> R.string.neck_state_lying
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun deg(v: Double): String = "%.0f°".format(v)


    companion object {
        private const val REFRESH_MS = 1000L
    }
}
