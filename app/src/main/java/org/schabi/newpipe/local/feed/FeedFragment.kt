/*
 * Copyright 2019 Mauricio Colli <mauriciocolli@outlook.com>
 * FeedFragment.kt is part of NewPipe
 *
 * License: GPL-3.0+
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.schabi.newpipe.local.feed

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.time.OffsetDateTime
import org.schabi.newpipe.MainMenu
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.database.stream.StreamWithState
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorUtil
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.utils.Utils.isNullOrEmpty
import org.schabi.newpipe.fragments.BaseStateFragment
import org.schabi.newpipe.fragments.PageProgress
import org.schabi.newpipe.info_list.dialog.InfoItemDialog
import org.schabi.newpipe.local.feed.service.FeedLoadService
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ThemeHelper.getItemViewMode
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.TunnelDialogs

/** The newest videos of all subscribed channels, or of one group of them. */
class FeedFragment :
    BaseStateFragment<FeedState>(),
    FeedPageEvents {
    private val disposables = CompositeDisposable()

    private lateinit var viewModel: FeedViewModel
    private val page = FeedPageState()

    /** What the page shows, as it was taken from the database. */
    private var streams = emptyList<StreamWithState>()
    private var shownAt = 0L

    private var groupId = FeedGroupEntity.GROUP_ALL_ID
    private var oldestSubscriptionUpdate: OffsetDateTime? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        groupId = arguments?.getLong(KEY_GROUP_ID, FeedGroupEntity.GROUP_ALL_ID)
            ?: FeedGroupEntity.GROUP_ALL_ID
        page.group = arguments?.getString(KEY_GROUP_NAME) ?: ""
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = FeedPages.create(this, page, status, this)

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)

        val factory = FeedViewModel.getFactory(requireContext(), groupId)
        viewModel = ViewModelProvider(this, factory)[FeedViewModel::class.java]
        viewModel.stateLiveData.observe(viewLifecycleOwner) { it?.let(::handleResult) }
    }

    override fun onResume() {
        super.onResume()
        setTitle(getString(R.string.fragment_feed_title))
        page.videos.viewMode = getItemViewMode(requireContext())
        // the times in the list are relative to now
        if (SystemClock.elapsedRealtime() - shownAt > TIMES_LAST) showStreams()
        updateRefreshViewState()
    }

    override fun onDestroy() {
        disposables.dispose()
        super.onDestroy()
    }

    // /////////////////////////////////////////////////////////////////////////
    // Menu
    // /////////////////////////////////////////////////////////////////////////

    override fun canGoBack() = !useAsFrontPage

    override fun onBack() = MainMenu.goBack(requireActivity())

    override fun menu(): List<Choice> = listOf(
        Choice(getString(R.string.feed_show_hide_streams), onPick = ::showStreamVisibilityDialog),
        Choice(getString(R.string.fast_mode), onPick = ::showFastModeDialog)
    ) + MainMenu.choices(requireActivity())

    private fun showFastModeDialog() {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val usingDedicatedMethod = sharedPreferences
            .getBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), false)
        val enableDisableButtonText = when {
            usingDedicatedMethod -> R.string.feed_use_dedicated_fetch_method_disable_button
            else -> R.string.feed_use_dedicated_fetch_method_enable_button
        }

        TunnelDialogs.ask(requireContext(), getString(R.string.fast_mode), getString(R.string.feed_use_dedicated_fetch_method_help_text), getString(enableDisableButtonText), {
            sharedPreferences.edit {
                putBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), !usingDedicatedMethod)
            }
        })
    }

    private fun showStreamVisibilityDialog() {
        val names = listOf(
            getString(R.string.feed_show_watched),
            getString(R.string.feed_show_partially_watched),
            getString(R.string.feed_show_upcoming)
        )

        val chosen = booleanArrayOf(
            viewModel.getShowPlayedItemsFromPreferences(),
            viewModel.getShowPartiallyPlayedItemsFromPreferences(),
            viewModel.getShowFutureItemsFromPreferences()
        )

        TunnelDialogs.chooseSeveral(requireContext(), getString(R.string.feed_hide_streams_title), names, chosen, getString(R.string.ok)) { on ->
            viewModel.setSaveShowPlayedItems(on[0])
            viewModel.setSaveShowPartiallyPlayedItems(on[1])
            viewModel.setSaveShowFutureItems(on[2])
        }
    }

    // /////////////////////////////////////////////////////////////////////////
    // What the page asks for
    // /////////////////////////////////////////////////////////////////////////

    override fun onRefresh() = reloadContent()

    override fun onPicked(item: InfoItem) = NavigationHelper.openVideoDetailFragment(requireContext(), fm, item.serviceId, item.url, item.name, null, false)

    override fun onHeld(item: InfoItem) = InfoItemDialog.Builder(requireActivity(), requireContext(), this, item as StreamInfoItem).create().show()

    override fun onEndReached() = Unit

    // //////////////////////////////////////////////////////////////////////////
    // Handling
    // //////////////////////////////////////////////////////////////////////////

    override fun handleResult(result: FeedState) {
        when (result) {
            is FeedState.ProgressState -> handleProgressState(result)
            is FeedState.LoadedState -> handleLoadedState(result)
            is FeedState.ErrorState -> if (handleErrorState(result)) return
        }

        updateRefreshViewState()
    }

    private fun handleProgressState(progressState: FeedState.ProgressState) {
        status.progress = PageProgress(
            progressState.currentProgress.coerceAtLeast(0),
            progressState.maxProgress.coerceAtLeast(0),
            if (progressState.progressMessage > 0) getString(progressState.progressMessage) else getString(R.string.feed_notification_loading)
        )
        showLoading()
    }

    private fun showStreams() {
        page.videos.restore(streams.map { it.stream.toStreamInfoItem() })
        shownAt = SystemClock.elapsedRealtime()
    }

    private fun handleLoadedState(loadedState: FeedState.LoadedState) {
        streams = loadedState.items
        showStreams()
        oldestSubscriptionUpdate?.let(::markNewItemsAfter)

        page.notLoaded = if (loadedState.notLoadedCount > 0) {
            // not all languages have a format for long numbers there
            getString(R.string.feed_subscription_not_loaded_count, loadedState.notLoadedCount.toInt())
        } else {
            ""
        }

        if (oldestSubscriptionUpdate != loadedState.oldestUpdate ||
            (oldestSubscriptionUpdate == null && loadedState.oldestUpdate == null)
        ) {
            // ignore errors if they have already been handled for the current update
            handleItemsErrors(loadedState.itemsErrors)
        }
        oldestSubscriptionUpdate = loadedState.oldestUpdate

        if (loadedState.items.isEmpty()) {
            showEmptyState()
        } else {
            hideLoading()
        }
    }

    private fun handleErrorState(errorState: FeedState.ErrorState): Boolean {
        return if (errorState.error == null) {
            hideLoading()
            false
        } else {
            showError(ErrorInfo(errorState.error, UserAction.REQUESTED_FEED, "Loading feed"))
            true
        }
    }

    private fun handleItemsErrors(errors: List<Throwable>) {
        errors.forEachIndexed { i, t ->
            if (t is FeedLoadService.RequestException &&
                t.cause is ContentNotAvailableException
            ) {
                disposables.add(
                    Single.fromCallable {
                        NewPipeDatabase.getInstance(requireContext()).subscriptionDAO()
                            .getSubscription(t.subscriptionId)
                    }
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(
                            { subscriptionEntity ->
                                handleFeedNotAvailable(
                                    subscriptionEntity,
                                    t.cause,
                                    errors.subList(i + 1, errors.size)
                                )
                            },
                            { throwable -> Log.e(TAG, "Unable to process", throwable) }
                        )
                )
                // this will be called on the remaining errors by handleFeedNotAvailable()
                return@handleItemsErrors
            }
        }

        if (errors.isNotEmpty()) {
            // if no error was a ContentNotAvailableException, show a general error snackbar
            ErrorUtil.showSnackbar(this, ErrorInfo(errors, UserAction.REQUESTED_FEED, ""))
        }
    }

    private fun handleFeedNotAvailable(
        subscriptionEntity: SubscriptionEntity,
        cause: Throwable?,
        nextItemsErrors: List<Throwable>
    ) {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val isFastFeedModeEnabled = sharedPreferences.getBoolean(
            getString(R.string.feed_use_dedicated_fetch_method_key),
            false
        )

        val others = ArrayList<Choice>()
        var message = getString(R.string.feed_load_error_account_info, subscriptionEntity.name)
        if (cause is AccountTerminatedException) {
            message += "\n" + getString(R.string.feed_load_error_terminated)
        } else if (cause is ContentNotAvailableException) {
            if (isFastFeedModeEnabled) {
                message += "\n" + getString(R.string.feed_load_error_fast_unknown)
                others += Choice(getString(R.string.feed_use_dedicated_fetch_method_disable_button)) {
                    sharedPreferences.edit {
                        putBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), false)
                    }
                }
            } else if (!isNullOrEmpty(cause.message)) {
                message += "\n" + cause.message
            }
        }
        TunnelDialogs.ask(requireContext(), getString(R.string.feed_load_error), message, getString(R.string.unsubscribe), {
            SubscriptionManager(requireContext())
                .deleteSubscription(subscriptionEntity.serviceId, subscriptionEntity.url!!)
                .subscribe()
            handleItemsErrors(nextItemsErrors)
        }, others)
    }

    private fun updateRefreshViewState() {
        page.updated = getString(
            R.string.feed_oldest_subscription_update,
            oldestSubscriptionUpdate?.let { Localization.relativeTime(it) } ?: "—"
        )
    }

    /**
     * Marks all items that are after the specified time
     */
    private fun markNewItemsAfter(updateTime: OffsetDateTime) {
        // the newest are always on top; those without a date may be new as well
        val fresh = streams.map { it.stream }.takeWhile { it.uploadDate?.isAfter(updateTime) != false }
        page.videos.fresh = fresh.mapTo(HashSet()) { it.url }
        if (fresh.isNotEmpty()) page.hasNews = true
    }

    // /////////////////////////////////////////////////////////////////////////
    // Load Service Handling
    // /////////////////////////////////////////////////////////////////////////

    override fun doInitialLoadLogic() {}

    override fun reloadContent() {
        page.hasNews = false

        getActivity()?.startService(
            Intent(requireContext(), FeedLoadService::class.java).apply {
                putExtra(FeedLoadService.EXTRA_GROUP_ID, groupId)
            }
        )
    }

    companion object {
        const val KEY_GROUP_ID = "ARG_GROUP_ID"
        const val KEY_GROUP_NAME = "ARG_GROUP_NAME"

        /** After this many milliseconds "a minute ago" is not true any more. */
        private const val TIMES_LAST = 60_000L

        @JvmStatic
        fun newInstance(groupId: Long = FeedGroupEntity.GROUP_ALL_ID, groupName: String? = null): FeedFragment {
            val feedFragment = FeedFragment()
            feedFragment.arguments = bundleOf(KEY_GROUP_ID to groupId, KEY_GROUP_NAME to groupName)
            return feedFragment
        }
    }
}
