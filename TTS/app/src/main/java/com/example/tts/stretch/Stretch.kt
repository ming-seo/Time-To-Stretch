package com.example.tts.stretch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.tts.ActivityTransitionReceiver
import com.example.tts.AppLanguage
import com.example.tts.MainActivity
import com.example.tts.R
import com.example.tts.SedentaryTracker
import com.example.tts.neck.NeckDebtCalculator
import com.example.tts.neck.NeckSensingService
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity

/**
 * Glue between the two detectors: NeckSensingService is the single background engine, and calls
 * [onServiceStart], [onServiceStop] and [onNeckDebt] (once per 60 s cycle). Here D_s is read alongside
 * D_n and each is judged on its own: a neck reminder when D_n crosses [THRESHOLD_N], a sitting reminder
 * when D_s crosses [THRESHOLD_S], each with its own cooldown.
 */
object Stretch {

    /** User turned background monitoring on: start the engine now and again after reboot. */
    fun enable(context: Context) {
        prefs(context).edit { putBoolean(KEY_ENABLED, true) }
        ContextCompat.startForegroundService(context, Intent(context, NeckSensingService::class.java))
    }

    fun disable(context: Context) {
        prefs(context).edit { putBoolean(KEY_ENABLED, false) }
        context.stopService(Intent(context, NeckSensingService::class.java))
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    /**
     * The service's own start/stop also sets [KEY_ENABLED], so however it is started or stopped
     * the on/off state stays consistent. A process kill skips
     * onDestroy, so the flag stays on and the service comes back via START_STICKY or [BootReceiver].
     * Some OEMs (Samsung) do run onDestroy at power-off, so a stop after [onShutdown] keeps the flag.
     */
    fun onServiceStart(context: Context) {
        prefs(context).edit {
            putBoolean(KEY_ENABLED, true)
            putBoolean(KEY_SHUTTING_DOWN, false)
        }
        SedentaryTracker(context).start()
        registerTransitions(context)
    }

    fun onShutdown(context: Context) {
        prefs(context).edit(commit = true) { putBoolean(KEY_SHUTTING_DOWN, true) }
    }

    fun onBoot(context: Context) {
        prefs(context).edit { putBoolean(KEY_SHUTTING_DOWN, false) }
    }

    fun onServiceStop(context: Context) {
        val prefs = prefs(context)
        if (!prefs.getBoolean(KEY_SHUTTING_DOWN, false)) {
            prefs.edit(commit = true) { putBoolean(KEY_ENABLED, false) }
        }
        ActivityRecognition.getClient(context).removeActivityTransitionUpdates(transitionPendingIntent(context))
        SedentaryTracker(context).stop()
    }

    fun onNeckDebt(context: Context, dn: Double) {
        val ds = SedentaryTracker(context).getDebt()
        val now = System.currentTimeMillis()
        val prefs = prefs(context)
        prefs.edit { putLong(KEY_LAST_EVAL_AT, now) }
        Log.d(TAG, "D_n=%.2f D_s=%.2f".format(dn, ds))

        if (dn >= THRESHOLD_N && now - prefs.getLong(KEY_LAST_NECK_NOTIFIED_AT, 0L) >= COOLDOWN_MS) {
            notifyStretch(context, R.string.stretch_reason_neck, "D_n", dn, THRESHOLD_N, NECK_NOTIFICATION_ID)
            prefs.edit { putLong(KEY_LAST_NECK_NOTIFIED_AT, now) }
        }
        if (ds >= THRESHOLD_S && now - prefs.getLong(KEY_LAST_SIT_NOTIFIED_AT, 0L) >= COOLDOWN_MS) {
            notifyStretch(context, R.string.stretch_reason_sit, "D_s", ds, THRESHOLD_S, SIT_NOTIFICATION_ID)
            prefs.edit { putLong(KEY_LAST_SIT_NOTIFIED_AT, now) }
        }
    }

    /**
     * Zeroes D_n, D_s and both reminder cooldowns. Call only while the service is stopped:
     * NeckSensingService keeps D_n in memory and would write the old value back on its next cycle.
     */
    fun resetDebts(context: Context) {
        context.getSharedPreferences(NeckDebtCalculator.PREFS, Context.MODE_PRIVATE)
            .edit { putFloat(NeckDebtCalculator.KEY_DEBT, 0f) }
        SedentaryTracker(context).resetDebt()
        prefs(context).edit {
            remove(KEY_LAST_NECK_NOTIFIED_AT)
            remove(KEY_LAST_SIT_NOTIFIED_AT)
        }
    }

    fun lastEvalAt(context: Context): Long = prefs(context).getLong(KEY_LAST_EVAL_AT, 0L)

    private fun registerTransitions(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "ACTIVITY_RECOGNITION not granted; D_s will not update")
            return
        }
        val transitions = listOf(
            transition(DetectedActivity.STILL, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.STILL, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
            transition(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
            transition(DetectedActivity.RUNNING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
        )
        ActivityRecognition.getClient(context)
            .requestActivityTransitionUpdates(ActivityTransitionRequest(transitions), transitionPendingIntent(context))
            .addOnSuccessListener { Log.d(TAG, "activity transitions registered") }
            .addOnFailureListener { Log.e(TAG, "activity transition registration failed", it) }
    }

    private fun transition(activity: Int, type: Int) =
        ActivityTransition.Builder().setActivityType(activity).setActivityTransition(type).build()

    private fun transitionPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        TRANSITION_REQUEST_CODE,
        Intent(context, ActivityTransitionReceiver::class.java),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun notifyStretch(
        context: Context,
        reasonRes: Int,
        label: String,
        debt: Double,
        threshold: Double,
        notificationId: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val localized = AppLanguage.wrap(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, localized.getString(R.string.channel_stretch), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val reason = localized.getString(reasonRes)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(localized.getString(R.string.stretch_title))
            .setContentText("$reason ($label = %.1f / %.0f)".format(debt, threshold))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationId, notification)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val TAG = "Stretch"
    private const val PREFS = "stretch"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SHUTTING_DOWN = "shutting_down"
    private const val KEY_LAST_EVAL_AT = "last_eval_at"
    private const val KEY_LAST_NECK_NOTIFIED_AT = "last_neck_notified_at"
    private const val KEY_LAST_SIT_NOTIFIED_AT = "last_sit_notified_at"
    private const val CHANNEL_ID = "stretch_reminder"
    private const val NECK_NOTIFICATION_ID = 3001
    private const val SIT_NOTIFICATION_ID = 3002
    private const val TRANSITION_REQUEST_CODE = 1001

    /**
     * D_n grows 1/min while bent at 15° (more at larger angles), so 20 ≈ 20 min of bent use: smartphone
     * fatigue and pain rose at 20–30 min but not at 10 min (Kim & Koo 2016), and 20-min microbreaks cut
     * discomfort most (McLean et al. 2001). Design doc §8.
     */
    const val THRESHOLD_N = 20.0

    /** D_s grows 1/min while STILL: a light walking break every 30 min (Dempsey et al. 2016). */
    const val THRESHOLD_S = 30.0

    /** Per reminder type, so a neck reminder does not hold back a sitting one. */
    private const val COOLDOWN_MS = 30 * 60_000L
}
