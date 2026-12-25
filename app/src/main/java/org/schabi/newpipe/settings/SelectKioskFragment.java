/*
 * SPDX-FileCopyrightText: 2017-2022 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.settings;

import android.content.Context;

import androidx.annotation.NonNull;

import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.util.KioskTranslator;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.windtunnel.PickerEntry;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.rxjava3.core.Flowable;

/** Asks for one of the lists the services put together, for example the trending videos. */
public class SelectKioskFragment extends PickerFragment {
    private OnSelectedListener onSelectedListener = null;

    public void setOnSelectedListener(final OnSelectedListener listener) {
        onSelectedListener = listener;
    }

    @Override
    int getTitle() {
        return R.string.select_a_kiosk;
    }

    @Override
    int getEmptyText() {
        return R.string.search_no_results;
    }

    @NonNull
    @Override
    Flowable<List<PickerEntry>> load() {
        final Context context = requireContext();
        return Flowable.fromCallable(() -> findKiosks(context));
    }

    @Override
    void onError(@NonNull final Throwable throwable) {
        ErrorUtil.showUiErrorSnackbar(this, "Selecting kiosk", throwable);
    }

    @NonNull
    private List<PickerEntry> findKiosks(@NonNull final Context context)
            throws ExtractionException {
        final List<PickerEntry> entries = new ArrayList<>();
        for (final StreamingService service : NewPipe.getServices()) {
            for (final String kioskId : service.getKioskList().getAvailableKiosks()) {
                final String name = KioskTranslator.getTranslatedKioskName(kioskId, context);
                entries.add(new PickerEntry(name, service.getServiceInfo().getName(), List.of(),
                        ServiceHelper.getIcon(service.getServiceId()), () -> {
                    if (onSelectedListener != null) {
                        onSelectedListener.onKioskSelected(service.getServiceId(), kioskId, name);
                    }
                    dismiss();
                }));
            }
        }
        return entries;
    }

    public interface OnSelectedListener {
        void onKioskSelected(int serviceId, String kioskId, String kioskName);
    }
}
