package org.schabi.newpipe.local.subscription.dialog

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.local.subscription.FeedGroupIcon
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.windtunnel.SignIcon
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.TunnelTextField
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindowSheet
import org.schabi.newpipe.windtunnel.rim

/** A group of channels while it is being put together or changed. */
@Stable
class FeedGroupSheetState(val isNew: Boolean) {
    enum class Part { GROUP, SIGN, CHANNELS, DELETE }

    var part by mutableStateOf(Part.GROUP)
    var name by mutableStateOf(TextFieldValue())
    var isNameMissing by mutableStateOf(false)

    /** The sign that has been picked, if any. */
    var icon by mutableStateOf<FeedGroupIcon?>(null)

    /** The one the group had before. */
    var oldIcon by mutableStateOf(FeedGroupIcon.ALL)

    /** Those to choose from, depending on [query] and [onlyUngrouped]; null until they are there. */
    var channels by mutableStateOf<List<SubscriptionEntity>?>(null)
    var chosen by mutableStateOf(emptySet<Long>())
        private set
    private var hasChosen = false
    var query by mutableStateOf(TextFieldValue())
    var onlyUngrouped by mutableStateOf(false)

    /** Whether it is being saved, so that nothing can be changed any more. */
    var isBusy by mutableStateOf(false)

    /** Nobody has touched it yet. */
    val isUntouched get() = name.text.isEmpty() && icon == null && !hasChosen

    fun choose(channel: Long) {
        hasChosen = true
        chosen = if (channel in chosen) chosen - channel else chosen + channel
    }

    /** What is in the group already, as long as nothing else was chosen. */
    fun suggest(channels: Set<Long>) {
        if (!hasChosen) chosen = channels
    }

    fun save(state: Bundle) {
        state.putInt("part", part.ordinal)
        state.putString("name", name.text)
        state.putInt("icon", icon?.ordinal ?: -1)
        if (hasChosen) state.putLongArray("chosen", chosen.toLongArray())
        state.putString("query", query.text)
        state.putBoolean("onlyUngrouped", onlyUngrouped)
    }

    fun restore(state: Bundle) {
        part = Part.entries[state.getInt("part")]
        name = state.getString("name").orEmpty().let { TextFieldValue(it, TextRange(it.length)) }
        icon = FeedGroupIcon.entries.getOrNull(state.getInt("icon", -1))
        state.getLongArray("chosen")?.let {
            chosen = it.toSet()
            hasChosen = true
        }
        query = state.getString("query").orEmpty().let { TextFieldValue(it, TextRange(it.length)) }
        onlyUngrouped = state.getBoolean("onlyUngrouped")
    }
}

interface FeedGroupSheetEvents {
    fun onSave()
    fun onDelete()

    /** The query or the switch for the channels has changed. */
    fun onFilter()
    fun onCancel()
}

@Composable
fun FeedGroupSheet(page: FeedGroupSheetState, events: FeedGroupSheetEvents) {
    fun back() {
        page.part = FeedGroupSheetState.Part.GROUP
        if (page.query.text.isNotEmpty()) {
            page.query = TextFieldValue()
            events.onFilter()
        }
    }
    BackHandler(page.part != FeedGroupSheetState.Part.GROUP, ::back)
    val count = pluralStringResource(R.plurals.feed_group_dialog_selection_count, page.chosen.size, page.chosen.size)
    WindowSheet(
        { if (!page.isBusy) events.onCancel() },
        when (page.part) {
            FeedGroupSheetState.Part.GROUP, FeedGroupSheetState.Part.DELETE -> stringResource(if (page.isNew) R.string.group_new else R.string.group_edit)
            FeedGroupSheetState.Part.SIGN -> stringResource(R.string.group_sign)
            FeedGroupSheetState.Part.CHANNELS -> stringResource(R.string.feed_group_dialog_select_subscriptions)
        },
        if (page.part == FeedGroupSheetState.Part.CHANNELS) count else null,
        scrolls = page.part == FeedGroupSheetState.Part.GROUP || page.part == FeedGroupSheetState.Part.DELETE
    ) {
        when (page.part) {
            FeedGroupSheetState.Part.GROUP -> Overview(page, events, count)
            FeedGroupSheetState.Part.SIGN -> Signs(page)
            FeedGroupSheetState.Part.CHANNELS -> Channels(page, events, ::back)
            FeedGroupSheetState.Part.DELETE -> Delete(page, events)
        }
    }
}

