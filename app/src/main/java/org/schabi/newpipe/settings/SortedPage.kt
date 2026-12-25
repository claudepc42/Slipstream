package org.schabi.newpipe.settings

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.util.text.withWebLinks
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.SortItem
import org.schabi.newpipe.windtunnel.SortedList
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.windTunnelPage

/** A page of settings with things to put into order, to add and to remove. */
@Stable
class SortedPageState(val title: String, val text: String, val addLabel: String) {
    var items by mutableStateOf(emptyList<SortItem>())

    /** Whether something is being added right now. */
    var isAdding by mutableStateOf(false)
}

interface SortedPageEvents {
    fun onMoved(from: Int, to: Int)
    fun onRemoved(index: Int)

    /** Only for pages where one of the things is in use. */
    fun onChosen(index: Int) = Unit
    fun onAdd()
    fun onRestoreDefaults()
}

object SortedPages {
    /** @param canChoose whether one of the things is in use, and another one can be chosen */
    @JvmStatic
    fun create(fragment: Fragment, page: SortedPageState, canChoose: Boolean, events: SortedPageEvents): View = ComposePages.create(fragment.requireContext()) {
        SortedScreen(page, canChoose, events) { fragment.requireActivity().onBackPressedDispatcher.onBackPressed() }
    }
}

@Composable
fun SortedScreen(page: SortedPageState, canChoose: Boolean, events: SortedPageEvents, onBack: () -> Unit) {
    val list = rememberLazyListState()
    val scrolled by list.scrolled()
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        SortedList(
            page.items,
            PaddingValues(top = statusBarHeight() + 54.dp, bottom = navigationBarHeight() + 28.dp),
            events::onMoved,
            Modifier.fillMaxSize(),
            list,
            onRemove = { events.onRemoved(page.items.indexOf(it)) },
            onPick = if (canChoose) ({ events.onChosen(page.items.indexOf(it)) }) else null,
            before = {
                Column(Modifier.padding(start = TITLE_LEFT, end = TITLE_LEFT, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                    Text(page.title, Modifier.semantics { heading() }, style = WindTunnel.SheetTitle)
                    if (page.text.isNotEmpty()) LinkedText(page.text.withWebLinks(), color = WindTunnel.Milk.copy(alpha = 0.78f))
                }
            },
            after = {
                Box(Modifier.fillMaxWidth().padding(top = 18.dp), Alignment.Center) {
                    if (page.isAdding) TunnelSpinner(size = 44.dp) else TunnelButton(page.addLabel, events::onAdd, icon = WindTunnelIcons.Add)
                }
            }
        )
        TopShade(scrolled)
        PageBack(scrolled, onBack)
        PageTools(scrolled, Modifier.align(Alignment.TopEnd)) { IconTap(WindTunnelIcons.Retry, stringResource(R.string.restore_defaults), events::onRestoreDefaults, iconSize = 21.dp) }
    }
}
