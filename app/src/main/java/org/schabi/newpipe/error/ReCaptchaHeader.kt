package org.schabi.newpipe.error

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.FlowSurface
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.clearOfTheSides
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.statusBarHeight

/** Above the page of a website that wants to know whether there is somebody. */
object ReCaptchaHeader {
    @JvmStatic
    fun show(view: ComposeView, onDone: Runnable) = view.setContent { WindTunnelTheme { ReCaptchaTitle(onDone::run) } }
}

@Composable
fun ReCaptchaTitle(onDone: () -> Unit) = FlowSurface(Modifier.fillMaxWidth().background(WindTunnel.Deep)) {
    Row(
        Modifier.fillMaxWidth().clearOfTheSides().padding(start = TITLE_LEFT, end = 17.dp, top = statusBarHeight() + 14.dp, bottom = 16.dp),
        Arrangement.spacedBy(20.dp),
        Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).partsTheFlow(corner = 22.dp, side = 10.dp, above = 5.dp), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.title_activity_recaptcha), Modifier.semantics { heading() }, style = WindTunnel.SheetTitle)
            Text(stringResource(R.string.subtitle_activity_recaptcha), color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
        }
        TunnelButton(stringResource(R.string.done), onDone, Modifier.partsTheFlow(corner = 28.dp, side = 6.dp, above = 6.dp))
    }
}
