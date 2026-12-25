package org.schabi.newpipe.fragments.list.comments

import android.content.Context
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.parseAsHtml
import androidx.fragment.app.Fragment
import io.reactivex.rxjava3.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.info_list.InfoItems
import org.schabi.newpipe.info_list.InfoListEvents
import org.schabi.newpipe.info_list.SmallPicture
import org.schabi.newpipe.info_list.SubPage
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.util.text.TextLinkifier
import org.schabi.newpipe.windtunnel.CLEAR
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.LEFT_OF_SIGNS
import org.schabi.newpipe.windtunnel.LEFT_ONLY
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.ROUND
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.STATION_WORDS
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.surroundingTabs
import org.schabi.newpipe.windtunnel.windTunnelPage

interface CommentEvents : InfoListEvents {
    fun onAuthor(comment: CommentsInfoItem)
    fun onReplies(comment: CommentsInfoItem)
}

/** The current gathers on the left and runs past the pictures of the people; their words are on the right. */
object CommentPages {
    /** All comments, in a tab below the video. */
    @JvmStatic
    fun comments(fragment: Fragment, items: InfoItems, status: PageStatus, events: CommentEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list)
        Box(Modifier.fillMaxSize().windTunnelPage().nestedScroll(rememberNestedScrollInteropConnection())) {
            CommentList(items, status, events, list, tabs?.blocks.orEmpty(), PageRoom.footer())
        }
    }

    /** The answers to one [comment], as a page of its own. */
    @JvmStatic
    fun replies(fragment: Fragment, comment: CommentsInfoItem, items: InfoItems, status: PageStatus, events: CommentEvents, buttons: SubPageEvents): View = ComposePages.create(fragment.requireContext()) {
        RepliesScreen(comment, items, status, events, buttons)
    }
}

@Composable
fun RepliesScreen(comment: CommentsInfoItem, items: InfoItems, status: PageStatus, events: CommentEvents, buttons: SubPageEvents) {
    val list = rememberFlowListState()
    val scrolled by list.scrolled()
    val context = LocalContext.current
    val before = remember(comment) {
        listOf(
            FlowBlock("title") { PageHeader(Localization.replyCount(context, comment.replyCount), below = true, tools = 0, after = SWEEP) },
            FlowBlock("comment") { Comment(comment, events, whole = true) }
        )
    }
    SubPage(scrolled, buttons) { CommentList(items, status, events, list, before, PageRoom.footer()) }
}

@Composable
fun CommentList(items: InfoItems, status: PageStatus, events: CommentEvents, list: LazyListState, before: List<FlowBlock>, footer: Dp) {
    val comments = if (status.loading || status.error != null) emptyList() else items.itemsList
    val blocks = remember(comments, events) {
        val seen = HashMap<String, Int>()
        comments.filterIsInstance<CommentsInfoItem>().map { comment ->
            val id = comment.commentId.orEmpty()
            val count = seen.merge(id, 1, Int::plus) ?: 1
            FlowBlock("comment $id#$count") { Comment(comment, events) }
        }
    }
    LaunchedEffect(items.target, blocks.size) {
        if (items.target in blocks.indices) {
            list.animateScrollToItem(before.size + items.target)
            items.target = -1
        }
    }
    FlowList(
        entries = emptyList(),
        list = list,
        before = before,
        after = if (items.isFooterShown && blocks.isNotEmpty()) blocks + MORE else blocks,
        center = status.center(),
        footer = footer,
        gap = SPARSE,
        onEnd = events::onEndReached
    )
}

private val MORE = FlowBlock("more") {
    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) { TunnelSpinner(Modifier.partsTheFlow(ROUND, 8.dp, 8.dp), 36.dp, 2.5.dp) }
}

