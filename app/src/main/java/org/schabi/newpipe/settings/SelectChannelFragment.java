/*
 * SPDX-FileCopyrightText: 2017-2025 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.settings;

import androidx.annotation.NonNull;

import org.schabi.newpipe.R;
import org.schabi.newpipe.database.subscription.SubscriptionEntity;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.info_list.InfoEntries;
import org.schabi.newpipe.local.subscription.SubscriptionManager;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.util.image.ImageStrategy;
import org.schabi.newpipe.windtunnel.PickerEntry;

import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.core.Flowable;

/** Asks for one of the subscribed channels. */
public class SelectChannelFragment extends PickerFragment {
    private OnSelectedListener onSelectedListener = null;

    public void setOnSelectedListener(final OnSelectedListener listener) {
        onSelectedListener = listener;
    }

    @Override
    int getTitle() {
        return R.string.select_a_channel;
    }

    @Override
    int getEmptyText() {
        return R.string.no_channel_subscribed_yet;
    }

    @NonNull
    @Override
    Flowable<List<PickerEntry>> load() {
        return new SubscriptionManager(requireContext()).subscriptions()
                .map(channels -> channels.stream()
                        .map(this::toEntry)
                        .collect(Collectors.toList()));
    }

    @Override
    void onError(@NonNull final Throwable throwable) {
        ErrorUtil.showUiErrorSnackbar(this, "Loading subscription", throwable);
    }

    @NonNull
    private PickerEntry toEntry(@NonNull final SubscriptionEntity channel) {
        return new PickerEntry(
                channel.getName() == null ? "" : channel.getName(),
                ServiceHelper.getNameOfServiceById(channel.getServiceId()),
                InfoEntries.INSTANCE.pictures(
                        ImageStrategy.dbUrlToImageList(channel.getAvatarUrl())),
                R.drawable.ic_person,
                () -> {
                    if (onSelectedListener != null) {
                        onSelectedListener.onChannelSelected(channel.getServiceId(),
                                channel.getUrl(), channel.getName());
                    }
                    dismiss();
                });
    }

    public interface OnSelectedListener {
        void onChannelSelected(int serviceId, String url, String name);
    }
}
