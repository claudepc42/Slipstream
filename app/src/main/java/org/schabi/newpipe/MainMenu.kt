package org.schabi.newpipe

import android.app.Activity
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.windtunnel.Choice

/** What every main page offers behind its "more" button. */
object MainMenu {
    @JvmStatic
    fun choices(activity: Activity): List<Choice> = listOf(
        Choice(activity.getString(R.string.settings)) { NavigationHelper.openSettings(activity) },
        Choice(activity.getString(R.string.tab_about)) { NavigationHelper.openAbout(activity) }
    )

    /**
     * The buttons at the top of a page of the main window.
     *
     * @param onItsOwn false for a page in one of the tabs of the first page
     */
    @JvmStatic
    @JvmOverloads
    fun buttons(activity: Activity, onItsOwn: Boolean = true): SubPageEvents = object : SubPageEvents {
        override fun onBack() = goBack(activity)

        override fun canGoBack() = onItsOwn

        override fun menu() = choices(activity)
    }

    /** To the search results if there are any, else to the first page. */
    @JvmStatic
    fun goBack(activity: Activity) {
        (activity as? MainActivity)?.onHomeButtonPressed() ?: activity.finish()
    }
}
