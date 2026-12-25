package org.schabi.newpipe.local.subscription.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.download.DownloadSheets
import org.schabi.newpipe.local.subscription.dialog.FeedGroupReorderDialogViewModel.DialogEvent.ProcessingEvent
import org.schabi.newpipe.local.subscription.dialog.FeedGroupReorderDialogViewModel.DialogEvent.SuccessEvent
import org.schabi.newpipe.windtunnel.SortItem
import org.schabi.newpipe.windtunnel.SortedList
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.WindowSheet
import org.schabi.newpipe.windtunnel.sheetView

/** For putting the groups of channels into another order. */
class FeedGroupReorderDialog : DialogFragment() {
    private lateinit var viewModel: FeedGroupReorderDialogViewModel
    private var groups by mutableStateOf(emptyList<FeedGroupEntity>())
    private var isBusy by mutableStateOf(false)

    /** From before the phone was turned. */
    private var savedOrder: LongArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme)
        savedOrder = savedInstanceState?.getLongArray(KEY_ORDER)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = sheetView {
        GroupOrderSheet(
            groups,
            isBusy,
            { from, to -> groups = groups.toMutableList().apply { add(to, removeAt(from)) } },
            { viewModel.updateOrder(groups.map { it.uid }) },
            { requireDialog().cancel() }
        )
    }

    override fun onStart() {
        super.onStart()
        DownloadSheets.fillScreen(dialog)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel = ViewModelProvider(this)[FeedGroupReorderDialogViewModel::class.java]
        viewModel.groupsLiveData.observe(viewLifecycleOwner) { list ->
            val order = savedOrder
            groups = if (order == null) list else list.sortedBy { order.indexOf(it.uid) }
        }
        viewModel.dialogEventLiveData.observe(viewLifecycleOwner) {
            when (it) {
                ProcessingEvent -> {
                    isBusy = true
                    isCancelable = false
                }

                SuccessEvent -> dismiss()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (groups.isNotEmpty()) outState.putLongArray(KEY_ORDER, groups.map { it.uid }.toLongArray())
    }

    private companion object {
        const val KEY_ORDER = "order"
    }
}

@Composable
fun GroupOrderSheet(groups: List<FeedGroupEntity>, isBusy: Boolean, onMove: (from: Int, to: Int) -> Unit, onSave: () -> Unit, onCancel: () -> Unit) = WindowSheet({ if (!isBusy) onCancel() }, stringResource(R.string.feed_groups_header_title), scrolls = false) {
    SortedList(
        groups.map { SortItem(it.uid, it.name, sign = it.icon.drawableResource) },
        PaddingValues(bottom = 20.dp),
        onMove,
        Modifier.weight(1f, fill = false)
    )
    TunnelButton(stringResource(R.string.ok), onSave, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), enabled = !isBusy)
}
