package org.schabi.newpipe.fragments.list;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.channel.ChannelInfoItem;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.fragments.BaseStateFragment;
import org.schabi.newpipe.info_list.InfoItems;
import org.schabi.newpipe.info_list.InfoListEvents;
import org.schabi.newpipe.info_list.ItemViewMode;
import org.schabi.newpipe.info_list.dialog.InfoItemDialog;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.StateSaver;
import org.schabi.newpipe.util.ThemeHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * A page with a list of things from an online service. What it looks like is up to
 * {@link #createPage()}; this class and its subclasses load the items and react to touches.
 *
 * @param <I> what is loaded first
 * @param <N> what is loaded when the end of the list is reached
 */
public abstract class BaseListFragment<I, N> extends BaseStateFragment<I>
        implements ListViewContract<I, N>, StateSaver.WriteRead, InfoListEvents,
        SharedPreferences.OnSharedPreferenceChangeListener {
    protected org.schabi.newpipe.util.SavedState savedState;

    private boolean useDefaultStateSaving = true;

    /** What is in the list. The page redraws itself when it changes. */
    protected final InfoItems infoItems = new InfoItems();

    /*//////////////////////////////////////////////////////////////////////////
    // LifeCycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        infoItems.setViewMode(getItemViewMode());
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
     * @return the view that shows {@link #infoItems} and {@link #status}
     */
    @NonNull
    protected abstract View createPage();

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (useDefaultStateSaving) {
            StateSaver.onDestroy(savedState);
        }
        PreferenceManager.getDefaultSharedPreferences(activity)
                .unregisterOnSharedPreferenceChangeListener(this);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // State Saving
    //////////////////////////////////////////////////////////////////////////*/

    /**
     * If the default implementation of {@link StateSaver.WriteRead} should be used.
     *
     * @param useDefaultStateSaving Whether the default implementation should be used
     * @see StateSaver
     */
    public void setUseDefaultStateSaving(final boolean useDefaultStateSaving) {
        this.useDefaultStateSaving = useDefaultStateSaving;
    }

    @Override
    public String generateSuffix() {
        // Naive solution, but it's good for now (the items don't change)
        return "." + infoItems.getItemsList().size() + ".list";
    }

    @Override
    public void writeTo(final Queue<Object> objectsToSave) {
        if (!useDefaultStateSaving) {
            return;
        }

        objectsToSave.add(new ArrayList<>(infoItems.getItemsList()));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void readFrom(@NonNull final Queue<Object> savedObjects) throws Exception {
        if (!useDefaultStateSaving) {
            return;
        }

        infoItems.restore((List<InfoItem>) savedObjects.poll());
    }

    @Override
    public void onSaveInstanceState(@NonNull final Bundle bundle) {
        super.onSaveInstanceState(bundle);
        if (useDefaultStateSaving) {
            savedState = StateSaver
                    .tryToSave(activity.isChangingConfigurations(), savedState, bundle, this);
        }
    }

    @Override
    protected void onRestoreInstanceState(@NonNull final Bundle bundle) {
        super.onRestoreInstanceState(bundle);
        if (useDefaultStateSaving) {
            savedState = StateSaver.tryToRestore(bundle, this);
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // What the page asks for
    //////////////////////////////////////////////////////////////////////////*/

    protected void onItemSelected(final InfoItem selectedItem) {
        if (DEBUG) {
            Log.d(TAG, "onItemSelected() called with: selectedItem = [" + selectedItem + "]");
        }
    }

    @Override
    public void onPicked(@NonNull final InfoItem item) {
        onItemSelected(item);
        try {
            if (item instanceof StreamInfoItem) {
                NavigationHelper.openVideoDetailFragment(requireContext(), getFM(),
                        item.getServiceId(), item.getUrl(), item.getName(), null, false);
            } else if (item instanceof ChannelInfoItem) {
                NavigationHelper.openChannelFragment(getFM(), item.getServiceId(),
                        item.getUrl(), item.getName());
            } else if (item instanceof PlaylistInfoItem) {
                NavigationHelper.openPlaylistFragment(getFM(), item.getServiceId(),
                        item.getUrl(), item.getName());
            }
        } catch (final Exception e) {
            ErrorUtil.showUiErrorSnackbar(this, "Opening " + item.getInfoType(), e);
        }
    }

    @Override
    public void onHeld(@NonNull final InfoItem item) {
        if (item instanceof StreamInfoItem
                && ((StreamInfoItem) item).getStreamType() != StreamType.NONE) {
            showInfoItemDialog((StreamInfoItem) item);
        }
    }

    @Override
    public void onEndReached() {
        if (!infoItems.getItemsList().isEmpty() && hasMoreItems() && !isLoading.get()) {
            loadMoreItems();
        }
    }

    protected void showInfoItemDialog(final StreamInfoItem item) {
        try {
            new InfoItemDialog.Builder(getActivity(), getContext(), this, item).create().show();
        } catch (final IllegalArgumentException e) {
            InfoItemDialog.Builder.reportErrorDuringInitialization(e, item);
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Load and handle
    //////////////////////////////////////////////////////////////////////////*/

    protected abstract void loadMoreItems();

    protected abstract boolean hasMoreItems();

    /*//////////////////////////////////////////////////////////////////////////
    // Contract
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void showEmptyState() {
        super.showEmptyState();
        showListFooter(false);
    }

    @Override
    public void showListFooter(final boolean show) {
        infoItems.showFooter(show);
    }

    @Override
    public void handleNextItems(final N result) {
        isLoading.set(false);
    }

    @Override
    public void handleError() {
        super.handleError();
        showListFooter(false);
    }

    @Override
    public void onSharedPreferenceChanged(final SharedPreferences sharedPreferences,
                                          final String key) {
        if (isAdded() && getString(R.string.list_view_mode_key).equals(key)) {
            infoItems.setViewMode(getItemViewMode());
        }
    }

    /**
     * Returns preferred item view mode.
     * @return ItemViewMode
     */
    protected ItemViewMode getItemViewMode() {
        return ThemeHelper.getItemViewMode(requireContext());
    }
}