@Composable
private fun Overview(page: FeedGroupSheetState, events: FeedGroupSheetEvents, count: String) = Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
    val sign = stringResource(R.string.group_sign)
    val missing = stringResource(R.string.feed_group_dialog_empty_name)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(WindTunnel.Control)
                .border(1.3.dp, WindTunnel.Milk.copy(alpha = 0.6f), CircleShape)
                .clickable(role = Role.Button) { page.part = FeedGroupSheetState.Part.SIGN }
                .semantics { contentDescription = sign },
            Alignment.Center
        ) { SignIcon((page.icon ?: page.oldIcon).drawableResource, Modifier.size(27.dp)) }
        TunnelTextField(
            page.name,
            {
                page.name = it
                if (it.text.isNotBlank()) page.isNameMissing = false
            },
            stringResource(R.string.name),
            Modifier.weight(1f).semantics { if (page.isNameMissing) error(missing) },
            grabFocus = page.isNew && page.isUntouched
        )
    }
    if (page.isNameMissing) Text(missing, Modifier.padding(start = 86.dp), WindTunnel.Coral, style = WindTunnel.Small)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button) { page.part = FeedGroupSheetState.Part.CHANNELS }
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(32.dp),
        Alignment.CenterVertically
    ) {
        Icon(WindTunnelIcons.People, null, Modifier.size(23.dp), WindTunnel.Milk)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.feed_group_dialog_select_subscriptions), style = WindTunnel.MenuItem)
            Text(count, color = WindTunnel.Saffron, style = WindTunnel.Label)
        }
        Icon(WindTunnelIcons.Next, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.6f))
    }
    TunnelButton(stringResource(if (page.isNew) R.string.create else R.string.ok), events::onSave, Modifier.fillMaxWidth(), enabled = !page.isBusy)
    if (!page.isNew) TunnelButton(stringResource(R.string.delete), { page.part = FeedGroupSheetState.Part.DELETE }, Modifier.fillMaxWidth(), primary = false, icon = WindTunnelIcons.Delete, enabled = !page.isBusy)
    TunnelButton(stringResource(R.string.cancel), events::onCancel, Modifier.fillMaxWidth(), primary = false, enabled = !page.isBusy)
}

@Composable
private fun Delete(page: FeedGroupSheetState, events: FeedGroupSheetEvents) = Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.feed_group_dialog_delete_message), Modifier.padding(bottom = 12.dp), WindTunnel.Milk.copy(alpha = 0.86f), style = WindTunnel.MenuItem)
    TunnelButton(stringResource(R.string.delete), events::onDelete, Modifier.fillMaxWidth(), icon = WindTunnelIcons.Delete, enabled = !page.isBusy)
    TunnelButton(stringResource(R.string.cancel), { page.part = FeedGroupSheetState.Part.GROUP }, Modifier.fillMaxWidth(), primary = false, enabled = !page.isBusy)
}

@Composable
private fun Signs(page: FeedGroupSheetState) {
    val current = page.icon ?: page.oldIcon
    LazyVerticalGrid(GridCells.Adaptive(58.dp), Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(FeedGroupIcon.entries) { icon ->
            val on = icon == current
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Box(
                    Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (on) WindTunnel.Coral else WindTunnel.Control)
                        .border(1.3.dp, if (on) Color.Transparent else WindTunnel.Milk.copy(alpha = 0.4f), CircleShape)
                        .selectable(on, role = Role.RadioButton) {
                            page.icon = icon
                            page.part = FeedGroupSheetState.Part.GROUP
                        }
                        .semantics { contentDescription = icon.name.lowercase().replace('_', ' ') },
                    Alignment.Center
                ) { SignIcon(icon.drawableResource, Modifier.size(24.dp), if (on) WindTunnel.CoralInk else WindTunnel.Milk) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Channels(page: FeedGroupSheetState, events: FeedGroupSheetEvents, onDone: () -> Unit) {
    TunnelTextField(
        page.query,
        {
            val isOther = it.text != page.query.text
            page.query = it
            if (isOther) events.onFilter()
        },
        stringResource(R.string.search),
        Modifier.padding(horizontal = 24.dp)
    )
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(page.onlyUngrouped, role = Role.Switch) {
                page.onlyUngrouped = it
                events.onFilter()
            }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.feed_group_show_only_ungrouped_subscriptions), Modifier.weight(1f), style = WindTunnel.Label)
        TunnelToggle(page.onlyUngrouped)
    }
    val channels = page.channels
    if (channels.isNullOrEmpty()) {
        Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
            when {
                channels == null -> TunnelSpinner(size = 44.dp)
                page.query.text.isNotEmpty() || page.onlyUngrouped -> Text(stringResource(R.string.search_no_results), style = WindTunnel.MenuItem)
                else -> Text(stringResource(R.string.no_channel_subscribed_yet), style = WindTunnel.MenuItem)
            }
        }
    } else {
        LazyVerticalGrid(
            GridCells.Adaptive(84.dp),
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(channels, { it.uid }) { Channel(it, it.uid in page.chosen) { page.choose(it.uid) } }
        }
    }
    TunnelButton(stringResource(R.string.ok), onDone, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp))
}

@Composable
private fun Channel(channel: SubscriptionEntity, isChosen: Boolean, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(24.dp)).toggleable(isChosen, role = Role.Checkbox) { onClick() }.padding(6.dp),
    Arrangement.spacedBy(7.dp),
    Alignment.CenterHorizontally
) {
    Box(Modifier.size(62.dp).rim(selected = isChosen)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
            VideoPicture(InfoEntries.pictures(ImageStrategy.dbUrlToImageList(channel.avatarUrl)), Modifier.fillMaxSize(), trim = false) {
                Icon(WindTunnelIcons.Person, null, Modifier.size(26.dp), WindTunnel.Milk.copy(alpha = 0.5f))
            }
            if (isChosen) {
                Box(Modifier.fillMaxSize().background(WindTunnel.Night.copy(alpha = 0.62f)), Alignment.Center) { Icon(WindTunnelIcons.Check, null, Modifier.size(25.dp), WindTunnel.Saffron) }
            }
        }
    }
    Text(channel.name.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = WindTunnel.Small)
}
