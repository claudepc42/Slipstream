/*
 * SPDX-FileCopyrightText: 2023-2026 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.util

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.fragments.list.playlist.PlaylistControlViewHolder
import org.schabi.newpipe.player.PlayerType
import org.schabi.newpipe.windtunnel.PlayEvents

/**
 * Utility class for play buttons and their respective click listeners.
 */
object PlayButtonHelper {
    /**
     * @param activity where the player and messages are shown
     * @param source has the videos to play
     * @return what the round buttons above a list of videos do
     */
    @JvmStatic
    fun playEvents(activity: AppCompatActivity, source: PlaylistControlViewHolder): PlayEvents = object : PlayEvents {
        override fun playAll() {
            NavigationHelper.playOnMainPlayer(activity, source.playQueue)
            showHoldToAppendToastIfNeeded(activity)
        }

        override fun playInBackground() {
            NavigationHelper.playOnBackgroundPlayer(activity, source.playQueue, false)
            showHoldToAppendToastIfNeeded(activity)
        }

        override fun playInPopup() {
            NavigationHelper.playOnPopupPlayer(activity, source.playQueue, false)
            showHoldToAppendToastIfNeeded(activity)
        }

        override fun addToPlayer() = NavigationHelper.enqueueOnPlayer(activity, source.playQueue, PlayerType.MAIN)

        override fun addToBackground() = NavigationHelper.enqueueOnPlayer(activity, source.playQueue, PlayerType.AUDIO)

        override fun addToPopup() = NavigationHelper.enqueueOnPlayer(activity, source.playQueue, PlayerType.POPUP)
    }

    /**
     * Show the "hold to append" toast if the corresponding preference is enabled.
     *
     * @param context The context to show the toast.
     */
    private fun showHoldToAppendToastIfNeeded(context: Context) {
        if (shouldShowHoldToAppendTip(context)) {
            Toast.makeText(context, R.string.hold_to_append, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Check if the "hold to append" toast should be shown.
     *
     *
     *
     * The tip is shown if the corresponding preference is enabled.
     * This is the default behaviour.
     *
     *
     * @param context The context to get the preference.
     * @return `true` if the tip should be shown, `false` otherwise.
     */
    @JvmStatic
    fun shouldShowHoldToAppendTip(context: Context): Boolean {
        return PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(context.getString(R.string.show_hold_to_append_key), true)
    }
}
