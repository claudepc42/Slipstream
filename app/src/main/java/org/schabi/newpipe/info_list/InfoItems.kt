package org.schabi.newpipe.info_list

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.schabi.newpipe.extractor.InfoItem

/** The videos, channels, playlists or comments of an online list, as far as they have been loaded. */
@Stable
class InfoItems(
    /** Whether there are different things in it, so that each has to say what it is. */
    val isMixed: Boolean = true
) {
    /** Always a new list when something changes, so that the page notices. */
    var itemsList: List<InfoItem> by mutableStateOf(emptyList())
        private set

    /** Whether more is on its way. */
    var isFooterShown by mutableStateOf(false)
        private set

    var viewMode by mutableStateOf(ItemViewMode.LIST)

    /** Addresses of those that were not there the last time. */
    var fresh by mutableStateOf(emptySet<String>())

    /** An item the page should scroll to, or -1. */
    var target by mutableIntStateOf(-1)

    fun addInfoItemList(more: List<InfoItem>?) {
        if (!more.isNullOrEmpty()) itemsList = itemsList + more
    }

    fun clearStreamItemList() {
        itemsList = emptyList()
    }

    /** Puts back what was saved. */
    fun restore(saved: List<InfoItem>) {
        itemsList = saved.toList()
    }

    fun showFooter(show: Boolean) {
        isFooterShown = show
    }
}
