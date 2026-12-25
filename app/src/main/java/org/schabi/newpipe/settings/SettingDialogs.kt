package org.schabi.newpipe.settings

import android.content.Context
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.TunnelDialogs

/** Asks for the value of a setting. The preference decides whether it accepts the answer, and keeps it. */
internal object SettingDialogs {
    /** @return whether there is a dialog for this kind of preference */
    @JvmStatic
    fun show(context: Context, preference: Preference): Boolean {
        val title = preference.title?.toString().orEmpty()
        when (preference) {
            is ListPreference -> {
                val values = preference.entryValues ?: return false
                val choices = preference.entries.mapIndexed { index, name ->
                    val value = values[index].toString()
                    Choice(name.toString(), checked = value == preference.value) { if (preference.callChangeListener(value)) preference.value = value }
                }
                TunnelDialogs.choose(context, title, null, choices)
            }

            is MultiSelectListPreference -> {
                val values = preference.entryValues.map { it.toString() }
                val names = preference.entries.map { it.toString() }
                val chosen = BooleanArray(values.size) { values[it] in preference.values }
                TunnelDialogs.chooseSeveral(context, title, names, chosen, context.getString(R.string.ok)) { on ->
                    val now = values.filterIndexed { index, _ -> on[index] }.toSet()
                    if (preference.callChangeListener(now)) preference.values = now
                }
            }

            is EditTextPreference -> TunnelDialogs.enterText(context, title, title, preference.text.orEmpty(), context.getString(R.string.ok), {
                if (preference.callChangeListener(it)) preference.text = it
            })

            else -> return false
        }
        return true
    }
}
