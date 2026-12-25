package org.schabi.newpipe.local.subscription

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import java.util.function.Consumer
import org.schabi.newpipe.R
import org.schabi.newpipe.info_list.SubPage
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.util.text.withWebLinks
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.Sign
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.StationText
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelTextField
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled

/** How to get subscriptions out of a service and into the app. */
object ImportPages {
    /**
     * @param text what has to be done at the service
     * @param hint what is to be typed in, or null if there will be a file
     * @param onImport gets what was typed, or an empty text for a file
     */
    @JvmStatic
    fun create(fragment: Fragment, text: String, hint: String?, buttons: SubPageEvents, onImport: Consumer<String>): View = ComposePages.create(fragment.requireContext()) {
        ImportScreen(text, hint, buttons, onImport)
    }
}

@Composable
fun ImportScreen(text: String, hint: String?, buttons: SubPageEvents, onImport: Consumer<String>) {
    val list = rememberFlowListState()
    val scrolled by list.scrolled()
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val blocks = remember(text, hint) {
        listOf(
            FlowBlock("title") { PageHeader(stringResource(R.string.import_title), below = true, tools = 1, after = SWEEP) },
            FlowBlock("text") { StationText(text.withWebLinks()) },
            FlowBlock("import") {
                val start = { onImport.accept(typed.text.trim()) }
                Station({ Sign(if (hint == null) WindTunnelIcons.File else WindTunnelIcons.Person) }) {
                    Column(Modifier.weight(1f).widthIn(max = 440.dp), Arrangement.spacedBy(12.dp)) {
                        if (hint != null) TunnelTextField(typed, { typed = it }, hint, onDone = start, type = KeyboardType.Uri)
                        TunnelButton(stringResource(if (hint == null) R.string.import_file_title else R.string.import_title), start, Modifier.fillMaxWidth(), enabled = hint == null || typed.text.isNotBlank())
                    }
                }
            }
        )
    }
    SubPage(scrolled, buttons) {
        Box(Modifier.fillMaxSize().imePadding()) { FlowList(emptyList(), list = list, before = blocks, footer = PageRoom.footer(), gap = SPARSE) }
    }
}
