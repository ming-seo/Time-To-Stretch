package com.example.tts

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.tts.neck.NeckCollectActivity
import com.example.tts.stretch.Personalization
import com.example.tts.stretch.StretchKind
import com.example.tts.study.Study
import com.example.tts.study.StudyLog
import com.example.tts.study.StudyMode
import com.google.android.material.button.MaterialButtonToggleGroup
import com.example.tts.stretch.catalog.Intensity
import com.example.tts.stretch.routine.HardPart

/**
 * Personalization & settings: language and neck angle calibration; stretch intensity, body parts that are hard to
 * move (moves using them are left out), the log of moves skipped for pain; quiet hours for reminders.
 */
class PersonalizeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_personalize)
        setTitle(R.string.personalize_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val current = AppLanguage.current(this)
        findViewById<View>(R.id.rowLanguage).setOnClickListener { chooseLanguage(current) }
        // Study app is Korean only: no language row (nor the line under it).
        findViewById<View>(R.id.rowLanguage).let { row ->
            val parent = row.parent as android.view.ViewGroup
            parent.getChildAt(parent.indexOfChild(row) + 1)?.visibility = View.GONE
            row.visibility = View.GONE
        }
        findViewById<View>(R.id.rowSendLog).setOnClickListener { sendLog() }
        setUpModeToggle()
        // Neck angle calibration (Hanbi's data-collection screen): each user registers their own head model and g().
        findViewById<View>(R.id.rowCalibrate).setOnClickListener { startActivity(Intent(this, NeckCollectActivity::class.java)) }
        findViewById<View>(R.id.rowIntensity).setOnClickListener { chooseIntensity() }
        findViewById<View>(R.id.rowNeckRoutine).setOnClickListener { startActivity(RoutineEditActivity.intent(this, StretchKind.NECK)) }
        findViewById<View>(R.id.rowBodyRoutine).setOnClickListener { startActivity(RoutineEditActivity.intent(this, StretchKind.BODY)) }
        findViewById<View>(R.id.rowHardParts).setOnClickListener { chooseHardParts() }
        findViewById<View>(R.id.rowPainLog).setOnClickListener { startActivity(Intent(this, PainLogActivity::class.java)) }
        findViewById<View>(R.id.rowQuiet).setOnClickListener { startActivity(Intent(this, QuietHoursActivity::class.java)) }
    }

    override fun onResume() {
        super.onResume()
        hidePersonalizationInTimedMode()
        refresh()
    }

    /** Condition B (comparison) has no stretch personalization: hide those rows and the line under each. */
    private fun hidePersonalizationInTimedMode() {
        val hide = Study.isTimed(this)
        for (id in listOf(R.id.rowIntensity, R.id.rowNeckRoutine, R.id.rowBodyRoutine, R.id.rowHardParts)) {
            val row = findViewById<View>(id)
            val parent = row.parent as android.view.ViewGroup
            val visibility = if (hide) View.GONE else View.VISIBLE
            row.visibility = visibility
            parent.getChildAt(parent.indexOfChild(row) + 1)?.visibility = visibility
        }
    }

    private fun refresh() {
        findViewById<TextView>(R.id.tvLanguage).text = languageName(AppLanguage.current(this))
        findViewById<TextView>(R.id.tvIntensity).text = Labels.intensity(this, Personalization.intensity(this))
        findViewById<TextView>(R.id.tvNeckRoutine).text = movesText(StretchKind.NECK)
        findViewById<TextView>(R.id.tvBodyRoutine).text = movesText(StretchKind.BODY)
        val parts = Personalization.hardParts(this)
        findViewById<TextView>(R.id.tvHardParts).text =
            if (parts.isEmpty()) getString(R.string.none) else HardPart.entries.filter { it in parts }.joinToString(", ") { Labels.part(this, it) }
        findViewById<TextView>(R.id.tvPainLog).text = getString(R.string.times, Personalization.painLog(this).size)
        val days = Personalization.quietWindows(this).size
        findViewById<TextView>(R.id.tvQuiet).text = if (days == 0) getString(R.string.none) else getString(R.string.quiet_days, days)
    }

    /** Mode A / B (study condition), switched by the participant when told to; asks first so a stray tap does nothing. */
    private fun setUpModeToggle() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.toggleMode)
        val idOf = { mode: StudyMode -> if (mode == StudyMode.A) R.id.btnModeA else R.id.btnModeB }
        group.check(idOf(Study.mode(this)))
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val target = if (checkedId == R.id.btnModeA) StudyMode.A else StudyMode.B
            if (target == Study.mode(this)) return@addOnButtonCheckedListener
            AlertDialog.Builder(this)
                .setMessage(getString(R.string.study_switch_confirm, getString(if (target == StudyMode.A) R.string.study_mode_a else R.string.study_mode_b)))
                .setPositiveButton(R.string.study_switch) { _, _ ->
                    Study.setMode(this, target)
                    hidePersonalizationInTimedMode()
                    refresh()
                }
                .setNegativeButton(R.string.cancel) { _, _ -> group.check(idOf(Study.mode(this))) }
                .setOnCancelListener { group.check(idOf(Study.mode(this))) }
                .show()
        }
    }

    private fun sendLog() {
        val intent = StudyLog.shareIntent(this)
        if (intent == null) {
            Toast.makeText(this, R.string.study_no_log, Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent.createChooser(intent, getString(R.string.study_send)))
    }

    /** "Basic" until the user changes it, then how many moves they chose. */
    private fun movesText(kind: StretchKind): String =
        Personalization.moves(this, kind)?.let { getString(R.string.routine_count, it.size) } ?: getString(R.string.routine_basic)

    /** Each language is named in itself, so it can be found whichever language the app is in now. */
    private fun languageName(tag: String): String =
        getString(if (tag == "ko") R.string.language_ko else R.string.language_en)

    private fun chooseLanguage(current: String) {
        val tags = AppLanguage.TAGS
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(tags.map { languageName(it) }.toTypedArray(), tags.indexOf(current)) { dialog, which ->
                dialog.dismiss()
                if (tags[which] != current) AppLanguage.set(this, tags[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseIntensity() {
        val levels = Intensity.entries
        AlertDialog.Builder(this)
            .setTitle(R.string.personalize_intensity)
            .setSingleChoiceItems(
                levels.map { Labels.intensityLong(this, it) }.toTypedArray(),
                levels.indexOf(Personalization.intensity(this)),
            ) { dialog, which ->
                Personalization.setIntensity(this, levels[which])
                dialog.dismiss()
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseHardParts() {
        val parts = HardPart.entries
        val chosen = Personalization.hardParts(this).toMutableSet()
        AlertDialog.Builder(this)
            .setTitle(R.string.personalize_avoid)
            .setMultiChoiceItems(
                parts.map { Labels.part(this, it) }.toTypedArray(),
                parts.map { it in chosen }.toBooleanArray(),
            ) { _, which, checked -> if (checked) chosen += parts[which] else chosen -= parts[which] }
            .setPositiveButton(R.string.save) { _, _ ->
                Personalization.setHardParts(this, chosen)
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
