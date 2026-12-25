package org.schabi.newpipe.local;

import static org.schabi.newpipe.util.ThemeHelper.getItemViewMode;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.MainMenu;
import org.schabi.newpipe.R;
import org.schabi.newpipe.fragments.BaseStateFragment;
import org.schabi.newpipe.fragments.list.ListViewContract;
import org.schabi.newpipe.windtunnel.Choice;

import java.util.List;

/**
 * A page with a list of things that are kept on the phone. What it looks like is up to
 * {@link #createPage()}; this class and its subclasses load the items and react to touches.
 *
 * @param <I> List of {@link org.schabi.newpipe.database.LocalItem}s
 * @param <N> {@link Void}
 */
public abstract class BaseLocalListFragment<I, N> extends BaseStateFragment<I>
        implements ListViewContract<I, N>, LocalListEvents,
        SharedPreferences.OnSharedPreferenceChangeListener {

    /** What is in the list. The page redraws itself when it changes. */
    protected final LocalItems localItems = new LocalItems();

    /*//////////////////////////////////////////////////////////////////////////
    // Lifecycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        localItems.setViewMode(getItemViewMode(requireContext()));
        PreferenceManager.getDefaultSharedPreferences(activity)
                .registerOnSharedPreferenceChangeListener(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        return createPage();
    }

    /**
     * @return the view that shows {@link #localItems} and {@link #status}
     */
    @NonNull
    protected abstract View createPage();

    @Override
    public void onDestroy() {
        super.onDestroy();
        PreferenceManager.getDefaultSharedPreferences(activity)
                .unregisterOnSharedPreferenceChangeListener(this);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // What the page asks for
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onBack() {
        MainMenu.goBack(requireActivity());
    }

    @Override
    public boolean canGoBack() {
        return !useAsFrontPage;
    }

    @NonNull
    @Override
    public List<Choice> menu() {
        return MainMenu.choices(requireActivity());
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Contract
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void startLoading(final boolean forceLoad) {
        super.startLoading(forceLoad);
        resetFragment();
    }

    @Override
    public void showListFooter(final boolean show) {
        // everything is there at once
    }

    @Override
    public void handleNextItems(final N result) {
        isLoading.set(false);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Error handling
    //////////////////////////////////////////////////////////////////////////*/

    protected void resetFragment() {
    }

    @Override
    public void handleError() {
        super.handleError();
        resetFragment();
    }

    @Override
    public void onSharedPreferenceChanged(final SharedPreferences sharedPreferences,
                                          final String key) {
        if (isAdded() && getString(R.string.list_view_mode_key).equals(key)) {
            localItems.setViewMode(getItemViewMode(requireContext()));
        }
    }
}
