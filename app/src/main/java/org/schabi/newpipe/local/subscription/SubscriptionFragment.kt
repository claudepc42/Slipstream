package org.schabi.newpipe.local.subscription

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.lifecycle.ViewModelProvider
import io.reactivex.rxjava3.disposables.CompositeDisposable
import org.schabi.newpipe.MainMenu
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.database.feed.model.FeedGroupEntity.Companion.GROUP_ALL_ID
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.fragments.BaseStateFragment
import org.schabi.newpipe.info_list.ItemViewMode
import org.schabi.newpipe.local.subscription.SubscriptionViewModel.SubscriptionState
import org.schabi.newpipe.local.subscription.dialog.FeedGroupDialog
import org.schabi.newpipe.local.subscription.dialog.FeedGroupReorderDialog
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.SignIcons
import org.schabi.newpipe.windtunnel.TunnelDialogs
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** The subscribed channels, and the groups they have been put into. */
class SubscriptionFragment :
    BaseStateFragment<SubscriptionState>(),
    ChannelsPageEvents {
    private lateinit var viewModel: SubscriptionViewModel
    private lateinit var subscriptionManager: SubscriptionManager
    private lateinit var importExportHelper: SubscriptionsImportExportHelper
    private val disposables: CompositeDisposable = CompositeDisposable()
    private val page = ChannelsPageState()

    // /////////////////////////////////////////////////////////////////////////
    // Fragment LifeCycle
    // /////////////////////////////////////////////////////////////////////////

    override fun onAttach(context: Context) {
        super.onAttach(context)
        subscriptionManager = SubscriptionManager(requireContext())
        importExportHelper = SubscriptionsImportExportHelper(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = ChannelsPages.create(this, page, status, this)

    override fun initViews(rootView: View, savedInstanceState: Bundle?) {
        super.initViews(rootView, savedInstanceState)
        showLoading()

        viewModel = ViewModelProvider(this)[SubscriptionViewModel::class.java]
        viewModel.stateLiveData.observe(viewLifecycleOwner) { it?.let(this::handleResult) }
        viewModel.feedGroupsLiveData.observe(viewLifecycleOwner) {
            it?.let { (groups, listViewMode) ->
                page.groups = groups
                page.hasGroupsInLine = listViewMode
            }
        }
    }

    override fun onResume() {
        super.onResume()
        setTitle(getString(R.string.tab_subscriptions))
        page.channels.viewMode = if (SubscriptionViewModel.shouldUseGridForSubscription(requireContext())) ItemViewMode.GRID else ItemViewMode.LIST
    }

    override fun onDestroy() {
        super.onDestroy()
        disposables.dispose()
    }

    // ////////////////////////////////////////////////////////////////////////
    // Menu
    // ////////////////////////////////////////////////////////////////////////

    override fun canGoBack() = !useAsFrontPage

    override fun onBack() = MainMenu.goBack(requireActivity())

    override fun menu(): List<Choice> = listOf(
        Choice(getString(R.string.import_subscriptions_title), onPick = ::chooseImport),
        Choice(getString(R.string.export_subscriptions_title)) { importExportHelper.onExportSelected() }
    ) + MainMenu.choices(requireActivity())

    private fun chooseImport() {
        val services = ServiceList.all()
            .filter { it.subscriptionExtractor?.supportedSources?.isNotEmpty() == true }
            .map { service ->
                Choice(service.serviceInfo.name, SignIcons.of(ServiceHelper.getIcon(service.serviceId))) {
                    NavigationHelper.openSubscriptionsImportFragment(fm, service.serviceId)
                }
            }
        val previous = Choice(getString(R.string.previous_export), WindTunnelIcons.Backup) { importExportHelper.onImportPreviousSelected() }
        TunnelDialogs.choose(requireContext(), getString(R.string.import_from), null, listOf(previous) + services)
    }

    // ////////////////////////////////////////////////////////////////////////
    // Groups
    // ////////////////////////////////////////////////////////////////////////

    override fun onGroupPicked(group: FeedGroupEntity?) = NavigationHelper.openFeedFragment(fm, group?.uid ?: GROUP_ALL_ID, group?.name ?: getString(R.string.all))

    override fun onGroupHeld(group: FeedGroupEntity) = FeedGroupDialog.newInstance(group.uid).show(fm, null)

    override fun onNewGroup() = FeedGroupDialog.newInstance().show(fm, null)

    override fun onSortGroups() = FeedGroupReorderDialog().show(parentFragmentManager, null)

    override fun onArrangeGroups() = viewModel.setListViewMode(!viewModel.getListViewMode())

    // ////////////////////////////////////////////////////////////////////////
    // Channels
    // ////////////////////////////////////////////////////////////////////////

    override fun onPicked(item: InfoItem) = NavigationHelper.openChannelFragment(fm, item.serviceId, item.url, item.name)

    override fun onHeld(item: InfoItem) = TunnelDialogs.choose(
        requireContext(),
        item.name,
        null,
        listOf(
            Choice(getString(R.string.share), WindTunnelIcons.Share) { ShareUtils.shareText(requireContext(), item.name, item.url, item.thumbnails) },
            Choice(getString(R.string.open_in_browser), WindTunnelIcons.External) { ShareUtils.openUrlInBrowser(requireContext(), item.url) },
            Choice(getString(R.string.unsubscribe), WindTunnelIcons.Delete) { deleteChannel(item as ChannelInfoItem) }
        )
    )

    override fun onEndReached() = Unit

    private fun deleteChannel(selectedItem: ChannelInfoItem) {
        disposables.add(
            subscriptionManager.deleteSubscription(selectedItem.serviceId, selectedItem.url).subscribe {
                Toast.makeText(requireContext(), getString(R.string.channel_unsubscribed), Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ////////////////////////////////////////////////////////////////////////
    // Loading; the view model does all of it
    // ////////////////////////////////////////////////////////////////////////

    override fun doInitialLoadLogic() = Unit
    override fun startLoading(forceLoad: Boolean) = Unit

    override fun handleResult(result: SubscriptionState) {
        super.handleResult(result)

        when (result) {
            is SubscriptionState.LoadedState -> {
                page.channels.restore(result.subscriptions)
                if (result.subscriptions.isEmpty()) {
                    setEmptyStateMessage(R.string.no_channel_subscribed_yet)
                    status.emptyChoices = listOf(Choice(getString(R.string.import_subscriptions_title), WindTunnelIcons.Download, onPick = ::chooseImport))
                    showEmptyState()
                }
            }

            is SubscriptionState.ErrorState -> {
                result.error?.let {
                    showError(ErrorInfo(result.error, UserAction.SOMETHING_ELSE, "Subscriptions"))
                }
            }
        }
    }

    companion object {
        val JSON_MIME_TYPE = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension("json") ?: "application/octet-stream"
    }
}
