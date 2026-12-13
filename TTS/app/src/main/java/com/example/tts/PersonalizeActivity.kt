package com.example.tts

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.tts.neck.NeckCollectActivity

/** Personalization & settings: the app language and neck angle calibration now; the personal settings below it are layout only and come later. */
class PersonalizeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_personalize)
        setTitle(R.string.personalize_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val current = AppLanguage.current(this)
        findViewById<TextView>(R.id.tvLanguage).text = languageName(current)
        findViewById<View>(R.id.rowLanguage).setOnClickListener { chooseLanguage(current) }
        // Neck angle calibration (Hanbi's data-collection screen): each user registers their own head model and g().
        findViewById<View>(R.id.rowCalibrate).setOnClickListener {
            startActivity(Intent(this, NeckCollectActivity::class.java))
        }
    }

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

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
