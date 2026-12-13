package com.example.tts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.tts.stretch.Personalization
import com.example.tts.stretch.catalog.StretchCatalog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Moves skipped with "It hurts" during stretches, newest first, with when and in which stretch. */
class PainLogActivity : AppCompatActivity() {

    private lateinit var rows: LinearLayout
    private lateinit var catalog: StretchCatalog

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)
        setTitle(R.string.personalize_skipped)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        catalog = StretchCatalog.load(this)
        rows = findViewById(R.id.listRows)
        findViewById<TextView>(R.id.tvListHeader).setText(R.string.pain_log_header)
        findViewById<TextView>(R.id.btnListAction).apply {
            setText(R.string.clear)
            visibility = View.VISIBLE
            setOnClickListener { confirmClear() }
        }
        refresh()
    }

    private fun refresh() {
        rows.removeAllViews()
        val log = Personalization.painLog(this)
        val inflater = LayoutInflater.from(this)
        if (log.isEmpty()) {
            val row = inflater.inflate(R.layout.item_row, rows, false)
            row.findViewById<TextView>(R.id.tvRowLabel).apply {
                setText(R.string.pain_log_empty)
                setTextColor(ContextCompat.getColor(this@PainLogActivity, R.color.secondary_label))
            }
            rows.addView(row)
            return
        }
        val format = SimpleDateFormat(getString(R.string.pain_log_time_format), Locale.getDefault())
        log.forEachIndexed { i, skip ->
            if (i > 0) rows.addView(inflater.inflate(R.layout.item_separator, rows, false))
            val row = inflater.inflate(R.layout.item_row, rows, false)
            val name = catalog.exercise(skip.exerciseId)?.name?.get(this) ?: skip.exerciseId
            row.findViewById<TextView>(R.id.tvRowLabel).text =
                skip.side?.let { getString(R.string.step_title_side, name, Labels.side(this, it)) } ?: name
            row.findViewById<TextView>(R.id.tvRowSub).apply {
                text = format.format(Date(skip.timeMs)) + " · " + Labels.kind(this@PainLogActivity, skip.kind)
                visibility = View.VISIBLE
            }
            row.findViewById<TextView>(R.id.tvRowValue).text = ""
            rows.addView(row)
        }
    }

    private fun confirmClear() {
        if (Personalization.painLog(this).isEmpty()) return
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.pain_log_clear_title)
            .setPositiveButton(R.string.clear) { _, _ ->
                Personalization.clearPainLog(this)
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(this, R.color.red))
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
