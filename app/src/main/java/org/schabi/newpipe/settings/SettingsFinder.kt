package org.schabi.newpipe.settings

import org.schabi.newpipe.MainActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.settings.preferencesearch.PreferenceParser
import org.schabi.newpipe.settings.preferencesearch.PreferenceSearchConfiguration
import org.schabi.newpipe.settings.preferencesearch.PreferenceSearchItem
import org.schabi.newpipe.settings.preferencesearch.PreferenceSearcher
import org.schabi.newpipe.util.ReleaseVersionUtil

/** Looks through the settings of all pages that are known to [SettingsResourceRegistry]. */
internal class SettingsFinder(private val activity: SettingsActivity) : SettingsSearch {
    private val searcher: PreferenceSearcher by lazy {
        // some pages do not exist in every version of the app, so nothing on them must be found
        val registry = SettingsResourceRegistry.getInstance()
        if (!ReleaseVersionUtil.isReleaseApk) registry.getEntryByPreferencesResId(R.xml.update_settings).isSearchable = false
        if (MainActivity.DEBUG) registry.getEntryByPreferencesResId(R.xml.debug_settings).isSearchable = true

        val configuration = PreferenceSearchConfiguration()
        val parser = PreferenceParser(activity.applicationContext, configuration)
        PreferenceSearcher(configuration).also { searcher ->
            registry.allEntries.filter { it.isSearchable }.forEach { searcher.add(parser.parse(it.preferencesResId)) }
        }
    }

    override fun find(words: String): List<PreferenceSearchItem> = searcher.searchFor(words)

    override fun open(result: PreferenceSearchItem) = activity.openSearchResult(result)
}
