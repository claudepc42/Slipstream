package org.schabi.newpipe.settings;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import org.schabi.newpipe.MainActivity;

import java.util.Objects;

/**
 * A page of settings. The preferences keep the settings and know what belongs together; what they
 * look like is up to {@link SettingsPages}.
 */
public abstract class BasePreferenceFragment extends PreferenceFragmentCompat {
    protected final String TAG = getClass().getSimpleName() + "@" + Integer.toHexString(hashCode());
    protected static final boolean DEBUG = MainActivity.DEBUG;

    SharedPreferences defaultPreferences;

    @NonNull
    private final SettingsPageState page = new SettingsPageState();

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        defaultPreferences = PreferenceManager.getDefaultSharedPreferences(requireActivity());
        super.onCreate(savedInstanceState);
    }

    protected void addPreferencesFromResourceRegistry() {
        addPreferencesFromResource(
                SettingsResourceRegistry.getInstance().getPreferencesResId(this.getClass()));
    }

    /**
     * @return what finds settings on all pages, or null if this is not the place for it
     */
    @Nullable
    protected SettingsSearch getSearch() {
        return null;
    }

    @NonNull
    @Override
    public RecyclerView onCreateRecyclerView(@NonNull final LayoutInflater inflater,
                                             @NonNull final ViewGroup parent,
                                             @Nullable final Bundle savedInstanceState) {
        parent.addView(SettingsPages.create(this, page, getSearch()), new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // the list of the library is never seen, but its adapter hears of every change
        final RecyclerView list = super.onCreateRecyclerView(inflater, parent, savedInstanceState);
        list.setVisibility(View.GONE);
        return list;
    }

    @Override
    public void onViewCreated(@NonNull final View rootView,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(rootView, savedInstanceState);
        page.follow(getPreferenceScreen(), Objects.requireNonNull(getListView().getAdapter()));
        requireActivity().setTitle(getPreferenceScreen().getTitle());
    }

    /**
     * Scrolls to a setting and lets it glow for a moment.
     *
     * @param key of the setting
     */
    void pointOut(@NonNull final String key) {
        page.setWanted(key);
    }

    @Override
    public void onDisplayPreferenceDialog(@NonNull final Preference preference) {
        if (!SettingDialogs.show(requireContext(), preference)) {
            super.onDisplayPreferenceDialog(preference);
        }
    }

    @NonNull
    public final <T extends Preference> T requirePreference(@StringRes final int resId) {
        final T preference = findPreference(getString(resId));
        Objects.requireNonNull(preference);
        return preference;
    }
}
