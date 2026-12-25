package org.schabi.newpipe.settings

import android.annotation.SuppressLint
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import androidx.preference.TwoStatePreference
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.R
import org.schabi.newpipe.settings.custom.NotificationActionsPreference
import org.schabi.newpipe.settings.preferencesearch.PreferenceSearchItem
import org.schabi.newpipe.windtunnel.Bead
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.Sign
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.StationHeading
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.windTunnelPage

/** One line of a settings page, as its preference is right now. */
internal data class SettingRow(
    val id: String,
    val kind: Kind,
    val title: String,
    /** What it is about. */
    val text: String,
    /** What is chosen, for those with something to choose from. */
    val value: String,
    val on: Boolean,
    val enabled: Boolean,
    val icon: ImageVector?
) {
    enum class Kind { HEADING, SWITCH, PAGE, OTHER, NOTIFICATION_BUTTONS }
}

/**
 * What a page of settings shows. The settings themselves are still kept, checked and connected to
 * each other by the preferences of the fragment; this only looks at them.
 */
@Stable
class SettingsPageState {
    var title by mutableStateOf("")
        private set
    internal var rows by mutableStateOf(emptyList<SettingRow>())
        private set
    private var preferences = emptyMap<String, Preference>()

    /** Key of the setting that was found by the search. */
    var wanted by mutableStateOf<String?>(null)

    /** @param adapter tells when something about the preferences has changed */
    fun follow(screen: PreferenceScreen, adapter: RecyclerView.Adapter<*>) {
        look(screen)
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = look(screen)
            override fun onItemRangeChanged(first: Int, count: Int) = look(screen)
            override fun onItemRangeInserted(first: Int, count: Int) = look(screen)
            override fun onItemRangeRemoved(first: Int, count: Int) = look(screen)
            override fun onItemRangeMoved(from: Int, to: Int, count: Int) = look(screen)
        })
    }

    private fun look(screen: PreferenceScreen) {
        title = screen.title?.toString().orEmpty()
        val found = LinkedHashMap<String, Preference>()
        fun collect(group: PreferenceGroup) {
            for (i in 0 until group.preferenceCount) {
                val preference = group.getPreference(i)
                if (!preference.isVisible) continue
                found["${found.size} ${preference.key.orEmpty()}"] = preference
                // the pages behind a preference belong to other fragments
                if (preference is PreferenceCategory) collect(preference)
            }
        }
        collect(screen)
        preferences = found
        rows = found.map { (id, preference) -> preference.toRow(id) }
    }

    internal fun preferenceOf(row: SettingRow) = preferences[row.id]

    @SuppressLint("RestrictedApi")
    internal fun tap(row: SettingRow) {
        preferences[row.id]?.performClick()
    }

    private fun Preference.toRow(id: String): SettingRow {
        val kind = when {
            this is PreferenceCategory -> SettingRow.Kind.HEADING
            this is NotificationActionsPreference -> SettingRow.Kind.NOTIFICATION_BUTTONS
            this is TwoStatePreference -> SettingRow.Kind.SWITCH
            fragment != null -> SettingRow.Kind.PAGE
            else -> SettingRow.Kind.OTHER
        }
        val value = (this as? ListPreference)?.entry?.toString().orEmpty()
        return SettingRow(
            id = id,
            kind = kind,
            title = title?.toString().orEmpty(),
            // some of them end with what is chosen
            text = summary?.toString().orEmpty().removeSuffix(value).trimEnd(' ', '—', '–', '-', ':'),
            value = value,
            on = (this as? TwoStatePreference)?.isChecked == true,
            enabled = isEnabled,
            icon = fragment?.let { ICONS[it.substringAfterLast('.')] }
        )
    }

    private companion object {
        /** Signs of the pages that can be opened from the first one. */
        val ICONS = mapOf(
            "VideoAudioSettingsFragment" to WindTunnelIcons.Film,
            "DownloadSettingsFragment" to WindTunnelIcons.Download,
            "AppearanceSettingsFragment" to WindTunnelIcons.Palette,
            "HistorySettingsFragment" to WindTunnelIcons.History,
            "ContentSettingsFragment" to WindTunnelIcons.Globe,
            "NotificationsSettingsFragment" to WindTunnelIcons.Bell,
            "UpdateSettingsFragment" to WindTunnelIcons.Update,
            "BackupRestoreSettingsFragment" to WindTunnelIcons.Backup,
            "DebugSettingsFragment" to WindTunnelIcons.Bug
        )
    }
}

/** Finds settings on all pages. */
interface SettingsSearch {
    fun find(words: String): List<PreferenceSearchItem>
    fun open(result: PreferenceSearchItem)
}

object SettingsPages {
    /** @param search null for all pages but the first one */
    @JvmStatic
    fun create(fragment: BasePreferenceFragment, page: SettingsPageState, search: SettingsSearch?): View = org.schabi.newpipe.windtunnel.ComposePages.create(fragment.requireContext()) {
        SettingsScreen(page, search) { fragment.requireActivity().onBackPressedDispatcher.onBackPressed() }
    }
}

