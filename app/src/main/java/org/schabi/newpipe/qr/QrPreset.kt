package org.schabi.newpipe.qr

import android.content.Context
import androidx.preference.PreferenceManager

/**
 * One QR quick-download preset: what to download (video or audio) and roughly how good it should be.
 *
 * Stored in the default shared preferences as qr_preset_<slot>_name / _type / _quality / _enabled.
 * The name keys are the same ones the older name-only presets used, so saved names carry over.
 */
data class QrPreset(
    val slot: Int,
    val name: String,
    val audio: Boolean,
    /** Target video height in pixels, or target audio bitrate in kbit/s. */
    val quality: Int,
    val enabled: Boolean
) {
    /** Short description for the picker, e.g. "720p video" or "128 kbps audio". */
    fun describe(): String = if (audio) "$quality kbps audio" else "${quality}p video"

    companion object {
        val VIDEO_QUALITIES = listOf(360, 480, 720, 1080)
        val AUDIO_QUALITIES = listOf(64, 128, 256)

        const val SLOT_COUNT = 3

        private fun key(slot: Int, field: String) = "qr_preset_${slot}_$field"

        private fun defaultName(slot: Int) = when (slot) {
            1 -> QrScanActivity.DEFAULT_PRESET_1
            2 -> QrScanActivity.DEFAULT_PRESET_2
            else -> QrScanActivity.DEFAULT_PRESET_3
        }

        private fun defaultAudio(slot: Int) = slot == 2

        private fun defaultQuality(slot: Int) = when (slot) {
            1 -> 720
            2 -> 128
            else -> 360
        }

        fun load(context: Context, slot: Int): QrPreset {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val fallbackName = defaultName(slot)
            val name = prefs.getString(key(slot, "name"), fallbackName)
                ?.takeIf { it.isNotBlank() } ?: fallbackName
            val typeDefault = if (defaultAudio(slot)) "audio" else "video"
            return QrPreset(
                slot = slot,
                name = name,
                audio = prefs.getString(key(slot, "type"), typeDefault) == "audio",
                quality = prefs.getInt(key(slot, "quality"), defaultQuality(slot)),
                enabled = prefs.getBoolean(key(slot, "enabled"), true)
            )
        }

        fun loadAll(context: Context): List<QrPreset> = (1..SLOT_COUNT).map { load(context, it) }

        fun save(context: Context, preset: QrPreset) {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(key(preset.slot, "name"), preset.name)
                .putString(key(preset.slot, "type"), if (preset.audio) "audio" else "video")
                .putInt(key(preset.slot, "quality"), preset.quality)
                .putBoolean(key(preset.slot, "enabled"), preset.enabled)
                .apply()
        }
    }
}
