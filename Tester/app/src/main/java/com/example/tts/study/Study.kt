package com.example.tts.study

import android.content.Context
import androidx.core.content.edit
import com.example.tts.stretch.StretchKind

/**
 * Study condition, switched by the participant in Settings (shown only as "Mode A" / "Mode B"):
 * - A: this app as built: reminders from neck posture and sitting time, with personalization.
 * - B: comparison: a reminder every [intervalMin] minutes whatever the posture, neck and full body in turn, with no
 *   personalization (medium intensity, basic routines). Posture is still measured and logged in both.
 */
enum class StudyMode { A, B }

/** When the next timed reminder is due and which stretch it is. Pure logic. */
object FixedSchedule {
    fun isDue(now: Long, since: Long, intervalMs: Long): Boolean = now - since >= intervalMs

    fun minutesLeft(now: Long, since: Long, intervalMs: Long): Int =
        ((since + intervalMs - now).coerceAtLeast(0) + 59_999).div(60_000).toInt()

    fun after(kind: StretchKind): StretchKind = if (kind == StretchKind.NECK) StretchKind.BODY else StretchKind.NECK
}

object Study {

    /** Mode B reminder interval. */
    const val INTERVAL_MIN = 60

    fun mode(context: Context): StudyMode =
        prefs(context).getString(KEY_MODE, null)?.let { runCatching { StudyMode.valueOf(it) }.getOrNull() } ?: StudyMode.A

    fun isTimed(context: Context) = mode(context) == StudyMode.B

    /** Switching starts the timed schedule over (first reminder a full interval later, neck first). */
    fun setMode(context: Context, mode: StudyMode) {
        prefs(context).edit {
            putString(KEY_MODE, mode.name)
            putLong(KEY_SINCE, System.currentTimeMillis())
            putString(KEY_NEXT_KIND, StretchKind.NECK.name)
        }
        StudyLog.event(context, "mode_set", detail = mode.name)
    }

    fun intervalMin(@Suppress("UNUSED_PARAMETER") context: Context): Int = INTERVAL_MIN

    /**
     * A random code made once per install, so exported files from different phones can be told apart without asking
     * participants for anything.
     */
    fun deviceCode(context: Context): String {
        val p = prefs(context)
        p.getString(KEY_DEVICE, null)?.let { return it }
        val code = (1..4).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
        p.edit { putString(KEY_DEVICE, code) }
        return code
    }

    fun nextKind(context: Context): StretchKind =
        prefs(context).getString(KEY_NEXT_KIND, null)?.let { runCatching { StretchKind.valueOf(it) }.getOrNull() } ?: StretchKind.NECK

    /** Minutes until the next timed reminder (mode B). */
    fun minutesLeft(context: Context, now: Long = System.currentTimeMillis()): Int =
        FixedSchedule.minutesLeft(now, since(context, now), intervalMin(context) * 60_000L)

    /** Measuring (re)started: the timer counts from now, so a phone left off overnight doesn't ring at once. */
    fun onTrackingStart(context: Context) {
        prefs(context).edit { putLong(KEY_SINCE, System.currentTimeMillis()) }
    }

    /**
     * Mode B, once per measuring cycle: the stretch to remind of now, or null. During quiet hours nothing is sent and
     * the reminder waits until they end.
     */
    fun dueKind(context: Context, now: Long, quiet: Boolean): StretchKind? {
        if (quiet || !FixedSchedule.isDue(now, since(context, now), intervalMin(context) * 60_000L)) return null
        val kind = nextKind(context)
        prefs(context).edit {
            putLong(KEY_SINCE, now)
            putString(KEY_NEXT_KIND, FixedSchedule.after(kind).name)
        }
        return kind
    }

    private fun since(context: Context, now: Long): Long {
        val p = prefs(context)
        val since = p.getLong(KEY_SINCE, 0L)
        if (since > 0L) return since
        p.edit { putLong(KEY_SINCE, now) }
        return now
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "study"
    private const val KEY_MODE = "mode"
    private const val KEY_DEVICE = "device_code"
    private const val KEY_SINCE = "timer_since"
    private const val KEY_NEXT_KIND = "next_kind"
}
