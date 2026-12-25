package org.schabi.newpipe.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.DialogFragment;

import org.schabi.newpipe.R;
import org.schabi.newpipe.download.DownloadSheets;
import org.schabi.newpipe.windtunnel.PickerEntry;
import org.schabi.newpipe.windtunnel.PickerState;
import org.schabi.newpipe.windtunnel.Pickers;

import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Asks for one of many things, which may have to be looked up first. */
abstract class PickerFragment extends DialogFragment {
    private final PickerState state = new PickerState();
    private Disposable loader = null;

    @StringRes
    abstract int getTitle();

    /**
     * @return what to say if there is nothing to pick from
     */
    @StringRes
    abstract int getEmptyText();

    /**
     * @return everything there is to pick from, again whenever it changes
     */
    @NonNull
    abstract Flowable<List<PickerEntry>> load();

    abstract void onError(@NonNull Throwable throwable);

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme);
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater, final ViewGroup container,
                             final Bundle savedInstanceState) {
        return Pickers.view(this, getString(getTitle()), getString(getEmptyText()), state);
    }

    @Override
    public void onViewCreated(@NonNull final View view, @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        loader = load()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(state::setEntries, this::onError);
    }

    @Override
    public void onStart() {
        super.onStart();
        DownloadSheets.fillScreen(getDialog());
    }

    @Override
    public void onDestroyView() {
        loader.dispose();
        super.onDestroyView();
    }
}
