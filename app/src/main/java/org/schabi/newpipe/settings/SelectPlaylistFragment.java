package org.schabi.newpipe.settings;

import static org.schabi.newpipe.local.bookmark.MergedPlaylistManager.getMergedOrderedPlaylists;

import android.content.Context;

import androidx.annotation.NonNull;

import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.AppDatabase;
import org.schabi.newpipe.database.playlist.PlaylistLocalItem;
import org.schabi.newpipe.database.playlist.PlaylistMetadataEntry;
import org.schabi.newpipe.database.playlist.model.PlaylistRemoteEntity;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.local.LocalEntries;
import org.schabi.newpipe.local.playlist.LocalPlaylistManager;
import org.schabi.newpipe.local.playlist.RemotePlaylistManager;
import org.schabi.newpipe.windtunnel.FlowEntry;
import org.schabi.newpipe.windtunnel.PickerEntry;

import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.core.Flowable;

/** Asks for one of the user's own playlists or of those that were bookmarked. */
public class SelectPlaylistFragment extends PickerFragment {
    private OnSelectedListener onSelectedListener = null;

    public void setOnSelectedListener(final OnSelectedListener listener) {
        onSelectedListener = listener;
    }

    @Override
    int getTitle() {
        return R.string.select_a_playlist;
    }

    @Override
    int getEmptyText() {
        return R.string.no_playlist_bookmarked_yet;
    }

    @NonNull
    @Override
    Flowable<List<PickerEntry>> load() {
        final Context context = requireContext();
        final AppDatabase database = NewPipeDatabase.getInstance(context);
        return getMergedOrderedPlaylists(new LocalPlaylistManager(database),
                new RemotePlaylistManager(database))
                .map(playlists -> playlists.stream()
                        .map(playlist -> toEntry(context, playlist))
                        .collect(Collectors.toList()));
    }

    @Override
    void onError(@NonNull final Throwable throwable) {
        ErrorUtil.showSnackbar(this,
                new ErrorInfo(throwable, UserAction.UI_ERROR, "Loading playlists"));
    }

    @NonNull
    private PickerEntry toEntry(@NonNull final Context context,
                                @NonNull final PlaylistLocalItem playlist) {
        final FlowEntry entry = LocalEntries.INSTANCE.of(playlist, "", context);
        return new PickerEntry(entry.getWords().getTitle(), entry.getWords().getCaption(),
                entry.getPictures(), R.drawable.ic_playlist_play, () -> {
            if (onSelectedListener != null) {
                if (playlist instanceof PlaylistMetadataEntry) {
                    onSelectedListener.onLocalPlaylistSelected(playlist.getUid(),
                            playlist.getOrderingName());
                } else if (playlist instanceof PlaylistRemoteEntity remote) {
                    onSelectedListener.onRemotePlaylistSelected(remote.getServiceId(),
                            remote.getUrl(), remote.getOrderingName());
                }
            }
            dismiss();
        });
    }

    public interface OnSelectedListener {
        void onLocalPlaylistSelected(long id, String name);
        void onRemotePlaylistSelected(int serviceId, String url, String name);
    }
}
