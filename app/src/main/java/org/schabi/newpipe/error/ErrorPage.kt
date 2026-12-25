package org.schabi.newpipe.error

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.StringSection
import org.schabi.newpipe.windtunnel.StringsArriving
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelTextField
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.clearOfTheSides
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.stringsLeaving
import org.schabi.newpipe.windtunnel.windTunnelPage

/**
 * A problem that can be reported.
 *
 * @param facts names and values
 * @param details where in the code it happened
 */
@Stable
class ErrorPageState(val message: CharSequence, val facts: List<Pair<String, String>>, val details: String) {
    var comment by mutableStateOf(TextFieldValue())
}

interface ErrorPageEvents {
    fun onBack()
    fun onShare()
    fun onEmail()
    fun onCopy()
    fun onGitHub()
}

/** Keeps to the simple parts, as it may be the drawing of a page that has gone wrong. */
@Composable
fun ErrorScreen(page: ErrorPageState, events: ErrorPageEvents) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 60 } }
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        Column(Modifier.fillMaxSize().clearOfTheSides().imePadding().verticalScroll(scroll)) {
            Column(Modifier.padding(start = TITLE_LEFT, end = TITLE_LEFT, top = statusBarHeight() + 54.dp), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.error_report_title), Modifier.semantics { heading() }, style = WindTunnel.PageTitle)
                Text(stringResource(R.string.sorry_string), color = WindTunnel.Milk.copy(alpha = 0.86f), style = WindTunnel.MenuItem)
                Text(stringResource(R.string.guru_meditation), color = WindTunnel.Milk.copy(alpha = 0.6f), style = WindTunnel.Small)
            }
            StringsArriving()
            StringSection(WindTunnelIcons.Warning, stringResource(R.string.what_happened_headline)) { LinkedText(page.message, style = WindTunnel.MenuItem) }
            StringSection(WindTunnelIcons.Info, stringResource(R.string.what_device_headline)) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for ((name, value) in page.facts) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(name, Modifier.width(112.dp), WindTunnel.Milk.copy(alpha = 0.6f), style = WindTunnel.Small)
                                Text(value, Modifier.weight(1f), style = WindTunnel.Small)
                            }
                        }
                    }
                }
            }
            StringSection(WindTunnelIcons.Bug, stringResource(R.string.error_details_headline)) {
                SelectionContainer(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WindTunnel.Well)) {
                    Text(
                        page.details,
                        Modifier.horizontalScroll(rememberScrollState()).padding(14.dp),
                        WindTunnel.Milk.copy(alpha = 0.86f),
                        softWrap = false,
                        style = WindTunnel.Small.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp)
                    )
                }
            }
            StringSection(WindTunnelIcons.Edit, stringResource(R.string.your_comment)) { TunnelTextField(page.comment, { page.comment = it }, stringResource(R.string.your_comment), lines = 3) }
            StringSection(WindTunnelIcons.Share, stringResource(R.string.page_error_report)) {
                TunnelButton(stringResource(R.string.error_report_button_text), events::onEmail, Modifier.fillMaxWidth())
                Text(stringResource(R.string.error_report_open_github_notice), Modifier.padding(top = 10.dp, bottom = 2.dp), WindTunnel.Milk.copy(alpha = 0.78f), style = WindTunnel.Small)
                TunnelButton(stringResource(R.string.copy_for_github), events::onCopy, Modifier.fillMaxWidth(), primary = false, icon = WindTunnelIcons.Copy)
                TunnelButton(stringResource(R.string.error_report_open_issue_button_text), events::onGitHub, Modifier.fillMaxWidth(), primary = false, icon = WindTunnelIcons.External)
            }
            Spacer(Modifier.fillMaxWidth().height(navigationBarHeight() + 60.dp).stringsLeaving())
        }
        TopShade(scrolled)
        PageBack(scrolled, events::onBack)
        PageTools(scrolled, Modifier.align(Alignment.TopEnd)) { IconTap(WindTunnelIcons.Share, stringResource(R.string.share), events::onShare, iconSize = 21.dp) }
    }
}
