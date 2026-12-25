package org.schabi.newpipe.windtunnel

import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment

/**
 * Something that can be picked.
 *
 * @param sign a drawable to show if there is no picture
 */
class PickerEntry(val title: String, val detail: String, val pictures: List<String>, @DrawableRes val sign: Int, val onPick: Runnable)

/** What there is to pick from. */
@Stable
class PickerState {
    /** Null as long as it is being looked up. */
    var entries by mutableStateOf<List<PickerEntry>?>(null)
}

object Pickers {
    /** The dialog should use `WindTunnelSheetTheme` and fill the screen; see [WindowSheet]. */
    @JvmStatic
    fun view(dialog: DialogFragment, title: String, empty: String, state: PickerState): View = dialog.sheetView {
        PickerSheet(title, empty, state) { (dialog.dialog ?: return@PickerSheet).cancel() }
    }
}

@Composable
fun PickerSheet(title: String, empty: String, state: PickerState, onCancel: () -> Unit) = WindowSheet(onCancel, title, scrolls = false) {
    val entries = state.entries
    if (entries.isNullOrEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
            if (entries == null) TunnelSpinner(size = 44.dp) else Text(empty, color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.MenuItem)
        }
        return@WindowSheet
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 6.dp)) {
        items(entries) { entry ->
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { entry.onPick.run() }.heightIn(min = 62.dp).padding(horizontal = 24.dp, vertical = 7.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically
            ) {
                Box(Modifier.size(46.dp).rim()) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
                        VideoPicture(entry.pictures, Modifier.fillMaxSize(), trim = false) {
                            SignIcon(entry.sign, Modifier.size(22.dp))
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.MenuItem)
                    if (entry.detail.isNotEmpty()) Text(entry.detail, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
                }
            }
        }
    }
}