/** @param whole shows all of the text at once, and no way to the answers */
@Composable
private fun Comment(comment: CommentsInfoItem, events: CommentEvents, whole: Boolean = false) {
    val context = LocalContext.current
    val text = rememberCommentText(comment)
    var open by rememberSaveable { mutableStateOf(whole) }
    var isLong by remember(text) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp)) {
        Box(Modifier.size(width = 52.dp, height = 56.dp), Alignment.Center) {
            val pictures = remember(comment) { InfoEntries.pictures(comment.uploaderAvatars) }
            SmallPicture(
                pictures,
                Modifier.partsTheFlow(ROUND, 3.dp, 3.dp, share = LEFT_OF_SIGNS).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.show_channel_details), role = Role.Button) { events.onAuthor(comment) },
                36.dp
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = STATION_WORDS - CLEAR - 64.dp)
                .partsTheFlow(corner = 18.dp, side = 0.dp, above = 9.dp, at = LEFT_ONLY)
                .combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onLongClickLabel = stringResource(android.R.string.copy),
                    onLongClick = { ShareUtils.copyToClipboard(context, text.toString()) }
                ) { if (isLong || open) open = !open }
                .padding(start = CLEAR, end = 17.dp, top = 9.dp, bottom = 9.dp),
            Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (comment.isPinned) Icon(WindTunnelIcons.Pin, stringResource(R.string.detail_pinned_comment_view_description), Modifier.size(15.dp), WindTunnel.Saffron)
                Text(
                    remember(comment) {
                        listOf(
                            Localization.localizeUserName(comment.uploaderName.orEmpty()),
                            Localization.relativeTimeOrTextual(context, comment.uploadDate, comment.textualUploadDate).orEmpty()
                        ).filter { it.isNotEmpty() }.joinToString(", ")
                    },
                    color = WindTunnel.Milk.copy(alpha = 0.66f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = WindTunnel.Small
                )
            }
            LinkedText(text, maxLines = if (open) Int.MAX_VALUE else 3, onTextLayout = { if (!open) isLong = it.hasVisualOverflow })
            if (isLong && !open) Text(stringResource(R.string.show_more), color = WindTunnel.Milk.copy(alpha = 0.66f), style = WindTunnel.Small)
            Row(Modifier.heightIn(min = 30.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Fact(WindTunnelIcons.ThumbUp, Localization.likeCount(context, comment.likeCount), stringResource(R.string.detail_likes_img_view_description))
                if (comment.isHeartedByUploader) Icon(WindTunnelIcons.Heart, stringResource(R.string.detail_heart_img_view_description), Modifier.size(16.dp), WindTunnel.Rose)
                if (comment.replies != null && !whole) {
                    Row(
                        Modifier.clip(CircleShape).clickable(role = Role.Button) { events.onReplies(comment) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        Arrangement.spacedBy(6.dp),
                        Alignment.CenterVertically
                    ) {
                        Icon(WindTunnelIcons.Comment, null, Modifier.size(15.dp), WindTunnel.Saffron)
                        Text(Localization.replyCount(context, comment.replyCount), color = WindTunnel.Saffron, style = WindTunnel.Small)
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String, description: String, color: Color = WindTunnel.Milk.copy(alpha = 0.8f)) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, description, Modifier.size(15.dp), color)
        Text(text, color = color, style = WindTunnel.Small)
    }
}

/** The words of a comment. Its links work a moment later. */
@Composable
private fun rememberCommentText(comment: CommentsInfoItem): CharSequence {
    val context: Context = LocalContext.current
    val disposables = remember { CompositeDisposable() }
    DisposableEffect(Unit) { onDispose { disposables.clear() } }
    val plain = remember(comment) { comment.commentText.content().parseAsHtml().trim() }
    val text by produceState<CharSequence>(plain, comment) {
        value = withContext(Dispatchers.Default) {
            TextLinkifier.linkify(context, comment.commentText, runCatching { ServiceHelper.getServiceById(comment.serviceId) }.getOrNull(), comment.url, disposables).trim()
        }
    }
    return text
}
