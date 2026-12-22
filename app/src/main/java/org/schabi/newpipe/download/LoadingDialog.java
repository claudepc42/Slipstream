package org.schabi.newpipe.download;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.DialogFragment;

import org.schabi.newpipe.R;
import org.schabi.newpipe.RouterActivity;

/**
 * This class contains a dialog which shows a loading indicator and has a customizable title.
 */
public class LoadingDialog extends DialogFragment {
    private static final String ARGUMENT_TITLE = "title";

    /**
     * Only for the system, which re-creates the dialog when the screen turns.
     */
    public LoadingDialog() {
    }

    /**
     * Create a new LoadingDialog.
     *
     * <p>
     *     The dialog contains a loading indicator and has a customizable title.
     *     <br/>
     *     Use {@code show()} to display the dialog to the user.
     * </p>
     *
     * @param title an informative title shown below the loading indicator
     */
    public LoadingDialog(final @StringRes int title) {
        final Bundle arguments = new Bundle();
        arguments.putInt(ARGUMENT_TITLE, title);
        setArguments(arguments);
    }

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme);
    }

    @Override
    public View onCreateView(
            @NonNull final LayoutInflater inflater,
            final ViewGroup container,
            final Bundle savedInstanceState) {
        return DownloadSheets.loading(this, requireArguments().getInt(ARGUMENT_TITLE),
                this::cancelLoading);
    }

    @Override
    public void onStart() {
        super.onStart();
        DownloadSheets.fillScreen(getDialog());
    }

    @Override
    public void onCancel(@NonNull final DialogInterface dialog) {
        super.onCancel(dialog);
        cancelLoading();
    }

    private void cancelLoading() {
        if (getActivity() instanceof RouterActivity) {
            // it only exists for the shared link that is being loaded
            requireActivity().finish();
        } else {
            dismissAllowingStateLoss();
        }
    }
}