@Composable
fun SettingsScreen(
    page: SettingsPageState,
    search: SettingsSearch?,
    typed: MutableState<TextFieldValue> = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) },
    onBack: () -> Unit
) {
    val list = rememberFlowListState()
    val scrolled by list.scrolled()
    var words by typed
    BackHandler(words.text.isNotEmpty()) { words = TextFieldValue() }
    val title = remember(page, search) { FlowBlock("title") { PageHeader(page.title, below = true, tools = 0, after = if (search == null) SWEEP else 8.dp) } }
    val field = remember(search) { if (search == null) null else FlowBlock("search") { SearchField(words) { words = it } } }
    val results = remember(words.text, search) { if (words.text.isBlank()) null else search?.find(words.text.trim()).orEmpty() }
    val blocks = remember(results, page.rows) {
        results?.mapIndexed { index, result -> FlowBlock("result $index ${result.key}") { Result(result) { search?.open(result) } } }
            ?: page.rows.map { row -> FlowBlock("row ${row.id}") { Setting(page, row) } }
    }
    val before = listOfNotNull(title, field)

    // the one that was searched for comes into view
    LaunchedEffect(page.wanted) {
        val key = page.wanted ?: return@LaunchedEffect
        val index = snapshotFlow { page.rows.indexOfFirst { page.preferenceOf(it)?.key == key } }.first { it >= 0 }
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > index + before.size }
        list.animateScrollToItem(index + before.size)
    }
    Box(Modifier.fillMaxSize().windTunnelPage().imePadding()) {
        FlowList(
            entries = emptyList(),
            list = list,
            before = before,
            after = blocks,
            center = if (results?.isEmpty() == true) NOTHING else null,
            footer = navigationBarHeight() + 24.dp,
            gap = SPARSE
        )
        TopShade(scrolled)
        PageBack(scrolled, onBack)
    }
}

private val NOTHING = FlowBlock("nothing") { PageMessage(stringResource(R.string.search_no_results)) }

@Composable
private fun Setting(page: SettingsPageState, row: SettingRow) {
    when (row.kind) {
        SettingRow.Kind.HEADING -> if (row.title.isNotEmpty()) StationHeading(row.title)

        SettingRow.Kind.NOTIFICATION_BUTTONS -> (page.preferenceOf(row) as? NotificationActionsPreference)?.Buttons()

        else -> Station(
            {
                when {
                    row.icon != null -> Sign(row.icon)
                    row.kind == SettingRow.Kind.SWITCH -> Bead(row.on)
                    else -> Bead()
                }
            },
            Modifier
                .glowsWhenFound(page, row)
                .then(if (row.kind == SettingRow.Kind.SWITCH) Modifier.semantics { toggleableState = ToggleableState(row.on) } else Modifier),
            onClick = { page.tap(row) },
            enabled = row.enabled,
            role = if (row.kind == SettingRow.Kind.SWITCH) Role.Switch else Role.Button
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(row.title, style = if (row.icon != null) WindTunnel.EpisodeTitle else WindTunnel.MenuItem)
                if (row.value.isNotEmpty()) Text(row.value, color = WindTunnel.Saffron, style = WindTunnel.Label)
                if (row.text.isNotEmpty()) Text(row.text, color = WindTunnel.Milk.copy(alpha = 0.66f), style = WindTunnel.Small)
            }
            when (row.kind) {
                SettingRow.Kind.SWITCH -> TunnelToggle(row.on)
                SettingRow.Kind.PAGE -> Icon(WindTunnelIcons.Next, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.6f))
                else -> Unit
            }
        }
    }
}

@Composable
private fun Modifier.glowsWhenFound(page: SettingsPageState, row: SettingRow): Modifier {
    val glow = remember(row.id) { Animatable(0f) }
    LaunchedEffect(page.wanted) {
        val key = page.wanted
        if (key != null && page.preferenceOf(row)?.key == key) {
            glow.snapTo(0.34f)
            glow.animateTo(0f, tween(2200, 700))
            page.wanted = null
        }
    }
    return drawBehind { if (glow.value > 0f) drawRoundRect(WindTunnel.Saffron, cornerRadius = CornerRadius(26.dp.toPx()), alpha = glow.value) }
}

@Composable
private fun SearchField(words: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.settings_search)
    Row(
        Modifier
            .padding(start = 17.dp, end = 84.dp, top = 6.dp, bottom = SWEEP)
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .partsTheFlow(corner = 30.dp, side = 4.dp, above = 5.dp, at = 57.4.dp)
            .heightIn(min = 54.dp)
            .background(WindTunnel.Deep.copy(alpha = 0.9f), RoundedCornerShape(27.dp))
            .border(1.dp, WindTunnel.Milk.copy(alpha = 0.35f), CircleShape)
            .padding(start = 18.dp, end = 8.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically
    ) {
        Icon(WindTunnelIcons.Search, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.75f))
        Box(Modifier.weight(1f), Alignment.CenterStart) {
            if (words.text.isEmpty()) Text(label, color = WindTunnel.Milk.copy(alpha = 0.5f), style = WindTunnel.MenuItem)
            BasicTextField(
                words,
                onChange,
                Modifier.fillMaxWidth().semantics { contentDescription = label },
                textStyle = WindTunnel.MenuItem.copy(color = WindTunnel.Milk),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                singleLine = true,
                cursorBrush = SolidColor(WindTunnel.Coral)
            )
        }
        if (words.text.isNotEmpty()) IconTap(WindTunnelIcons.Close, stringResource(R.string.clear), { onChange(TextFieldValue()) }, iconSize = 18.dp)
    }
}

/** A setting on another page. */
@Composable
private fun Result(result: PreferenceSearchItem, onClick: () -> Unit) = Station({ Bead() }, onClick = onClick) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        if (result.breadcrumbs.isNotEmpty()) Text(result.breadcrumbs, color = WindTunnel.Saffron, style = WindTunnel.Small)
        Text(result.title, style = WindTunnel.MenuItem)
        if (result.summary.isNotEmpty()) Text(result.summary, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 3, style = WindTunnel.Small)
    }
}
