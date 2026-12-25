package org.schabi.newpipe.fragments.list.comments;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.R;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.comments.CommentsInfo;
import org.schabi.newpipe.extractor.comments.CommentsInfoItem;
import org.schabi.newpipe.fragments.list.BaseListInfoFragment;
import org.schabi.newpipe.util.ExtractorHelper;
import org.schabi.newpipe.util.NavigationHelper;

import io.reactivex.rxjava3.core.Single;

public class CommentsFragment extends BaseListInfoFragment<CommentsInfoItem, CommentsInfo>
        implements CommentEvents {

    public static CommentsFragment getInstance(final int serviceId, final String url,
                                               final String name) {
        final CommentsFragment instance = new CommentsFragment();
        instance.setInitialData(serviceId, url, name);
        return instance;
    }

    public CommentsFragment() {
        super(UserAction.REQUESTED_COMMENTS);
    }

    @NonNull
    @Override
    protected View createPage() {
        return CommentPages.comments(this, infoItems, status, this);
    }

    @Override
    public void onAuthor(@NonNull final CommentsInfoItem comment) {
        NavigationHelper.openCommentAuthorIfPresent(requireActivity(), comment);
    }

    @Override
    public void onReplies(@NonNull final CommentsInfoItem comment) {
        NavigationHelper.openCommentRepliesFragment(requireActivity(), comment);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Load and handle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    protected Single<ListExtractor.InfoItemsPage<CommentsInfoItem>> loadMoreItemsLogic() {
        return ExtractorHelper.getMoreCommentItems(serviceId, currentInfo, currentNextPage);
    }

    @Override
    protected Single<CommentsInfo> loadResult(final boolean forceLoad) {
        return ExtractorHelper.getCommentsInfo(serviceId, url, forceLoad);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Contract
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void handleResult(@NonNull final CommentsInfo result) {
        super.handleResult(result);
        setEmptyMessage(result);
    }

    @Override
    public void showEmptyState() {
        super.showEmptyState();
        setEmptyMessage(currentInfo);
    }

    private void setEmptyMessage(@Nullable final CommentsInfo info) {
        setEmptyStateMessage(info != null && info.isCommentsDisabled()
                ? R.string.comments_are_disabled : R.string.no_comments);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Utils
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void setTitle(final String title) { }

    public boolean scrollToComment(final CommentsInfoItem comment) {
        final int position = infoItems.getItemsList().indexOf(comment);
        if (position < 0) {
            return false;
        }

        infoItems.setTarget(position);
        return true;
    }
}
