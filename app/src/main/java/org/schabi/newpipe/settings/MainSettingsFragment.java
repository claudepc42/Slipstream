package org.schabi.newpipe.settings;

import android.os.Bundle;

import androidx.annotation.NonNull;

import org.schabi.newpipe.MainActivity;
import org.schabi.newpipe.R;
import org.schabi.newpipe.util.ReleaseVersionUtil;

public class MainSettingsFragment extends BasePreferenceFragment {
    public static final boolean DEBUG = MainActivity.DEBUG;

    @Override
    public void onCreatePreferences(final Bundle savedInstanceState, final String rootKey) {
        addPreferencesFromResourceRegistry();

        // Check if the app is updatable
        if (!ReleaseVersionUtil.INSTANCE.isReleaseApk()) {
            getPreferenceScreen().removePreference(
                    requirePreference(R.string.update_pref_screen_key));

            defaultPreferences.edit().putBoolean(getString(R.string.update_app_key), false).apply();
        }

        // Hide debug preferences in RELEASE build variant
        if (!DEBUG) {
            getPreferenceScreen().removePreference(
                    requirePreference(R.string.debug_pref_screen_key));
        }
    }

    @NonNull
    @Override
    protected SettingsSearch getSearch() {
        return new SettingsFinder((SettingsActivity) requireActivity());
    }
}
