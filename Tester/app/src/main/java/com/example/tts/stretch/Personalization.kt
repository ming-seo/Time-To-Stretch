package com.example.tts.stretch

import android.content.Context
import androidx.core.content.edit
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.catalog.Side
import com.example.tts.stretch.routine.HardPart
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDateTime

/** One "it hurts" skip during a stretch. */
data class PainSkip(val timeMs: Long, val exerciseId: String, val side: Side?, val kind: StretchKind)

/**
 * The user's own settings (Personalization & settings screen): stretch intensity, body parts that are hard to move,
 * quiet hours per weekday, and the log of moves skipped because they hurt.
 */
object Personalization {

    fun intensity(context: Context): Intensity =
        prefs(context).getString(KEY_INTENSITY, null)?.let { runCatching { Intensity.valueOf(it) }.getOrNull() } ?: Intensity.MEDIUM

    fun setIntensity(context: Context, intensity: Intensity) = prefs(context).edit { putString(KEY_INTENSITY, intensity.name) }

    fun hardParts(context: Context): Set<HardPart> =
        prefs(context).getStringSet(KEY_HARD_PARTS, emptySet()).orEmpty()
            .mapNotNull { runCatching { HardPart.valueOf(it) }.getOrNull() }.toSet()

    fun setHardParts(context: Context, parts: Set<HardPart>) =
        prefs(context).edit { putStringSet(KEY_HARD_PARTS, parts.map { it.name }.toSet()) }

    /** Moves the user chose for [kind]'s sessions (exercise ids, in order); null = the basic routine's. */
    fun moves(context: Context, kind: StretchKind): List<String>? =
        prefs(context).getString(KEY_MOVES_PREFIX + kind.name, null)?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }

    /** [ids] null goes back to the basic routine. */
    fun setMoves(context: Context, kind: StretchKind, ids: List<String>?) = prefs(context).edit {
        if (ids == null) remove(KEY_MOVES_PREFIX + kind.name) else putString(KEY_MOVES_PREFIX + kind.name, ids.joinToString(","))
    }

    /** Do-not-disturb ranges per weekday, each day's in start order; days without any are left out. */
    fun quietWindows(context: Context): Map<DayOfWeek, List<QuietWindow>> {
        val prefs = prefs(context)
        return DayOfWeek.entries.mapNotNull { day ->
            prefs.getString(KEY_QUIET_PREFIX + day.name, null)
                ?.split(",")
                ?.mapNotNull { r -> r.split("-").takeIf { it.size == 2 }?.let { (s, e) -> QuietWindow(s.toInt(), e.toInt()) } }
                ?.takeIf { it.isNotEmpty() }
                ?.let { day to it }
        }.toMap()
    }

    /** Empty [windows] turns the day off. */
    fun setQuietWindows(context: Context, day: DayOfWeek, windows: List<QuietWindow>) = prefs(context).edit {
        val key = KEY_QUIET_PREFIX + day.name
        if (windows.isEmpty()) remove(key)
        else putString(key, windows.sortedBy { it.startMin }.joinToString(",") { "${it.startMin}-${it.endMin}" })
    }

    fun isQuietNow(context: Context): Boolean {
        val now = LocalDateTime.now()
        return QuietHours.isQuiet(quietWindows(context), now.dayOfWeek, now.hour * 60 + now.minute)
    }

    fun recordPainSkip(context: Context, skip: PainSkip) {
        val log = JSONArray(prefs(context).getString(KEY_PAIN_LOG, "[]"))
        log.put(
            JSONObject()
                .put("t", skip.timeMs)
                .put("id", skip.exerciseId)
                .put("side", skip.side?.name ?: JSONObject.NULL)
                .put("kind", skip.kind.name),
        )
        val kept = JSONArray()
        for (i in maxOf(0, log.length() - MAX_PAIN_LOG) until log.length()) kept.put(log.get(i))
        prefs(context).edit { putString(KEY_PAIN_LOG, kept.toString()) }
    }

    /** Newest first. */
    fun painLog(context: Context): List<PainSkip> {
        val log = JSONArray(prefs(context).getString(KEY_PAIN_LOG, "[]"))
        return (0 until log.length()).map { log.getJSONObject(it) }.map { o ->
            PainSkip(
                o.getLong("t"),
                o.getString("id"),
                if (o.isNull("side")) null else Side.valueOf(o.getString("side")),
                StretchKind.valueOf(o.getString("kind")),
            )
        }.reversed()
    }

    fun clearPainLog(context: Context) = prefs(context).edit { remove(KEY_PAIN_LOG) }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "personal"
    private const val KEY_INTENSITY = "intensity"
    private const val KEY_HARD_PARTS = "hard_parts"
    private const val KEY_QUIET_PREFIX = "quiet_"
    private const val KEY_MOVES_PREFIX = "moves_"
    private const val KEY_PAIN_LOG = "pain_log"
    private const val MAX_PAIN_LOG = 200
}
