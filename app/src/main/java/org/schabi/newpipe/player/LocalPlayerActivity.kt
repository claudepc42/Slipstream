package org.schabi.newpipe.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.exoplayer2.ui.StyledPlayerView
import java.lang.ref.WeakReference
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.cast.AirPlayReceiver
import org.schabi.newpipe.cast.AirPlaySender
import org.schabi.newpipe.cast.LocalFileHttpServer
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** Plays a downloaded or imported file. */
class LocalPlayerActivity :
    AppCompatActivity(),
    LocalPlayerEvents {

    private var player: LocalPlayer? = null
    private lateinit var file: Uri
    private var mimeType = "video/mp4"

    private var receivers by mutableStateOf(emptyList<AirPlayReceiver>())
    private var airPlay: AirPlaySender? = null
    private var fileServer: LocalFileHttpServer? = null

    /** Full screen without turning the device, for upright videos. */
    private var fullWhileUpright by mutableStateOf(false)
    private var popped by mutableStateOf(false)

    override val canPopOut: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private val captionPicker = registerForActivityResult(StartActivityForResult()) { result ->
        result.data?.data?.takeIf { result.resultCode == RESULT_OK }?.let(::useCaptions)
    }

    /**
     * The full screen button turns the picture whichever way the device is held. As soon as it is
     * held that way for real, turning works by itself again.
     */
    private var askedToTurnAt = 0L
    private val isSideways get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val turnListener by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(degrees: Int) {
                // the screen needs a moment to turn; letting go before that would keep it as it was
                if (degrees == ORIENTATION_UNKNOWN || SystemClock.elapsedRealtime() - askedToTurnAt < TURNING_MS) return
                val heldSideways = degrees in 60..120 || degrees in 240..300
                val heldUpright = degrees <= 30 || degrees >= 330 || degrees in 150..210
                if (isSideways && heldSideways || !isSideways && heldUpright) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    disable()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        file = intent.data ?: return finish()
        mimeType = intent.getStringExtra(EXTRA_MIME_TYPE) ?: mimeType
        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        val label = VideoLabel(intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getStringExtra(EXTRA_CHANNEL), videoId)

        // a video that still plays in the floating window makes way for the new one
        current?.get()?.finish()
        current = WeakReference(this)

        val player = LocalPlayer(this, file, videoId ?: file.toString().hashCode().toString(), lifecycleScope)
        this.player = player
        val view = StyledPlayerView(this).apply {
            useController = false
            this.player = player.exo
        }
        airPlay = AirPlaySender(this).also { sender ->
            sender.startDiscovery { found -> runOnUiThread { receivers = found } }
        }

        setContent {
            val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val full = sideways || fullWhileUpright
            LaunchedEffect(full, popped) { showSystemBars(!full) }
            WindTunnelTheme { LocalPlayerScreen(player, view, label, receivers, full, popped, this) }
        }
    }

    override fun onPause() {
        super.onPause()
        // the floating window counts as paused, but goes on playing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) return
        player?.saveProgress()
        player?.pause()
    }

    override fun onStop() {
        super.onStop()
        // the floating window was closed, or the screen is off
        player?.saveProgress()
        player?.pause()
        turnListener.disable()
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        player?.release()
        player = null
        airPlay?.stopDiscovery()
        fileServer?.stop()
        super.onDestroy()
    }

    /** Headset buttons, keyboards and remote controls. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val player = player ?: return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_SPACE -> player.togglePlaying()
            KeyEvent.KEYCODE_MEDIA_PLAY -> player.play()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> player.pause()
            KeyEvent.KEYCODE_MEDIA_REWIND -> player.skip(-LocalPlayer.BACK_MS)
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> player.skip(LocalPlayer.FORWARD_MS)
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    // ------------------------------------------------------------------ screen

    override fun close() = finish()

    override fun showFullScreen(full: Boolean) {
        val upright = (player?.aspectRatio ?: 0f) in 0.01f..0.99f
        if (full && upright) {
            fullWhileUpright = true
            return
        }
        fullWhileUpright = false
        if (full == isSideways) return
        askedToTurnAt = SystemClock.elapsedRealtime()
        requestedOrientation = if (full) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        if (turnListener.canDetectOrientation()) turnListener.enable()
    }

    private fun showSystemBars(show: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun popOut() {
        if (!canPopOut || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        // the system only accepts shapes up to 2.39 : 1
        val ratio = (player?.aspectRatio?.takeIf { it > 0 } ?: (16f / 9)).coerceIn(0.42f, 2.38f)
        try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000)).build())
        } catch (e: IllegalStateException) {
            Log.w(TAG, "No floating window", e)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (player?.isPlaying == true) popOut()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        popped = isInPictureInPictureMode
    }

    // ------------------------------------------------------------------ bookmarks and captions

    override fun addBookmark() {
        val position = player?.addBookmark() ?: return
        toast(getString(R.string.local_player_bookmark_added, formatClock(position)))
    }

    override fun goToBookmark(next: Boolean) {
        if (player?.goToBookmark(next) == false) {
            toast(getString(if (next) R.string.local_player_no_later_bookmark else R.string.local_player_no_earlier_bookmark))
        }
    }

    override fun pickCaptions() = captionPicker.launch(
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/vtt", "application/x-subrip", "text/plain", "application/ttml+xml"))
    )

    private fun useCaptions(captions: Uri) {
        try {
            // still readable the next time the video is opened
            contentResolver.takePersistableUriPermission(captions, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "Captions can only be read this once: $captions", e)
        }
        player?.useCaptions(captions)
        toast(getString(R.string.local_player_captions_loaded))
    }

    // ------------------------------------------------------------------ AirPlay

    override fun castTo(receiver: AirPlayReceiver) {
        val player = player ?: return
        val address = localAddress() ?: return toast(getString(R.string.local_player_airplay_no_address))
        val size = try {
            contentResolver.openFileDescriptor(file, "r")?.use { it.statSize } ?: -1L
        } catch (e: Exception) {
            Log.w(TAG, "File is gone: $file", e)
            -1L
        }
        val server = fileServer ?: LocalFileHttpServer(contentResolver).also { fileServer = it }
        server.setFile(file, mimeType, size)
        if (!server.isAlive) server.start()

        player.saveProgress()
        lifecycleScope.launch {
            if (airPlay?.play(receiver, server.localUrl(address), player.positionMs / 1000.0) == true) {
                player.pause()
                toast(getString(R.string.local_player_airplay_playing, receiver.name))
            } else {
                toast(getString(R.string.local_player_airplay_failed, receiver.name))
            }
        }
    }

    private fun localAddress(): String? = try {
        @Suppress("DEPRECATION")
        val ip = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).connectionInfo.ipAddress
        if (ip != 0) {
            Inet4Address.getByAddress(ByteArray(4) { (ip shr (8 * it)).toByte() }).hostAddress
        } else {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        }
    } catch (e: Exception) {
        Log.w(TAG, "No local address", e)
        null
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val TAG = "LocalPlayerActivity"
        private const val TURNING_MS = 1500L
        const val EXTRA_TITLE = "local_player_title"
        const val EXTRA_CHANNEL = "local_player_channel"
        const val EXTRA_VIDEO_ID = "local_player_video_id"
        const val EXTRA_MIME_TYPE = "local_player_mime_type"

        private var current: WeakReference<LocalPlayerActivity>? = null
    }
}
