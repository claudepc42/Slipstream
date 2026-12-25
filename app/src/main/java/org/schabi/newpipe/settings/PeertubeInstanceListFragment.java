package org.schabi.newpipe.settings;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;

import com.grack.nanojson.JsonStringWriter;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.services.peertube.PeertubeInstance;
import org.schabi.newpipe.util.Constants;
import org.schabi.newpipe.util.PeertubeHelper;
import org.schabi.newpipe.windtunnel.SortItem;
import org.schabi.newpipe.windtunnel.TunnelDialogs;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** The PeerTube servers that can be chosen, and which of them is used. */
public class PeertubeInstanceListFragment extends Fragment implements SortedPageEvents {
    private final List<PeertubeInstance> instances = new ArrayList<>();
    private PeertubeInstance selectedInstance;
    private String savedInstanceListKey;
    private SortedPageState page;

    private SharedPreferences sharedPreferences;

    private final CompositeDisposable disposables = new CompositeDisposable();

    /*//////////////////////////////////////////////////////////////////////////
    // Lifecycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext());
        savedInstanceListKey = getString(R.string.peertube_instance_list_key);
        page = new SortedPageState(getString(R.string.peertube_instance_url_title),
                getString(R.string.peertube_instance_url_help,
                        getString(R.string.peertube_instance_list_url)),
                getString(R.string.peertube_instance_add_title));

        selectedInstance = PeertubeHelper.getCurrentInstance();
        instances.addAll(PeertubeHelper.getInstanceList(requireContext()));
        showInstances();
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater, final ViewGroup container,
                             final Bundle savedInstanceState) {
        return SortedPages.create(this, page, true, this);
    }

    @Override
    public void onResume() {
        super.onResume();
        requireActivity().setTitle(R.string.peertube_instance_url_title);
    }

    @Override
    public void onPause() {
        super.onPause();
        saveChanges();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        disposables.clear();
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Changing the list
    //////////////////////////////////////////////////////////////////////////*/

    private void showInstances() {
        page.setItems(instances.stream()
                .map(instance -> new SortItem(instance.getUrl(),
                        instance.getName() == null ? instance.getUrl() : instance.getName(),
                        instance.getUrl(), List.of(), R.drawable.ic_placeholder_peertube,
                        isSelected(instance)))
                .collect(Collectors.toList()));
    }

    private boolean isSelected(@NonNull final PeertubeInstance instance) {
        return instance.getUrl().equals(selectedInstance.getUrl());
    }

    private void selectInstance(final PeertubeInstance instance) {
        selectedInstance = PeertubeHelper.selectInstance(instance, requireContext());
        sharedPreferences.edit().putBoolean(Constants.KEY_MAIN_PAGE_CHANGE, true).apply();
        showInstances();
    }

    private void saveChanges() {
        final JsonStringWriter jsonWriter = JsonWriter.string().object().array("instances");
        for (final PeertubeInstance instance : instances) {
            jsonWriter.object();
            jsonWriter.value("name", instance.getName());
            jsonWriter.value("url", instance.getUrl());
            jsonWriter.end();
        }
        final String jsonToSave = jsonWriter.end().end().done();
        sharedPreferences.edit().putString(savedInstanceListKey, jsonToSave).apply();
    }

    @Override
    public void onRestoreDefaults() {
        TunnelDialogs.ask(requireContext(), getString(R.string.restore_defaults),
                getString(R.string.restore_defaults_confirmation), getString(R.string.ok), () -> {
                    sharedPreferences.edit().remove(savedInstanceListKey).apply();
                    PeertubeHelper.selectInstance(PeertubeInstance.DEFAULT_INSTANCE,
                            requireContext());
                    instances.clear();
                    instances.addAll(PeertubeHelper.getInstanceList(requireContext()));
                    selectInstance(PeertubeInstance.DEFAULT_INSTANCE);
                });
    }

    @Override
    public void onChosen(final int index) {
        selectInstance(instances.get(index));
    }

    @Override
    public void onMoved(final int from, final int to) {
        instances.add(to, instances.remove(from));
        showInstances();
    }

    @Override
    public void onRemoved(final int index) {
        // do not allow removing the selected instance
        if (!isSelected(instances.get(index))) {
            instances.remove(index);
            showInstances();
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Adding a server
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onAdd() {
        TunnelDialogs.enterUrl(requireContext(), getString(R.string.peertube_instance_add_title),
                getString(R.string.peertube_instance_add_help), getString(R.string.ok),
                this::addInstance);
    }

    private void addInstance(final String url) {
        final String cleanUrl = cleanUrl(url);
        if (cleanUrl == null) {
            return;
        }
        page.setAdding(true);
        disposables.add(Single.fromCallable(() -> {
            final PeertubeInstance instance = new PeertubeInstance(cleanUrl);
            instance.fetchInstanceMetaData();
            return instance;
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe(instance -> {
                    page.setAdding(false);
                    instances.add(instance);
                    showInstances();
                }, e -> {
                    page.setAdding(false);
                    showToast(R.string.peertube_instance_add_fail);
                }));
    }

    @Nullable
    private String cleanUrl(final String url) {
        String cleanUrl = url.trim();
        // if protocol not present, add https
        if (!cleanUrl.startsWith("http")) {
            cleanUrl = "https://" + cleanUrl;
        }
        // remove trailing slash
        cleanUrl = cleanUrl.replaceAll("/$", "");
        // only allow https
        if (!cleanUrl.startsWith("https://")) {
            showToast(R.string.peertube_instance_add_https_only);
            return null;
        }
        // only allow if not already exists
        for (final PeertubeInstance instance : instances) {
            if (instance.getUrl().equals(cleanUrl)) {
                showToast(R.string.peertube_instance_add_exists);
                return null;
            }
        }
        return cleanUrl;
    }

    private void showToast(final int text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
