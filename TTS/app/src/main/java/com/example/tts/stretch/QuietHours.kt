package com.example.tts.stretch

import java.time.DayOfWeek

/**
 * Do not disturb: no reminders in time ranges set per weekday (several per day, e.g. fixed classes or meetings). Minutes are from midnight. A range whose end is not after its start
 * runs past midnight into the next day (22:00–07:00 set on Monday is quiet until Tuesday 07:00); start == end means
 * the whole day. Pure logic.
 */
data class QuietWindow(val startMin: Int, val endMin: Int) {
    val allDay: Boolean get() = startMin == endMin
    val overnight: Boolean get() = endMin < startMin
}

object QuietHours {
    fun isQuiet(windows: Map<DayOfWeek, List<QuietWindow>>, day: DayOfWeek, minute: Int): Boolean =
        windows[day].orEmpty().any { w ->
            when {
                w.allDay -> true
                w.overnight -> minute >= w.startMin
                else -> minute >= w.startMin && minute < w.endMin
            }
        } || windows[day.minus(1)].orEmpty().any { it.overnight && minute < it.endMin }

    /** "HH:mm" for [minute] from midnight. */
    fun format(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)
}
