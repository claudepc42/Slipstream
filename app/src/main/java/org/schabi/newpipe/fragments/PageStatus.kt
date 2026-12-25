package org.schabi.newpipe.fragments

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorUtil
import org.schabi.newpipe.error.ReCaptchaActivity
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.util.text.withWebLinks
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageSpinner
import org.schabi.newpipe.windtunnel.TunnelDialogs
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rim

/** What a page shows instead of its content, or on the way there. [BaseStateFragment] keeps it up to date. */
@Stable
class PageStatus {
    /** Name of the page. */
    var title by mutableStateOf("")
    var loading by mutableStateOf(false)
    var empty by mutableStateOf(false)

    @get:StringRes
    var emptyMessage by mutableIntStateOf(R.string.empty_list_subtitle)

    /** What can be done about an empty page. */
    var emptyChoices by mutableStateOf(emptyList<Choice>())

    /** How far the page has got with loading, for those that take a while and can tell. */
    var progress by mutableStateOf<PageProgress?>(null)
    var error by mutableStateOf<PageError?>(null)

    /** What belongs into the middle of the page, if anything. */
    @Composable
    fun center(): FlowBlock? {
        val problem = error
        return when {
            problem != null -> androidx.compose.runtime.remember(problem) {
                FlowBlock("error") { PageMessage(stringResource(R.string.page_error_title), problem.message, problem.choices) }
            }

            // the block stays the same while the numbers in it change, as the lines around it depend on it
            loading && progress != null -> androidx.compose.runtime.remember(this) { FlowBlock("progress") { ProgressRing(progress ?: PageProgress()) } }

            loading -> LOADING

            empty -> androidx.compose.runtime.remember(emptyMessage, emptyChoices) { FlowBlock("empty") { PageMessage(stringResource(emptyMessage), choices = emptyChoices) } }

            else -> null
        }
    }

    private companion object {
        val LOADING = FlowBlock("loading") { PageSpinner() }
    }
}

/** @param words what is being done; for as long as [total] is not known */
@Immutable
data class PageProgress(val done: Int = 0, val total: Int = 0, val words: String = "")

/** A ring that closes as the page gets on with loading. */
@Composable
private fun ProgressRing(progress: PageProgress) {
    val closed by animateFloatAsState(if (progress.total > 0) progress.done.toFloat() / progress.total else 0f, tween(500), label = "progress")
    Column(Modifier.padding(14.dp).partsTheFlow(corner = 64.dp, side = 10.dp, above = 12.dp).width(176.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).rim(closed), Alignment.Center) {
            if (progress.total > 0) Text("${progress.done}/${progress.total}", style = WindTunnel.LabelStrong) else TunnelSpinner(size = 104.dp)
        }
        // always there, so that the lines need not move when the words come and go
        Text(progress.words, Modifier.height(40.dp), WindTunnel.Milk.copy(alpha = 0.8f), textAlign = TextAlign.Center, style = WindTunnel.Label)
    }
}

/** A problem in words, and what can be done about it. */
@Immutable
class PageError(val message: CharSequence, val choices: List<Choice> = emptyList()) {
    companion object {
        /** @param onRetry null if trying again makes no sense */
        @JvmStatic
        fun of(fragment: Fragment, error: ErrorInfo, onRetry: Runnable?): PageError {
            val context = fragment.requireContext()
            val retry = onRetry?.takeIf { error.isRetryable }?.let { Choice(context.getString(R.string.retry), WindTunnelIcons.Retry) { it.run() } }

            @Suppress("DEPRECATION")
            val solve = solve(context, error) { fragment.startActivityForResult(it, ReCaptchaActivity.RECAPTCHA_REQUEST) }
            return PageError(error.getMessage(context).withWebLinks(), listOfNotNull(solve, retry) + others(context, error))
        }

        /** For a window without a page: it asks what to do, and goes away unless that is to try again. */
        @JvmStatic
        fun ask(activity: Activity, error: ErrorInfo, onRetry: Runnable) {
            val leaving = (listOfNotNull(solve(activity, error, activity::startActivity)) + others(activity, error)).map { choice ->
                Choice(choice.label, choice.icon) {
                    choice.onPick()
                    activity.finish()
                }
            }
            val retry = Choice(activity.getString(R.string.retry), WindTunnelIcons.Retry) { onRetry.run() }.takeIf { error.isRetryable && error.recaptchaUrl == null }
            val choices = listOfNotNull(retry) + leaving
            val first = choices.firstOrNull() ?: Choice(activity.getString(R.string.ok)) { activity.finish() }
            TunnelDialogs.ask(activity, activity.getString(R.string.page_error_title), error.getMessage(activity).withWebLinks(), first.label, { first.onPick() }, choices.drop(1), activity::finish)
        }

        private fun solve(context: Context, error: ErrorInfo, start: (Intent) -> Unit) = error.recaptchaUrl?.let { challenge ->
            Choice(context.getString(R.string.recaptcha_solve), WindTunnelIcons.Check) {
                start(Intent(context, ReCaptchaActivity::class.java).putExtra(ReCaptchaActivity.RECAPTCHA_URL_EXTRA, challenge))
            }
        }

        private fun others(context: Context, error: ErrorInfo) = listOfNotNull(
            error.openInBrowserUrl?.let { url -> Choice(context.getString(R.string.open_in_browser), WindTunnelIcons.External) { ShareUtils.openUrlInBrowser(context, url) } },
            Choice(context.getString(R.string.page_error_report), WindTunnelIcons.Bug) { ErrorUtil.openActivity(context, error) }.takeIf { error.recaptchaUrl == null && error.isReportable }
        )
    }
}
