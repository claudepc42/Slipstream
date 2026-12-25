/*
 * SPDX-FileCopyrightText: 2017-2025 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.settings;

import androidx.annotation.NonNull;

import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.feed.model.FeedGroupEntity;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.windtunnel.PickerEntry;

import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.core.Flowable;

/** Asks for one of the channel groups. */
public class SelectFeedGroupFragment extends PickerFragment {
    private OnSelectedListener onSelectedListener = null;

    public void setOnSelectedListener(final OnSelectedListener listener) {
        onSelectedListener = listener;
    }

    @Override
    int getTitle() {
        return R.string.select_a_feed_group;
    }

    @Override
    int getEmptyText() {
        return R.string.no_feed_group_created_yet;
    }

    @NonNull
    @Override
    Flowable<List<PickerEntry>> load() {
        return NewPipeDatabase.getInstance(requireContext()).feedGroupDAO().getAll()
                .map(groups -> groups.stream()
                        .map(this::toEntry)
                        .collect(Collectors.toList()));
    }

    @Override
    void onError(@NonNull final Throwable throwable) {
        ErrorUtil.showUiErrorSnackbar(this, "Loading Feed Groups", throwable);
    }

    @NonNull
    private PickerEntry toEntry(@NonNull final FeedGroupEntity group) {
        final int icon = group.getIcon().getDrawableResource();
        return new PickerEntry(group.getName(), "", List.of(), icon, () -> {
            if (onSelectedListener != null) {
                onSelectedListener.onFeedGroupSelected(group.getUid(), group.getName(), icon);
            }
            dismiss();
        });
    }

    public interface OnSelectedListener {
        void onFeedGroupSelected(Long groupId, String name, int icon);
    }
}
