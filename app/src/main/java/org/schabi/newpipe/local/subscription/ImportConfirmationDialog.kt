package org.schabi.newpipe.local.subscription

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.res.stringResource
import androidx.core.os.BundleCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import org.schabi.newpipe.R
import org.schabi.newpipe.download.DownloadSheets
import org.schabi.newpipe.local.subscription.workers.SubscriptionImportInput
import org.schabi.newpipe.local.subscription.workers.SubscriptionImportWorker
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.Question
import org.schabi.newpipe.windtunnel.WindowSheet
import org.schabi.newpipe.windtunnel.sheetView

/** Asks before subscriptions are imported, as that can take a lot of data. */
class ImportConfirmationDialog : DialogFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = sheetView {
        val close = { requireDialog().cancel() }
        WindowSheet(close, stringResource(R.string.import_subscriptions_title)) {
            Question(stringResource(R.string.import_network_expensive_warning), listOf(Choice(stringResource(R.string.import_title), onPick = ::startImport)), stringResource(R.string.cancel), close)
        }
    }

    override fun onStart() {
        super.onStart()
        DownloadSheets.fillScreen(dialog)
    }

    private fun startImport() {
        val input = BundleCompat.getParcelable(requireArguments(), INPUT, SubscriptionImportInput::class.java) ?: return
        val request = OneTimeWorkRequest.Builder(SubscriptionImportWorker::class.java)
            .setInputData(input.toData())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(requireContext()).enqueueUniqueWork(SubscriptionImportWorker.WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    companion object {
        private const val INPUT = "input"

        @JvmStatic
        fun show(fragment: Fragment, input: SubscriptionImportInput) {
            val dialog = ImportConfirmationDialog()
            dialog.arguments = bundleOf(INPUT to input)
            dialog.show(fragment.parentFragmentManager, null)
        }
    }
}
