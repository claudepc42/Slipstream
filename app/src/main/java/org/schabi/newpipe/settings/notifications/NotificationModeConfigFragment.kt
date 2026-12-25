package org.schabi.newpipe.settings.notifications

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.windtunnel.ComposePages

/**
 * [NotificationModeConfigFragment] is a settings fragment
 * which allows changing the [NotificationMode] of all subscribed channels.
 * The [NotificationMode] can either be changed one by one or toggled for all channels.
 */
class NotificationModeConfigFragment : Fragment() {
    private val disposables = CompositeDisposable()
    private var loader: Disposable? = null
    private val page = NotifyingChannelsState()
    private lateinit var subscriptionManager: SubscriptionManager

    override fun onAttach(context: Context) {
        super.onAttach(context)
        subscriptionManager = SubscriptionManager(context)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = ComposePages.create(requireContext()) {
        NotifyingChannelsScreen(page, { channel, notifies -> updateNotificationMode(channel, notifies) }, ::toggleAll) { requireActivity().onBackPressedDispatcher.onBackPressed() }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().setTitle(R.string.channels)
        loader?.dispose()
        loader = subscriptionManager.subscriptions()
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { subscriptions ->
                page.channels = subscriptions.map {
                    NotifyingChannel(
                        it.serviceId,
                        it.url.orEmpty(),
                        it.name.orEmpty(),
                        InfoEntries.pictures(ImageStrategy.dbUrlToImageList(it.avatarUrl)),
                        it.notificationMode != NotificationMode.DISABLED
                    )
                }
            }
    }

    override fun onDestroyView() {
        loader?.dispose()
        loader = null
        super.onDestroyView()
    }

    override fun onDestroy() {
        disposables.dispose()
        super.onDestroy()
    }

    private fun toggleAll() {
        val channels = page.channels.orEmpty()
        val first = channels.firstOrNull() ?: return
        channels.forEach { updateNotificationMode(it, !first.notifies) }
    }

    private fun updateNotificationMode(channel: NotifyingChannel, notifies: Boolean) {
        disposables.add(
            subscriptionManager.updateNotificationMode(channel.serviceId, channel.url, if (notifies) NotificationMode.ENABLED else NotificationMode.DISABLED)
                .subscribeOn(Schedulers.io())
                .subscribe()
        )
    }
}
