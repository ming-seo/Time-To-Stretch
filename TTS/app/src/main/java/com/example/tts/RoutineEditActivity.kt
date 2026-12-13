package com.example.tts

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.tts.stretch.Personalization
import com.example.tts.stretch.StretchActivity
import com.example.tts.stretch.StretchKind
import com.example.tts.stretch.catalog.Exercise
import com.example.tts.stretch.catalog.Routine
import com.example.tts.stretch.catalog.StretchCatalog
import com.example.tts.stretch.routine.PersonalRoutine

/**
 * Routine setting for one stretch (neck or full body): the user ticks which moves, shown with Hanbi's figures and
 * names, every session of that stretch does. Saved at once; moves using a hard-to-move body part are marked, since
 * sessions swap them for similar ones.
 */
class RoutineEditActivity : AppCompatActivity() {

    private lateinit var kind: StretchKind
    private lateinit var catalog: StretchCatalog
    private lateinit var base: Routine
    private lateinit var choosable: List<Exercise>
    private lateinit var rows: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)
        kind = StretchKind.valueOf(requireNotNull(intent.getStringExtra(EXTRA_KIND)))
        setTitle(if (kind == StretchKind.NECK) R.string.routine_neck else R.string.routine_body)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        catalog = StretchCatalog.load(this)
        base = StretchActivity.baseRoutine(catalog, kind)
        choosable = PersonalRoutine.choosable(catalog, base, StretchActivity.categoryOf(kind))
        rows = findViewById(R.id.listRows)
        findViewById<TextView>(R.id.tvListNote).apply {
            setText(R.string.routine_note)
            visibility = View.VISIBLE
        }
        findViewById<TextView>(R.id.btnListAction).apply {
            setText(R.string.routine_reset)
            setTextColor(ContextCompat.getColor(this@RoutineEditActivity, R.color.tint))
            visibility = View.VISIBLE
            setOnClickListener {
                Personalization.setMoves(this@RoutineEditActivity, kind, null)
                refresh()
            }
        }
        refresh()
    }

    private fun selected(): List<String> = Personalization.moves(this, kind) ?: PersonalRoutine.defaultMoves(base)

    private fun refresh() {
        rows.removeAllViews()
        val chosen = selected().toSet()
        val intensity = Personalization.intensity(this)
        val hard = Personalization.hardParts(this)
        val inflater = LayoutInflater.from(this)
        findViewById<TextView>(R.id.tvListHeader).text = getString(R.string.routine_count, chosen.size)
        choosable.forEachIndexed { i, e ->
            if (i > 0) rows.addView(inflater.inflate(R.layout.item_separator, rows, false))
            val row = inflater.inflate(R.layout.item_move, rows, false)
            val image = e.variant(intensity).images.firstOrNull()?.let { resources.getIdentifier(it, "drawable", packageName) } ?: 0
            row.findViewById<ImageView>(R.id.ivMove).setImageResource(image)
            row.findViewById<TextView>(R.id.tvMoveName).text = e.name.get(this)
            row.findViewById<TextView>(R.id.tvMoveNote).apply {
                val doable = PersonalRoutine.doable(e, intensity, hard)
                text = when {
                    !doable -> keepWords(getString(R.string.routine_swapped))
                    e.sided -> getString(R.string.routine_both_sides)
                    else -> ""
                }
                setTextColor(ContextCompat.getColor(context, if (doable) R.color.secondary_label else R.color.orange))
                visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            }
            row.findViewById<CheckBox>(R.id.cbMove).isChecked = e.id in chosen
            row.setOnClickListener { toggle(e.id) }
            rows.addView(row)
        }
    }

    /**
     * Korean text wraps between any two syllables, which splits words ("동작으 / 로"). A word joiner between the
     * letters of each word makes lines break only at spaces (lineBreakWordStyle needs Android 13).
     */
    private fun keepWords(text: String): String =
        text.split(" ").joinToString(" ") { word -> word.toList().joinToString("\u2060") }

    private fun toggle(id: String) {
        val chosen = selected().toMutableSet()
        if (id in chosen) {
            if (chosen.size == 1) {
                Toast.makeText(this, R.string.routine_need_one, Toast.LENGTH_SHORT).show()
                return
            }
            chosen -= id
        } else chosen += id
        val ids = choosable.map { it.id }.filter { it in chosen }
        Personalization.setMoves(this, kind, ids.takeUnless { it == PersonalRoutine.defaultMoves(base) })
        refresh()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        private const val EXTRA_KIND = "kind"

        fun intent(context: Context, kind: StretchKind): Intent =
            Intent(context, RoutineEditActivity::class.java).putExtra(EXTRA_KIND, kind.name)
    }
}
