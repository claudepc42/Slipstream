package org.schabi.newpipe.settings.custom

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.AttributeSet
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.preference.Preference
import org.schabi.newpipe.App
import org.schabi.newpipe.R
import org.schabi.newpipe.player.notification.NotificationConstants
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.DrawableSign
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.StationText
import org.schabi.newpipe.windtunnel.TunnelDialogs
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel

/** What the buttons in the notification of the player do, and which of them are there when it is small. */
class NotificationActionsPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    /** What each of the five buttons does. */
    private var actions by mutableStateOf(NotificationConstants.SLOT_DEFAULTS.toList())

    /** The buttons that stay when the notification is small. */
    private var compact by mutableStateOf(NotificationConstants.SLOT_COMPACT_DEFAULTS.toList())
    private var isLoaded = false

    override fun onAttached() {
        super.onAttached()
        val prefs = sharedPreferences ?: return
        actions = NotificationConstants.SLOT_DEFAULTS.indices.map { prefs.getInt(context.getString(NotificationConstants.SLOT_PREF_KEYS[it]), NotificationConstants.SLOT_DEFAULTS[it]) }
        compact = NotificationConstants.getCompactSlotsFromPreferences(context, prefs).toList()
        isLoaded = true
    }

    override fun onDetached() {
        super.onDetached()
        saveChanges()
        // set package to this app's package to prevent the intent from being seen outside
        context.sendBroadcast(Intent(NotificationConstants.ACTION_RECREATE_NOTIFICATION).setPackage(App.PACKAGE_NAME))
    }

    private fun saveChanges() {
        if (!isLoaded) return
        sharedPreferences?.edit {
            NotificationConstants.SLOT_COMPACT_PREF_KEYS.forEachIndexed { index, key -> putInt(context.getString(key), compact.getOrElse(index) { -1 }) }
            NotificationConstants.SLOT_PREF_KEYS.forEachIndexed { index, key -> putInt(context.getString(key), actions[index]) }
        }
    }

    private fun toggleCompact(slot: Int) {
        when {
            slot in compact -> compact = compact - slot
            compact.size < 3 -> compact = compact + slot
            else -> Toast.makeText(context, R.string.notification_actions_at_most_three, Toast.LENGTH_SHORT).show()
        }
    }

    private fun choose(activity: Context, slot: Int) = TunnelDialogs.choose(
        activity,
        activity.getString(TITLES[slot]),
        null,
        NotificationConstants.ALL_ACTIONS.map { action ->
            Choice(NotificationConstants.getActionName(context, action), checked = action == actions[slot]) { actions = actions.toMutableList().also { it[slot] = action } }
        }
    )

    /** Belongs on a page where everything hangs on the lines, see [Station]. */
    @Composable
    internal fun Buttons() {
        // on newer versions the system decides about the first three, and about the small notification
        val isLimited = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val activity = LocalContext.current
        Column {
            StationText(stringResource(if (isLimited) R.string.notification_actions_summary_android13 else R.string.notification_actions_summary))
            for (slot in (if (isLimited) 3 else 0) until 5) {
                Station({ DrawableSign(NotificationConstants.ACTION_ICONS[actions[slot]]) }, onClick = { choose(activity, slot) }) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(TITLES[slot]), style = WindTunnel.MenuItem)
                        Text(NotificationConstants.getActionName(activity, actions[slot]), color = WindTunnel.Saffron, style = WindTunnel.Label)
                    }
                    if (!isLimited) TunnelToggle(slot in compact, Modifier.toggleable(slot in compact, role = Role.Checkbox) { toggleCompact(slot) })
                }
            }
        }
    }

    private companion object {
        val TITLES = listOf(
            R.string.notification_action_0_title,
            R.string.notification_action_1_title,
            R.string.notification_action_2_title,
            R.string.notification_action_3_title,
            R.string.notification_action_4_title
        )
    }
}
