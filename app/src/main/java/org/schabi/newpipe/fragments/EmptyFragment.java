package org.schabi.newpipe.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import org.schabi.newpipe.BaseFragment;
import org.schabi.newpipe.R;

import java.util.List;

public class EmptyFragment extends BaseFragment {
    private static final String SHOW_MESSAGE = "SHOW_MESSAGE";

    public static final EmptyFragment newInstance(final boolean showMessage) {
        final EmptyFragment emptyFragment = new EmptyFragment();
        final Bundle bundle = new Bundle(1);
        bundle.putBoolean(SHOW_MESSAGE, showMessage);
        emptyFragment.setArguments(bundle);
        return emptyFragment;
    }

    @Override
    public View onCreateView(final LayoutInflater inflater, @Nullable final ViewGroup container,
                             final Bundle savedInstanceState) {
        final boolean showMessage = requireArguments().getBoolean(SHOW_MESSAGE);
        return MessagePages.create(this, showMessage ? new PageError("", List.of()) : null,
                getString(R.string.empty_list_subtitle));
    }
}
