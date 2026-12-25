package org.schabi.newpipe.local.subscription.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.download.DownloadSheets
import org.schabi.newpipe.local.subscription.dialog.FeedGroupDialogViewModel.DialogEvent.ProcessingEvent
import org.schabi.newpipe.local.subscription.dialog.FeedGroupDialogViewModel.DialogEvent.SuccessEvent
import org.schabi.newpipe.windtunnel.sheetView

/** For putting a new group of channels together, or changing one. */
class FeedGroupDialog :
    DialogFragment(),
    FeedGroupSheetEvents {
    private lateinit var viewModel: FeedGroupDialogViewModel
    private lateinit var page: FeedGroupSheetState
    private var groupId: Long = NO_GROUP_SELECTED
    private var groupSortOrder: Long = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme)
        groupId = arguments?.getLong(KEY_GROUP_ID, NO_GROUP_SELECTED) ?: NO_GROUP_SELECTED
        page = FeedGroupSheetState(groupId == NO_GROUP_SELECTED)
        savedInstanceState?.getBundle(KEY_PAGE)?.let(page::restore)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = sheetView { FeedGroupSheet(page, this) }

    override fun onStart() {
        super.onStart()
        DownloadSheets.fillScreen(dialog)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(KEY_PAGE, Bundle().also(page::save))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val factory = FeedGroupDialogViewModel.getFactory(requireContext(), groupId, page.query.text, page.onlyUngrouped)
        viewModel = ViewModelProvider(this, factory)[FeedGroupDialogViewModel::class.java]

        viewModel.groupLiveData.observe(viewLifecycleOwner, ::showGroup)
        viewModel.subscriptionsLiveData.observe(viewLifecycleOwner) { (channels, inGroup) ->
            page.channels = channels
            page.suggest(inGroup)
        }
        viewModel.dialogEventLiveData.observe(viewLifecycleOwner) {
            when (it) {
                ProcessingEvent -> {
                    page.isBusy = true
                    isCancelable = false
                }

                SuccessEvent -> dismiss()
            }
        }
    }

    private fun showGroup(group: FeedGroupEntity) {
        groupSortOrder = group.sortOrder
        page.oldIcon = group.icon
        if (page.name.text.isBlank()) page.name = TextFieldValue(group.name, TextRange(group.name.length))
    }

    override fun onSave() {
        val name = page.name.text.trim()
        val icon = page.icon ?: page.oldIcon
        when {
            name.isBlank() -> page.isNameMissing = true
            page.chosen.isEmpty() -> Toast.makeText(requireContext(), getString(R.string.feed_group_dialog_empty_selection), Toast.LENGTH_SHORT).show()
            page.isNew -> viewModel.createGroup(name, icon, page.chosen)
            else -> viewModel.updateGroup(name, icon, page.chosen, groupSortOrder)
        }
    }

    override fun onDelete() = viewModel.deleteGroup()

    override fun onFilter() {
        viewModel.filterSubscriptionsBy(page.query.text)
        viewModel.toggleShowOnlyUngrouped(page.onlyUngrouped)
    }

    override fun onCancel() = requireDialog().cancel()

    companion object {
        private const val KEY_GROUP_ID = "KEY_GROUP_ID"
        private const val KEY_PAGE = "page"
        private const val NO_GROUP_SELECTED = -1L

        fun newInstance(groupId: Long = NO_GROUP_SELECTED): FeedGroupDialog {
            val dialog = FeedGroupDialog()
            dialog.arguments = bundleOf(KEY_GROUP_ID to groupId)
            return dialog
        }
    }
}
