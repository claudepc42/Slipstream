package org.schabi.newpipe.download

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.json.JSONException
import org.json.JSONObject
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.util.WatchProgressHelper

/** What a downloaded file does not tell by itself: who made it, and how long it is. */
data class EpisodeInfo(val channel: String?, val durationSeconds: Long) {

    companion object {
        private const val PREFS_PREFIX = "episode_info_"
        private const val CHANNEL = "channel"
        private const val DURATION = "duration"

        private fun keyFor(url: String) = PREFS_PREFIX + (WatchProgressHelper.extractYouTubeVideoId(url) ?: url)

        /** Remembers the channel and length of a video when its download starts. */
        @JvmStatic
        fun save(context: Context, info: StreamInfo) {
            val url = info.url ?: return
            val json = JSONObject()
                .put(CHANNEL, info.uploaderName.orEmpty())
                .put(DURATION, info.duration)
            PreferenceManager.getDefaultSharedPreferences(context).edit { putString(keyFor(url), json.toString()) }
        }

        /** The stored info for a source link or a bare YouTube id, or null for older downloads. */
        fun load(context: Context, urlOrVideoId: String?): EpisodeInfo? {
            if (urlOrVideoId.isNullOrEmpty()) return null
            val stored = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(keyFor(urlOrVideoId), null) ?: return null
            return try {
                val json = JSONObject(stored)
                EpisodeInfo(json.optString(CHANNEL).ifBlank { null }, json.optLong(DURATION).coerceAtLeast(0))
            } catch (_: JSONException) {
                null
            }
        }
    }
}
