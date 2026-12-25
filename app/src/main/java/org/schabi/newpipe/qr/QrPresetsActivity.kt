package org.schabi.newpipe.qr

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.Sign
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.StationText
import org.schabi.newpipe.windtunnel.SystemBars
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelChip
import org.schabi.newpipe.windtunnel.TunnelTextField
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.windTunnelPage

/** Lets the user set up the three QR quick-download presets: name, video or audio, quality, on/off. */
class QrPresetsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        SystemBars.clear(this)
        super.onCreate(savedInstanceState)
        setContent {
            WindTunnelTheme {
                var presets by remember { mutableStateOf(QrPreset.loadAll(this)) }
                QrPresetsScreen(presets, ::finish) { changed ->
                    val all = presets.map { if (it.slot == changed.slot) changed else it }
                    if (all.none { it.enabled }) {
                        Toast.makeText(this, R.string.qr_preset_enable_one, Toast.LENGTH_LONG).show()
                    } else {
                        presets = all
                        // an empty name would leave nothing to pick; the old one stays until there is another
                        val name = changed.name.trim().ifEmpty { QrPreset.load(this, changed.slot).name }
                        QrPreset.save(this, changed.copy(name = name))
                    }
                }
            }
        }
    }
}

/** @param onChange is called with every change, there is nothing to save in the end */
@Composable
fun QrPresetsScreen(presets: List<QrPreset>, onBack: () -> Unit, onChange: (QrPreset) -> Unit) {
    val list = rememberFlowListState()
    val scrolled by list.scrolled()
    val title = remember { FlowBlock("title") { PageHeader(stringResource(R.string.qr_presets_title), below = true, tools = 0, after = SWEEP) } }
    val description = remember { FlowBlock("description") { StationText(stringResource(R.string.qr_presets_description)) } }
    Box(Modifier.fillMaxSize().windTunnelPage().imePadding()) {
        FlowList(
            entries = emptyList(),
            list = list,
            before = listOf(title, description),
            after = presets.map { preset -> FlowBlock("preset ${preset.slot}") { Preset(preset, onChange) } },
            footer = navigationBarHeight() + 24.dp,
            gap = SPARSE
        )
        TopShade(scrolled)
        PageBack(scrolled, onBack)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Preset(preset: QrPreset, onChange: (QrPreset) -> Unit) = Station(
    { Sign(if (preset.audio) WindTunnelIcons.Sound else WindTunnelIcons.Film, preset.enabled, 46.dp) },
    Modifier.padding(top = 10.dp, bottom = 14.dp),
    alignment = Alignment.Top
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
        var name by remember { mutableStateOf(TextFieldValue(preset.name)) }
        TunnelTextField(
            name,
            {
                name = it
                onChange(preset.copy(name = it.text))
            },
            stringResource(LABELS[preset.slot - 1])
        )
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for (audio in listOf(false, true)) {
                TunnelChip(stringResource(if (audio) R.string.qr_preset_type_audio else R.string.qr_preset_type_video), preset.audio == audio, {
                    // the qualities of the other kind do not apply any more
                    if (preset.audio != audio) onChange(preset.copy(audio = audio, quality = if (audio) 128 else 720))
                })
            }
        }
        val qualities = if (preset.audio) QrPreset.AUDIO_QUALITIES else QrPreset.VIDEO_QUALITIES
        val chosen = qualities.minByOrNull { abs(it - preset.quality) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (quality in qualities) TunnelChip(if (preset.audio) "$quality kbps" else "${quality}p", quality == chosen, { onChange(preset.copy(quality = quality)) }, sidePadding = 13.dp)
        }
        Row(
            Modifier.fillMaxWidth().toggleable(preset.enabled, role = Role.Switch) { onChange(preset.copy(enabled = it)) }.padding(vertical = 10.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.qr_preset_use), Modifier.weight(1f), style = WindTunnel.MenuItem)
            TunnelToggle(preset.enabled)
        }
    }
}

private val LABELS = listOf(R.string.qr_preset_1_label, R.string.qr_preset_2_label, R.string.qr_preset_3_label)
