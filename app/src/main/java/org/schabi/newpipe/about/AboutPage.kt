package org.schabi.newpipe.about

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.Bead
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.ROUND
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.Sign
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.StationHeading
import org.schabi.newpipe.windtunnel.StationText
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelTabs
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.windTunnelPage

private class AboutLink(val icon: ImageVector, @StringRes val title: Int, @StringRes val text: Int, val url: String)

private val LINKS = listOf(
    AboutLink(WindTunnelIcons.Info, R.string.faq_title, R.string.faq_description, "https://newpipe.net/FAQ/"),
    AboutLink(WindTunnelIcons.Edit, R.string.contribution_title, R.string.contribution_encouragement, "https://github.com/TeamNewPipe/NewPipe"),
    AboutLink(WindTunnelIcons.Heart, R.string.donation_title, R.string.donation_encouragement, "https://newpipe.net/donate/"),
    AboutLink(WindTunnelIcons.Globe, R.string.website_title, R.string.website_encouragement, "https://newpipe.net/"),
    AboutLink(WindTunnelIcons.Lock, R.string.privacy_policy_title, R.string.privacy_policy_encouragement, "https://newpipe.net/legal/privacy/")
)

@Composable
fun AboutScreen(version: String, parts: List<LicensedPart>, onOpen: (String) -> Unit, onLicense: (LicensedPart) -> Unit, first: Int = 0, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(first) }
    val before = remember(version) { listOf(FlowBlock("title") { Title(version) }, FlowBlock("tabs") { Tabs(tab) { tab = it } }) }
    val links = remember { listOf(FlowBlock("origin") { StationText(stringResource(R.string.about_origin)) }) + LINKS.map { link -> FlowBlock("link ${link.url}") { Link(link) { onOpen(link.url) } } } }
    val licenses = remember(parts) {
        listOf(FlowBlock("license") { OwnLicense { onLicense(Licenses.NEWPIPE) } }, FlowBlock("others") { StationHeading(stringResource(R.string.title_licenses)) }) +
            parts.mapIndexed { index, part -> FlowBlock("part $index") { Part(part) { onLicense(part) } } }
    }
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        // each tab keeps its own place
        key(tab) {
            val list = rememberFlowListState()
            val scrolled by list.scrolled()
            FlowList(emptyList(), list = list, before = before, after = if (tab == 0) links else licenses, footer = navigationBarHeight() + 24.dp, gap = SPARSE)
            TopShade(scrolled)
            PageBack(scrolled, onBack)
        }
    }
}

/** The sign of the app is a round thing in a wind tunnel, so on this page there is a real one. */
@Composable
private fun Title(version: String) = Row(
    Modifier.fillMaxWidth().padding(start = TITLE_LEFT, end = 34.dp, top = statusBarHeight() + 54.dp, bottom = 10.dp),
    Arrangement.spacedBy(20.dp),
    Alignment.CenterVertically
) {
    Box(Modifier.weight(1f)) {
        Column(Modifier.widthIn(max = 400.dp).partsTheFlow(corner = 24.dp, side = 14.dp, above = 11.dp, at = 57.4.dp), Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = WindTunnel.PageTitle, maxLines = 1)
            Text(version, color = WindTunnel.Saffron, style = WindTunnel.LabelStrong)
            Text(stringResource(R.string.app_description), color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
        }
    }
    Box(Modifier.size(84.dp).partsTheFlow(ROUND, 5.dp, 5.dp, share = 0.58f).background(WindTunnel.Coral, CircleShape))
}

@Composable
private fun Tabs(selected: Int, onPick: (Int) -> Unit) = Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = SWEEP)) {
    TunnelTabs(listOf(stringResource(R.string.tab_about), stringResource(R.string.tab_licenses)), selected, onPick)
}

@Composable
private fun Link(link: AboutLink, onClick: () -> Unit) = Station({ Sign(link.icon) }, onClick = onClick) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(stringResource(link.title), style = WindTunnel.EpisodeTitle)
        Text(stringResource(link.text), color = WindTunnel.Milk.copy(alpha = 0.66f), style = WindTunnel.Small)
    }
    Icon(WindTunnelIcons.External, null, Modifier.size(18.dp), WindTunnel.Milk.copy(alpha = 0.6f))
}

@Composable
private fun OwnLicense(onClick: () -> Unit) = Station({ Sign(WindTunnelIcons.File) }, onClick = onClick) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(stringResource(R.string.app_license_title), style = WindTunnel.EpisodeTitle)
        Text(stringResource(R.string.app_license), color = WindTunnel.Milk.copy(alpha = 0.66f), style = WindTunnel.Small)
        Text(stringResource(R.string.read_full_license), Modifier.padding(top = 4.dp), WindTunnel.Coral, style = WindTunnel.LabelStrong)
    }
}

@Composable
private fun Part(part: LicensedPart, onClick: () -> Unit) = Station({ Bead() }, onClick = onClick.takeIf { part.license.isNotEmpty() }) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(part.name, style = WindTunnel.MenuItem)
        Text(listOf(part.author, part.license).filter { it.isNotEmpty() }.joinToString(", "), color = WindTunnel.Milk.copy(alpha = 0.66f), style = WindTunnel.Small)
    }
}

/** For a sheet. */
@Composable
fun ColumnScope.LicenseText(part: LicensedPart, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val text by produceState(emptyList<String>(), part) { value = withContext(Dispatchers.IO) { Licenses.text(context, part.license) } }
    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp)) {
        items(text) { Text(it, color = WindTunnel.Milk.copy(alpha = 0.86f), style = WindTunnel.Small) }
    }
    part.website?.let { TunnelButton(stringResource(R.string.open_website_license), { onOpen(it) }, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp), primary = false, icon = WindTunnelIcons.External) }
}
