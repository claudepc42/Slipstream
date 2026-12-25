package org.schabi.newpipe.qr

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.journeyapps.barcodescanner.CaptureManager
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.FlowSurface
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.RoundAction
import org.schabi.newpipe.windtunnel.SystemBars
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelOnVideo as WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.statusBarHeight

/** The camera, looking for a QR code. The library does the looking; what is on top of the picture is our own. */
class PortraitCaptureActivity : AppCompatActivity() {
    private lateinit var camera: DecoratedBarcodeView
    private lateinit var capture: CaptureManager
    private var isLit by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        SystemBars.clear(this, true)
        super.onCreate(savedInstanceState)

        camera = LayoutInflater.from(this).inflate(R.layout.qr_camera, null) as DecoratedBarcodeView
        camera.setTorchListener(object : DecoratedBarcodeView.TorchListener {
            override fun onTorchOn() {
                isLit = true
            }

            override fun onTorchOff() {
                isLit = false
            }
        })
        val canLight = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        setContent {
            WindTunnelTheme(WindTunnel) {
                Box(Modifier.fillMaxSize().background(WindTunnel.Night)) {
                    AndroidView({ camera }, Modifier.fillMaxSize())
                    ScannerOverlay(isLit.takeIf { canLight }, ::finish) { if (isLit) camera.setTorchOff() else camera.setTorchOn() }
                }
            }
        }

        capture = CaptureManager(this, camera)
        capture.initializeFromIntent(intent, savedInstanceState)
        capture.decode()
    }

    override fun onResume() {
        super.onResume()
        capture.onResume()
    }

    override fun onPause() {
        super.onPause()
        capture.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        capture.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        capture.onSaveInstanceState(outState)
    }

    @Deprecated("The library asks for the camera in this way")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        capture.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    /** The volume keys switch the light. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = camera.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event)
}

/**
 * Lines that part around the window in which the code is looked for.
 *
 * @param lit whether the light is on, or null if there is none
 */
@Composable
internal fun ScannerOverlay(lit: Boolean?, onBack: () -> Unit, onLight: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // the library looks into a square that leaves a tenth free at both sides
    val side = minOf(maxWidth, maxHeight) * 0.8f
    val pulse by rememberInfiniteTransition(label = "corners").animateFloat(0.55f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
    Box(
        Modifier.fillMaxSize().drawBehind {
            val length = side.toPx()
            val window = Rect(Offset(center.x - length / 2, center.y - length / 2), Size(length, length))
            val round = CornerRadius(CORNER.toPx())
            val shape = Path().apply { addRoundRect(RoundRect(window, round)) }
            clipPath(shape, ClipOp.Difference) { drawRect(WindTunnel.Night, alpha = 0.74f) }
            drawPath(shape, WindTunnel.Milk, 0.45f, Stroke(1.2.dp.toPx()))
            // only the corners shine
            val around = PathMeasure().apply { setPath(shape, false) }.length
            val quarter = around / 4
            val shining = 74.dp.toPx()
            // the outline begins where the upper left corner ends
            val shift = CORNER.toPx() * 0.785f + shining / 2
            val corners = Stroke(3.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(shining, quarter - shining), shift))
            drawPath(shape, WindTunnel.Coral, pulse, corners)
        }
    )
    FlowSurface(Modifier.fillMaxSize()) {
        // where the way back is
        Spacer(Modifier.padding(start = 12.dp, top = statusBarHeight() + 13.dp).size(26.dp, 30.dp).partsTheFlow(corner = 20.dp, side = 9.dp, above = 8.dp, shift = (-6).dp))
        Box(Modifier.align(Alignment.Center).size(side).partsTheFlow(corner = CORNER, side = 9.dp, above = 9.dp))
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = statusBarHeight() + 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.qr_scan_prompt),
                Modifier.padding(horizontal = 40.dp).partsTheFlow(corner = 24.dp, side = 16.dp, above = 10.dp).semantics { heading() },
                textAlign = TextAlign.Center,
                style = WindTunnel.SheetTitle
            )
        }
        if (lit != null) {
            RoundAction(
                if (lit) WindTunnelIcons.Flash else WindTunnelIcons.FlashOff,
                stringResource(if (lit) R.string.qr_light_off else R.string.qr_light_on),
                onLight,
                Modifier.align(Alignment.BottomCenter).padding(bottom = navigationBarHeight() + 34.dp),
                size = 58.dp,
                on = lit
            )
        }
    }
    PageBack(false, onBack)
}

private val CORNER = 40.dp
