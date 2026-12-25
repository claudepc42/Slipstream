package org.schabi.newpipe.fragments

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.fragment.app.Fragment
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.surroundingTabs
import org.schabi.newpipe.windtunnel.windTunnelPage

/** Pages in tabs that have nothing to show but a message, or not even that. */
object MessagePages {
    /** @param message null for an empty page */
    @JvmStatic
    fun create(fragment: Fragment, message: PageError?, title: String): View = ComposePages.create(fragment.requireContext()) {
        MessageScreen(message, title, fragment.surroundingTabs(), fragment)
    }
}

@Composable
fun MessageScreen(message: PageError?, title: String, tabs: TabbedPageState?, owner: Any) {
    val list = rememberFlowListState()
    tabs?.Follow(owner, list)
    val center = androidx.compose.runtime.remember(message, title) { message?.let { FlowBlock("message") { PageMessage(title, it.message, it.choices) } } }
    Box(Modifier.fillMaxSize().windTunnelPage().nestedScroll(rememberNestedScrollInteropConnection())) {
        FlowList(emptyList(), list = list, before = tabs?.blocks.orEmpty(), center = center, footer = tabs?.footer() ?: PageRoom.footer())
    }
}
