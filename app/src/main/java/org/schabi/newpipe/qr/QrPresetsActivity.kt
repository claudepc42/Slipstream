package org.schabi.newpipe.qr

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

/** Lets the user set up the three QR quick-download presets: name, video or audio, quality, on/off. */
class QrPresetsActivity : AppCompatActivity() {

    /** The views that belong to one preset slot. */
    private class SlotViews(
        val slot: Int,
        val name: EditText,
        val type: Spinner,
        val quality: Spinner,
        val enabled: CheckBox
    ) {
        /** Which kind the quality list currently shown belongs to. */
        var audio = false
    }

    private lateinit var slots: List<SlotViews>

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_qr_presets)

        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.qr_presets_title)
        }

        slots = listOf(
            SlotViews(
                1,
                findViewById(R.id.edit_preset_1),
                findViewById(R.id.spin_type_1),
                findViewById(R.id.spin_quality_1),
                findViewById(R.id.chk_enabled_1)
            ),
            SlotViews(
                2,
                findViewById(R.id.edit_preset_2),
                findViewById(R.id.spin_type_2),
                findViewById(R.id.spin_quality_2),
                findViewById(R.id.chk_enabled_2)
            ),
            SlotViews(
                3,
                findViewById(R.id.edit_preset_3),
                findViewById(R.id.spin_type_3),
                findViewById(R.id.spin_quality_3),
                findViewById(R.id.chk_enabled_3)
            )
        )
        slots.forEach { bind(it, QrPreset.load(this, it.slot)) }

        findViewById<Button>(R.id.btn_save_presets).setOnClickListener { save() }
    }

    private fun bind(views: SlotViews, preset: QrPreset) {
        views.name.setText(preset.name)
        views.enabled.isChecked = preset.enabled

        views.type.adapter = spinnerAdapter(
            listOf(getString(R.string.qr_preset_type_video), getString(R.string.qr_preset_type_audio))
        )
        views.type.setSelection(if (preset.audio) 1 else 0)

        fillQualities(views, preset.audio, preset.quality)
        views.type.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val audio = pos == 1
                if (audio != views.audio) {
                    // the kind changed, so the old quality list no longer applies
                    fillQualities(views, audio, if (audio) 128 else 720)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun qualityValues(audio: Boolean) = if (audio) QrPreset.AUDIO_QUALITIES else QrPreset.VIDEO_QUALITIES

    private fun fillQualities(views: SlotViews, audio: Boolean, wanted: Int) {
        views.audio = audio
        val values = qualityValues(audio)
        views.quality.adapter = spinnerAdapter(
            values.map { if (audio) "$it kbps" else "${it}p" }
        )
        val nearest = values.indices.minByOrNull { kotlin.math.abs(values[it] - wanted) } ?: 0
        views.quality.setSelection(nearest)
    }

    private fun spinnerAdapter(labels: List<String>) = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels).also {
        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }

    private fun save() {
        val presets = slots.map { views ->
            val audio = views.type.selectedItemPosition == 1
            val values = qualityValues(audio)
            val fallbackName = QrPreset.load(this, views.slot).name
            QrPreset(
                slot = views.slot,
                name = views.name.text.toString().trim().ifEmpty { fallbackName },
                audio = audio,
                quality = values.getOrElse(views.quality.selectedItemPosition) { values.first() },
                enabled = views.enabled.isChecked
            )
        }
        if (presets.none { it.enabled }) {
            Toast.makeText(this, R.string.qr_preset_enable_one, Toast.LENGTH_LONG).show()
            return
        }
        presets.forEach { QrPreset.save(this, it) }
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
