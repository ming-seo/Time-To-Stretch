package com.example.tts.stretch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.tts.ActivityTransitionReceiver
import com.example.tts.AppLanguage
import com.example.tts.R
import com.example.tts.SedentaryTracker
import com.example.tts.neck.NeckDebtCalculator
import com.example.tts.neck.NeckLiveState
import com.example.tts.neck.NeckSensingService
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity
import com.example.tts.study.Study
import com.example.tts.study.StudyLog
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Glue between the two detectors: NeckSensingService is the single background engine, and calls
 * [onServiceStart], [onServiceStop] and [onNeckDebt] (once per 60 s cycle). Here D_s is read alongside
 * D_n and each is judged on its own: a neck reminder when D_n crosses [THRESHOLD_N], a sitting reminder
 * when D_s crosses [THRESHOLD_S], each with its own cooldown.
 */
enum class StretchKind { NECK, BODY }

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
        Study.onTrackingStart(context)
        StudyLog.event(context, "tracking_on")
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
        StudyLog.event(context, "tracking_off")
    }

    fun onNeckDebt(context: Context, dn: Double) {
        val ds = SedentaryTracker(context).getDebt()
        val now = System.currentTimeMillis()
        val prefs = prefs(context)
        prefs.edit { putLong(KEY_LAST_EVAL_AT, now) }
        Log.d(TAG, "D_n=%.2f D_s=%.2f".format(dn, ds))

        // Study record: posture is logged every cycle in both conditions.
        val quiet = Personalization.isQuietNow(context)
        StudyLog.event(context, "cycle", detail = if (quiet) "quiet" else "", dn = dn, ds = ds, neckDeg = NeckLiveState.currentNeckDeg())

        // Condition B (comparison): a reminder every N minutes, neck and full body in turn, whatever the posture.
        if (Study.isTimed(context)) {
            Study.dueKind(context, now, quiet)?.let { notifyStretch(context, it) }
            return
        }

        // Quiet hours (Settings): send nothing now; the debts stay, so the reminder comes on the first check after.
        if (quiet) return
        if (dn >= THRESHOLD_N && now - prefs.getLong(KEY_LAST_NECK_NOTIFIED_AT, 0L) >= COOLDOWN_MS) {
            notifyStretch(context, StretchKind.NECK)
            prefs.edit { putLong(KEY_LAST_NECK_NOTIFIED_AT, now) }
        }
        if (ds >= THRESHOLD_S && now - prefs.getLong(KEY_LAST_SIT_NOTIFIED_AT, 0L) >= COOLDOWN_MS) {
            notifyStretch(context, StretchKind.BODY)
            prefs.edit { putLong(KEY_LAST_SIT_NOTIFIED_AT, now) }
        }
    }

    /**
     * Zeroes D_n, D_s and both reminder cooldowns. Call only while the service is stopped:
     * NeckSensingService keeps D_n in memory and would write the old value back on its next cycle.
     */
    fun resetDebts(context: Context, kinds: Set<StretchKind> = StretchKind.entries.toSet()) {
        if (StretchKind.NECK in kinds) {
            context.getSharedPreferences(NeckDebtCalculator.PREFS, Context.MODE_PRIVATE)
                .edit { putFloat(NeckDebtCalculator.KEY_DEBT, 0f) }
        }
        if (StretchKind.BODY in kinds) SedentaryTracker(context).resetDebt()
        prefs(context).edit {
            if (StretchKind.NECK in kinds) remove(KEY_LAST_NECK_NOTIFIED_AT)
            if (StretchKind.BODY in kinds) remove(KEY_LAST_SIT_NOTIFIED_AT)
        }
    }

    /**
     * [resetDebts] that is safe while monitoring runs. Only D_n lives in the service's memory, so only a neck reset
     * stops the service, resets once it is gone and starts it again; D_s is read from prefs and resets in place.
     * [onDone] runs on the main thread.
     */
    fun resetDebtsSafely(context: Context, kinds: Set<StretchKind> = StretchKind.entries.toSet(), onDone: () -> Unit) {
        val app = context.applicationContext
        if (StretchKind.NECK !in kinds || !NeckLiveState.running) {
            resetDebts(app, kinds)
            onDone()
            return
        }
        disable(app)
        val handler = Handler(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + RESET_WAIT_MS
        handler.post(object : Runnable {
            override fun run() {
                if (NeckLiveState.running && System.currentTimeMillis() < deadline) {
                    handler.postDelayed(this, 100)
                    return
                }
                resetDebts(app, kinds)
                enable(app)
                onDone()
            }
        })
    }

    /**
     * Neck debt is relieved by neck stretches and sitting debt by moving the whole body: suggest the one whose debt
     * is closer to its own reminder threshold.
     */
    /** How far D_n is toward its reminder, 0–100 (shown next to the neck angle as "n% to reminder"). */
    fun neckPercent(dn: Double): Int = (dn / THRESHOLD_N * 100).roundToInt().coerceIn(0, 100)

    fun neckUntilText(context: Context, dn: Double): String =
        if (dn >= THRESHOLD_N) context.getString(R.string.until_now) else context.getString(R.string.until_percent, neckPercent(dn))

    /** D_s grows 1/min while still, so it reads directly as sitting minutes. */
    fun sittingMinutes(ds: Double): Int = ds.toInt()

    fun sittingUntilText(context: Context, ds: Double): String {
        val left = ceil(THRESHOLD_S - ds).toInt()
        return if (left <= 0) context.getString(R.string.until_now) else context.getString(R.string.until_minutes, left)
    }

    fun recommendedKind(context: Context): StretchKind {
        if (Study.isTimed(context)) return Study.nextKind(context)
        val dn = context.getSharedPreferences(NeckDebtCalculator.PREFS, Context.MODE_PRIVATE)
            .getFloat(NeckDebtCalculator.KEY_DEBT, 0f).toDouble()
        val ds = SedentaryTracker(context).getDebt()
        return if (dn / THRESHOLD_N >= ds / THRESHOLD_S) StretchKind.NECK else StretchKind.BODY
    }

    /** A verified stretch pays back its own debt and dismisses that reminder. */
    fun onStretchCompleted(context: Context, kind: StretchKind, onDone: () -> Unit) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(if (kind == StretchKind.NECK) NECK_NOTIFICATION_ID else SIT_NOTIFICATION_ID)
        prefs(context).edit { putLong(KEY_LAST_STRETCH_AT, System.currentTimeMillis()) }
        resetDebtsSafely(context, setOf(kind), onDone)
    }

    /** One "it hurts" skip of [exerciseId], counted per move for later personalization (moves to leave out). */
    fun recordPainSkip(context: Context, exerciseId: String) {
        val key = KEY_PAIN_PREFIX + exerciseId
        val prefs = prefs(context)
        prefs.edit { putInt(key, prefs.getInt(key, 0) + 1) }
    }

    /** How many times each move was skipped for pain, by exercise id. */
    fun painSkips(context: Context): Map<String, Int> = prefs(context).all
        .filterKeys { it.startsWith(KEY_PAIN_PREFIX) }
        .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix(KEY_PAIN_PREFIX) to it } }
        .toMap()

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

    /** Debug builds only: send [kind]'s reminder now, to check what it looks like and where tapping it goes. */
    fun sendTestReminder(context: Context, kind: StretchKind) = notifyStretch(context, kind, test = true)

    /**
     * The reminder for [kind]: neck (D_n over [THRESHOLD_N]) opens the neck routine, sitting (D_s over [THRESHOLD_S])
     * the full-body one. It pops up (high importance) since a reminder nobody sees pays back no debt.
     */
    private fun notifyStretch(context: Context, kind: StretchKind, test: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val localized = AppLanguage.wrap(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        // Importance can't be raised on an existing channel, so the pop-up reminders use a new one.
        manager.deleteNotificationChannel(OLD_CHANNEL_ID)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, localized.getString(R.string.channel_stretch), NotificationManager.IMPORTANCE_HIGH)
        )
        val neck = kind == StretchKind.NECK
        val notificationId = if (neck) NECK_NOTIFICATION_ID else SIT_NOTIFICATION_ID
        // Tapping opens the matching camera stretch; one request code per reminder so the two intents stay distinct.
        val open = PendingIntent.getActivity(
            context, notificationId, StretchActivity.intent(context, kind, fromReminder = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val reason = when {
            Study.isTimed(context) -> localized.getString(R.string.stretch_reason_timer)
            neck -> localized.getString(R.string.stretch_reason_neck)
            else -> localized.getString(R.string.stretch_reason_sit)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(localized.getString(if (neck) R.string.stretch_title_neck else R.string.stretch_title_body))
            .setContentText(localized.getString(R.string.stretch_reminder_text, reason))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .addAction(0, localized.getString(R.string.stretch_reminder_start), open)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationId, notification)
        StudyLog.event(context, if (test) "reminder_test" else "reminder", kind)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val TAG = "Stretch"
    private const val PREFS = "stretch"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SHUTTING_DOWN = "shutting_down"
    private const val KEY_LAST_EVAL_AT = "last_eval_at"
    private const val KEY_LAST_NECK_NOTIFIED_AT = "last_neck_notified_at"
    private const val KEY_LAST_SIT_NOTIFIED_AT = "last_sit_notified_at"
    private const val KEY_LAST_STRETCH_AT = "last_stretch_at"
    private const val KEY_PAIN_PREFIX = "pain_skip_"
    private const val RESET_WAIT_MS = 3000L
    private const val OLD_CHANNEL_ID = "stretch_reminder"
    private const val CHANNEL_ID = "stretch_reminder_popup"
    private const val NECK_NOTIFICATION_ID = 3001
    private const val SIT_NOTIFICATION_ID = 3002
    private const val TRANSITION_REQUEST_CODE = 1001

    /**
     * D_n grows 1/min while bent at 15° (more at larger angles), so 20 ≈ 20 min of bent use: smartphone
     * fatigue and pain rose at 20–30 min but not at 10 min (Kim & Koo 2016), and 20-min microbreaks cut
     * discomfort most (McLean et al. 2001). Design doc §8.
     */
    const val THRESHOLD_N = 20.0

    /** D_s grows 1/min while STILL: a full-body stretch after about an hour of sitting (user setting). */
    const val THRESHOLD_S = 60.0

    /** Per reminder type, so a neck reminder does not hold back a sitting one. */
    private const val COOLDOWN_MS = 30 * 60_000L
}
