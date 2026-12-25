package org.schabi.newpipe.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import com.evernote.android.state.State;

import org.schabi.newpipe.BaseFragment;
import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ErrorInfo;

import java.util.List;

public class BlankFragment extends BaseFragment {

    @State
    @Nullable
    ErrorInfo errorInfo;

    /**
     * Builds a blank fragment that just says the app name and suggests clicking on search.
     */
    public BlankFragment() {
        this(null);
    }

    /**
     * @param errorInfo if null acts like {@link BlankFragment}, else shows an error panel.
     */
    public BlankFragment(@Nullable final ErrorInfo errorInfo) {
        this.errorInfo = errorInfo;
    }

    @Nullable
    @Override
    public View onCreateView(final LayoutInflater inflater, @Nullable final ViewGroup container,
                             final Bundle savedInstanceState) {
        return errorInfo == null
                ? MessagePages.create(this, new PageError(getString(R.string.main_bg_subtitle),
                        List.of()), getString(R.string.app_name))
                : MessagePages.create(this, PageError.of(this, errorInfo, null),
                        getString(R.string.page_error_title));
    }

    @Override
    public void onResume() {
        super.onResume();
        setTitle(getString(R.string.app_name));
    }
}
