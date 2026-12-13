package com.example.tts

import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.tts.stretch.Personalization
import com.example.tts.stretch.QuietHours
import com.example.tts.stretch.QuietWindow
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/**
 * Do not disturb per weekday: no stretch reminders in the ranges set for that day, several allowed (fixed classes,
 * meetings). Tap a day to add a range or change or delete one; an end before the start runs into the next morning.
 */
class QuietHoursActivity : AppCompatActivity() {

    private lateinit var rows: LinearLayout
    private val locale: Locale get() = resources.configuration.locales[0] ?: Locale.getDefault()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)
        setTitle(R.string.personalize_quiet)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        rows = findViewById(R.id.listRows)
        findViewById<TextView>(R.id.tvListHeader).setText(R.string.quiet_header)
        findViewById<TextView>(R.id.tvListNote).apply {
            setText(R.string.quiet_note)
            visibility = View.VISIBLE
        }
        refresh()
    }

    private fun refresh() {
        rows.removeAllViews()
        val all = Personalization.quietWindows(this)
        val inflater = LayoutInflater.from(this)
        DayOfWeek.entries.forEachIndexed { i, day ->
            if (i > 0) rows.addView(inflater.inflate(R.layout.item_separator, rows, false))
            val windows = all[day].orEmpty()
            val row = inflater.inflate(R.layout.item_row, rows, false)
            row.findViewById<TextView>(R.id.tvRowLabel).text = day.getDisplayName(TextStyle.FULL, locale)
            row.findViewById<TextView>(R.id.tvRowValue).text = if (windows.isEmpty()) getString(R.string.quiet_off) else ""
            row.findViewById<TextView>(R.id.tvRowSub).apply {
                text = windows.joinToString("\n") { describe(it) }
                visibility = if (windows.isEmpty()) View.GONE else View.VISIBLE
            }
            row.findViewById<View>(R.id.ivRowChevron).visibility = View.VISIBLE
            row.setBackgroundResource(R.drawable.bg_row_pressed)
            row.setOnClickListener { editDay(day, windows) }
            rows.addView(row)
        }
    }

    private fun describe(w: QuietWindow): String = when {
        w.allDay -> getString(R.string.quiet_all_day)
        w.overnight -> getString(R.string.quiet_range_overnight, QuietHours.format(w.startMin), QuietHours.format(w.endMin))
        else -> getString(R.string.quiet_range, QuietHours.format(w.startMin), QuietHours.format(w.endMin))
    }

    /** The day's ranges, each to change or delete, and "Add a time range". With none yet, goes straight to adding. */
    private fun editDay(day: DayOfWeek, windows: List<QuietWindow>) {
        if (windows.isEmpty()) {
            pickRange(null) { save(day, listOf(it)) }
            return
        }
        AlertDialog.Builder(this)
            .setTitle(day.getDisplayName(TextStyle.FULL, locale))
            .setItems((windows.map { describe(it) } + getString(R.string.quiet_add)).toTypedArray()) { _, which ->
                if (which == windows.size) pickRange(null) { save(day, windows + it) } else editRange(day, windows, which)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun editRange(day: DayOfWeek, windows: List<QuietWindow>, index: Int) {
        AlertDialog.Builder(this)
            .setTitle(describe(windows[index]))
            .setItems(arrayOf(getString(R.string.quiet_change), getString(R.string.quiet_delete))) { _, which ->
                if (which == 0) pickRange(windows[index]) { save(day, windows.toMutableList().apply { set(index, it) }) }
                else save(day, windows.filterIndexed { i, _ -> i != index })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun save(day: DayOfWeek, windows: List<QuietWindow>) {
        Personalization.setQuietWindows(this, day, windows)
        refresh()
    }

    /** Start time, then end time; [done] only after both are picked. */
    private fun pickRange(current: QuietWindow?, done: (QuietWindow) -> Unit) {
        val start = current?.startMin ?: DEFAULT_START
        val end = current?.endMin ?: DEFAULT_END
        val is24 = DateFormat.is24HourFormat(this)
        TimePickerDialog(this, { _, sh, sm ->
            TimePickerDialog(this, { _, eh, em -> done(QuietWindow(sh * 60 + sm, eh * 60 + em)) }, end / 60, end % 60, is24)
                .apply { setTitle(R.string.quiet_pick_end) }.show()
        }, start / 60, start % 60, is24).apply { setTitle(R.string.quiet_pick_start) }.show()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        private const val DEFAULT_START = 9 * 60
        private const val DEFAULT_END = 10 * 60
    }
}
