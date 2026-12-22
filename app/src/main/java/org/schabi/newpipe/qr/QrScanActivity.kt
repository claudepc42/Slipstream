package org.schabi.newpipe.qr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.schabi.newpipe.R
import org.schabi.newpipe.RouterActivity
import org.schabi.newpipe.util.ThemeHelper

class QrScanActivity : AppCompatActivity() {

    companion object {
        const val PREF_PRESET_1_NAME = "qr_preset_1_name"
        const val PREF_PRESET_2_NAME = "qr_preset_2_name"
        const val PREF_PRESET_3_NAME = "qr_preset_3_name"
        const val DEFAULT_PRESET_1 = "HD Video"
        const val DEFAULT_PRESET_2 = "Audio Only"
        const val DEFAULT_PRESET_3 = "SD Video"

        /** A single video: watch page, short link, or a Shorts URL. */
        private val YOUTUBE_VIDEO_REGEX = Regex(
            "(?:https?://)?(?:www\\.|m\\.)?(?:youtube\\.com/(?:watch\\?.*v=|shorts/)|youtu\\.be/)" +
                "[A-Za-z0-9_-]{11}"
        )

        /** A playlist link. These are handed to the normal link handler without a preset. */
        private val YOUTUBE_PLAYLIST_REGEX = Regex(
            "(?:https?://)?(?:www\\.|m\\.)?youtube\\.com/playlist\\?.*list=[A-Za-z0-9_-]+"
        )
    }

    private val scanLauncher = registerForActivityResult(ScanContract()) { result ->
        val url = result.contents
        if (url == null) {
            finish()
            return@registerForActivityResult
        }
        when {
            YOUTUBE_VIDEO_REGEX.containsMatchIn(url) -> handleVideo(url)

            YOUTUBE_PLAYLIST_REGEX.containsMatchIn(url) -> openPlaylist(url)

            else -> {
                Toast.makeText(this, R.string.qr_not_youtube_url, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        val options = ScanOptions().apply {
            setPrompt(getString(R.string.qr_scan_prompt))
            setBeepEnabled(true)
            setOrientationLocked(false)
            setCaptureActivity(PortraitCaptureActivity::class.java)
        }
        scanLauncher.launch(options)
    }

    /** One enabled preset downloads at once; several show a one-tap picker. */
    private fun handleVideo(url: String) {
        val presets = QrPreset.loadAll(this).filter { it.enabled }
        when (presets.size) {
            0 -> routeToDownload(url, null)
            1 -> routeToDownload(url, presets.first())
            else -> showPresetChooser(url, presets)
        }
    }

    private fun showPresetChooser(url: String, presets: List<QrPreset>) {
        val labels = presets.map { "${it.name} (${it.describe()})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.qr_choose_preset)
            .setItems(labels) { _, which -> routeToDownload(url, presets[which]) }
            .setOnCancelListener { finish() }
            .show()
    }

    /**
     * Sends the link to RouterActivity, which resolves the stream and opens the download dialog.
     * When a preset is given, the dialog preselects the matching stream and starts the download.
     */
    private fun routeToDownload(url: String, preset: QrPreset?) {
        val intent = Intent(this, RouterActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(url)
            putExtra(RouterActivity.EXTRA_FORCE_DOWNLOAD, true)
            if (preset != null) {
                putExtra(RouterActivity.EXTRA_QR_PRESET_AUDIO, preset.audio)
                putExtra(RouterActivity.EXTRA_QR_PRESET_QUALITY, preset.quality)
            }
        }
        startActivity(intent)
        finish()
    }

    /** Playlists keep NewPipe's normal choice dialog; presets only describe single videos. */
    private fun openPlaylist(url: String) {
        startActivity(
            Intent(this, RouterActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(url)
            }
        )
        finish()
    }
}
