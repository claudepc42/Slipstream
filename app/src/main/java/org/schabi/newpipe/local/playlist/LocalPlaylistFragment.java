package org.schabi.newpipe.local.playlist;

import static org.schabi.newpipe.error.ErrorUtil.showUiErrorSnackbar;
import static org.schabi.newpipe.local.playlist.ExportPlaylistKt.export;
import static org.schabi.newpipe.local.playlist.PlayListShareMode.JUST_URLS;
import static org.schabi.newpipe.local.playlist.PlayListShareMode.WITH_TITLES;
import static org.schabi.newpipe.local.playlist.PlayListShareMode.YOUTUBE_TEMP_PLAYLIST;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.lifecycle.ViewModelProvider;

import com.evernote.android.state.State;
import org.reactivestreams.Subscriber;
import org.reactivestreams.Subscription;
import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.LocalItem;
import org.schabi.newpipe.database.playlist.PlaylistStreamEntry;
import org.schabi.newpipe.database.playlist.model.PlaylistEntity;
import org.schabi.newpipe.database.stream.model.StreamEntity;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.fragments.MainFragment;
import org.schabi.newpipe.fragments.list.playlist.PlaylistControlViewHolder;
import org.schabi.newpipe.info_list.dialog.InfoItemDialog;
import org.schabi.newpipe.info_list.dialog.StreamDialogDefaultEntry;
import org.schabi.newpipe.local.BaseLocalListFragment;
import org.schabi.newpipe.local.LocalPages;
import org.schabi.newpipe.local.LocalPlaylistPageState;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.SinglePlayQueue;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.PlayButtonHelper;
import org.schabi.newpipe.util.debounce.DebounceSavable;
import org.schabi.newpipe.util.debounce.DebounceSaver;
import org.schabi.newpipe.util.external_communication.ShareUtils;
import org.schabi.newpipe.windtunnel.Choice;
import org.schabi.newpipe.windtunnel.TunnelDialogs;
import org.schabi.newpipe.windtunnel.WindTunnelIcons;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import kotlin.Unit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;

public class LocalPlaylistFragment extends BaseLocalListFragment<List<PlaylistStreamEntry>, Void>
        implements PlaylistControlViewHolder, DebounceSavable {

    private static final int MINIMUM_INITIAL_DRAG_VELOCITY = 12;
    @State
    protected Long playlistId;
    @State
    protected String name;

    private final LocalPlaylistPageState page = new LocalPlaylistPageState();

    private LocalPlaylistManager playlistManager;
    private LocalPlaylistViewModel viewModel;
    private Subscription databaseSubscription;

    private CompositeDisposable disposables;

    /** Whether the playlist has been fully loaded from db. */
    private AtomicBoolean isLoadingComplete;
    /** Used to debounce saving playlist edits to disk. */
    private DebounceSaver debounceSaver;

    /**
     * The pager adapter that the fragment is created from when it is used as frontpage, i.e.
     * {@link #useAsFrontPage} is {@link true}.
     */
    @Nullable
    private MainFragment.SelectedTabsPagerAdapter tabsPagerAdapter = null;

    public static LocalPlaylistFragment getInstance(final long playlistId, final String name) {
        final var instance = new LocalPlaylistFragment();
        instance.setInitialData(playlistId, name);
        return instance;
    }

    ///////////////////////////////////////////////////////////////////////////
    // Fragment LifeCycle - Creation
    ///////////////////////////////////////////////////////////////////////////

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        playlistManager = new LocalPlaylistManager(NewPipeDatabase.getInstance(requireContext()));

        viewModel = new ViewModelProvider(this).get(LocalPlaylistViewModel.class);
        viewModel.getWorkState().observe(this, state -> {
            if (state instanceof LocalPlaylistViewModel.WorkState.Loading) {
                showLoading();
            } else {
                hideLoading();
                if (state instanceof LocalPlaylistViewModel.WorkState.Error error) {
                    showError(new ErrorInfo(error.getThrowable(), UserAction.REQUESTED_BOOKMARK,
                            "Playlist operation"));
                }
            }
        });

        disposables = new CompositeDisposable();

        isLoadingComplete = new AtomicBoolean();
        debounceSaver = new DebounceSaver(this);
    }

    @NonNull
    @Override
    protected View createPage() {
        return LocalPages.playlist(this, page, localItems, status, this,
                PlayButtonHelper.playEvents(activity, this), this::createRenameDialog);
    }

    @Override
    protected void initViews(final View rootView, final Bundle savedInstanceState) {
        super.initViews(rootView, savedInstanceState);
        setTitle(name);
    }

    ///////////////////////////////////////////////////////////////////////////
    // What the page asks for
    ///////////////////////////////////////////////////////////////////////////

    @Override
    public void onPicked(@NonNull final LocalItem selectedItem) {
        if (selectedItem instanceof PlaylistStreamEntry entry) {
            final StreamEntity item = entry.getStreamEntity();
            NavigationHelper.openVideoDetailFragment(requireContext(), getFM(),
                    item.getServiceId(), item.getUrl(), item.getTitle(), null, false);
        }
    }

    @Override
    public void onHeld(@NonNull final LocalItem selectedItem) {
        if (selectedItem instanceof PlaylistStreamEntry) {
            showInfoItemDialog((PlaylistStreamEntry) selectedItem);
        }
    }

    @Override
    public void onMoved(final int from, final int to) {
        if (localItems.move(from, to)) {
            debounceSaver.setHasChangesToSave();
        }
    }

    @Override
    public void onSorted() {
        saveImmediate();
    }

    @NonNull
    @Override
    public List<Choice> menu() {
        final List<Choice> choices = new ArrayList<>();
        choices.add(choice(R.string.share, WindTunnelIcons.INSTANCE.getShare(),
                this::createShareConfirmationDialog));
        choices.add(choice(R.string.rename_playlist, WindTunnelIcons.INSTANCE.getEdit(),
                this::createRenameDialog));
        choices.add(choice(R.string.remove_watched, WindTunnelIcons.INSTANCE.getEye(),
                this::openRemoveWatchedConfirmationDialog));
        choices.add(choice(R.string.remove_duplicates, WindTunnelIcons.INSTANCE.getCopy(),
                this::openRemoveDuplicatesDialog));
        choices.addAll(super.menu());
        return choices;
    }

    @NonNull
    private Choice choice(@StringRes final int label, @NonNull final ImageVector icon,
                          @NonNull final Runnable action) {
        return new Choice(getString(label), icon, false, () -> {
            action.run();
            return Unit.INSTANCE;
        });
    }

    ///////////////////////////////////////////////////////////////////////////
    // Fragment Lifecycle - Loading
    ///////////////////////////////////////////////////////////////////////////

    @Override
    public void startLoading(final boolean forceLoad) {
        super.startLoading(forceLoad);

        if (disposables != null) {
            disposables.clear();
        }

        if (debounceSaver != null) {
            disposables.add(debounceSaver.getDebouncedSaver());
            debounceSaver.setNoChangesToSave();
        }

        isLoadingComplete.set(false);

        playlistManager.getPlaylistStreams(playlistId)
                .onBackpressureLatest()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(getPlaylistObserver());
    }

    ///////////////////////////////////////////////////////////////////////////
    // Fragment Lifecycle - Destruction
    ///////////////////////////////////////////////////////////////////////////

    @Override
    public void onPause() {
        super.onPause();

        // Save on exit
        saveImmediate();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (databaseSubscription != null) {
            databaseSubscription.cancel();
        }
        if (disposables != null) {
            disposables.clear();
        }

        databaseSubscription = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (debounceSaver != null) {
            debounceSaver.getDebouncedSaveSignal().onComplete();
        }
        if (disposables != null) {
            disposables.dispose();
        }
        if (tabsPagerAdapter != null) {
            tabsPagerAdapter.getLocalPlaylistFragments().remove(this);
        }

        debounceSaver = null;
        playlistManager = null;
        disposables = null;

        isLoadingComplete = null;
    }

    ///////////////////////////////////////////////////////////////////////////
    // Playlist Stream Loader
    ///////////////////////////////////////////////////////////////////////////

    private Subscriber<List<PlaylistStreamEntry>> getPlaylistObserver() {
        return new Subscriber<>() {
            @Override
            public void onSubscribe(final Subscription s) {
                showLoading();
                isLoadingComplete.set(false);

                if (databaseSubscription != null) {
                    databaseSubscription.cancel();
                }
                databaseSubscription = s;
                databaseSubscription.request(1);
            }

            @Override
            public void onNext(final List<PlaylistStreamEntry> streams) {
                // Skip handling the result after it has been modified
                if (debounceSaver == null || !debounceSaver.getIsModified()) {
                    handleResult(streams);
                    isLoadingComplete.set(true);
                }

                if (databaseSubscription != null) {
                    databaseSubscription.request(1);
                }
            }

            @Override
            public void onError(final Throwable exception) {
                showError(new ErrorInfo(exception, UserAction.REQUESTED_BOOKMARK,
                        "Loading local playlist"));
            }

            @Override
            public void onComplete() {
            }
        };
    }

    /**
     * Shares the playlist in one of 3 ways, depending on the value of {@code shareMode}:
     * <ul>
     *     <li>{@code JUST_URLS}: shares the URLs only.</li>
     *     <li>{@code WITH_TITLES}: each entry in the list is accompanied by its title.</li>
     *     <li>{@code YOUTUBE_TEMP_PLAYLIST}: shares as a YouTube temporary playlist.</li>
     * </ul>
     *
     * @param shareMode The way the playlist should be shared.
     */
    private void sharePlaylist(final PlayListShareMode shareMode) {
        final Context context = requireContext();

        disposables.add(playlistManager.getPlaylistStreams(playlistId)
            .flatMapSingle(playlist -> Single.just(export(

                shareMode,
                playlist,
                context
            )))
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                urlsText -> {

                    final String content = shareMode == WITH_TITLES
                        ? context.getString(R.string.share_playlist_content_details,
                                            name,
                                            urlsText
                                           )
                        : urlsText;

                    ShareUtils.shareText(context, name, content);
                },
                throwable -> showUiErrorSnackbar(this, "Sharing playlist", throwable)
            )
        );
    }

    public void removeWatchedStreams(final boolean removePartiallyWatched) {
        viewModel.removeWatchedStreams(playlistId, removePartiallyWatched);
    }

    @Override
    public void handleResult(@NonNull final List<PlaylistStreamEntry> result) {
        super.handleResult(result);
        localItems.set(result);
        setStreamCountAndOverallDuration(localItems.getItemsList());

        if (result.isEmpty()) {
            showEmptyState();
            return;
        }
        hideLoading();
    }

    ///////////////////////////////////////////////////////////////////////////
    // Fragment Error Handling
    ///////////////////////////////////////////////////////////////////////////

    @Override
    protected void resetFragment() {
        super.resetFragment();
        if (databaseSubscription != null) {
            databaseSubscription.cancel();
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Playlist Metadata/Streams Manipulation
    //////////////////////////////////////////////////////////////////////////*/

    private void createRenameDialog() {
        if (playlistId == null || name == null || getContext() == null) {
            return;
        }

        TunnelDialogs.enterText(requireActivity(), getString(R.string.rename_playlist),
                getString(R.string.name), name, getString(R.string.rename),
                this::changePlaylistName);
    }

    private void changePlaylistName(final String title) {
        if (playlistManager == null) {
            return;
        }

        this.name = title;
        setTitle(title);

        if (DEBUG) {
            Log.d(TAG, "Updating playlist id=[" + playlistId + "] "
                    + "with new title=[" + title + "] items");
        }

        final Disposable disposable = playlistManager.renamePlaylist(playlistId, title)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(longs -> { /*Do nothing on success*/ }, throwable ->
                        showError(new ErrorInfo(throwable, UserAction.REQUESTED_BOOKMARK,
                                "Renaming playlist")));
        disposables.add(disposable);
    }

    private void changeThumbnailStreamId(final long thumbnailStreamId, final boolean isPermanent) {
        if (playlistManager == null || (!isPermanent && playlistManager
                .getIsPlaylistThumbnailPermanent(playlistId))) {
            return;
        }

        final Toast successToast = Toast.makeText(getActivity(),
                R.string.playlist_thumbnail_change_success,
                Toast.LENGTH_SHORT);

        if (DEBUG) {
            Log.d(TAG, "Updating playlist id=[" + playlistId + "] "
                    + "with new thumbnail stream id=[" + thumbnailStreamId + "]");
        }

        final Disposable disposable = playlistManager
                .changePlaylistThumbnail(playlistId, thumbnailStreamId, isPermanent)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(ignore -> successToast.show(), throwable ->
                        showError(new ErrorInfo(throwable, UserAction.REQUESTED_BOOKMARK,
                                "Changing playlist thumbnail")));
        disposables.add(disposable);
    }

    private void updateThumbnailUrl() {
        if (playlistManager.getIsPlaylistThumbnailPermanent(playlistId)) {
            return;
        }

        final long thumbnailStreamId;

        if (!localItems.getItemsList().isEmpty()) {
            thumbnailStreamId = ((PlaylistStreamEntry) localItems.getItemsList().get(0))
                    .getStreamEntity().getUid();
        } else {
            thumbnailStreamId = PlaylistEntity.DEFAULT_THUMBNAIL_ID;
        }

        changeThumbnailStreamId(thumbnailStreamId, false);
    }

    private void openRemoveDuplicatesDialog() {
        TunnelDialogs.ask(requireActivity(), getString(R.string.remove_duplicates_title),
                getString(R.string.remove_duplicates_message),
                getString(R.string.remove_duplicates), this::removeDuplicatesInPlaylist);
    }

    private void removeDuplicatesInPlaylist() {
        viewModel.removeDuplicates(playlistId);
    }

    private void deleteItem(final PlaylistStreamEntry item) {
        localItems.removeItem(item);
        if (playlistManager.getPlaylistThumbnailStreamId(playlistId) == item.getStreamId()) {
            updateThumbnailUrl();
        }

        setStreamCountAndOverallDuration(localItems.getItemsList());
        debounceSaver.setHasChangesToSave();
        saveImmediate();
    }

    /**
     * <p>Commit changes immediately if the playlist has been modified.</p>
     *  Delete operations and other modifications will be committed to ensure that the database
     *  is up to date, e.g. when the user adds the just deleted stream from another fragment.
     */
    @Override
    public void saveImmediate() {
        if (playlistManager == null) {
            return;
        }

        // List must be loaded and modified in order to save
        if (isLoadingComplete == null || debounceSaver == null
                || !isLoadingComplete.get() || !debounceSaver.getIsModified()) {
            return;
        }

        final List<LocalItem> items = localItems.getItemsList();
        final List<Long> streamIds = new ArrayList<>(items.size());
        for (final LocalItem item : items) {
            if (item instanceof PlaylistStreamEntry entry) {
                streamIds.add(entry.getStreamId());
            }
        }

        if (DEBUG) {
            Log.d(TAG, "Updating playlist id=[" + playlistId + "] "
                    + "with [" + streamIds.size() + "] items");
        }

        final Disposable disposable = playlistManager.updateJoin(playlistId, streamIds)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        () -> {
                            if (debounceSaver != null) {
                                debounceSaver.setNoChangesToSave();
                            }
                        },
                        throwable -> showError(new ErrorInfo(throwable,
                                UserAction.REQUESTED_BOOKMARK, "Saving playlist"))
                );
        disposables.add(disposable);
    }


    /*//////////////////////////////////////////////////////////////////////////
    // Utils
    //////////////////////////////////////////////////////////////////////////*/

    private PlayQueue getPlayQueueStartingAt(final PlaylistStreamEntry infoItem) {
        return getPlayQueue(Math.max(localItems.getItemsList().indexOf(infoItem), 0));
    }

    protected void showInfoItemDialog(final PlaylistStreamEntry item) {
        final StreamInfoItem infoItem = item.toStreamInfoItem();

        try {
            final Context context = getContext();
            final InfoItemDialog.Builder dialogBuilder =
                    new InfoItemDialog.Builder(getActivity(), context, this, infoItem);

            // add entries in the middle
            dialogBuilder.addAllEntries(
                    StreamDialogDefaultEntry.SET_AS_PLAYLIST_THUMBNAIL,
                    StreamDialogDefaultEntry.DELETE
            );

            // set custom actions
            // all entries modified below have already been added within the builder
            dialogBuilder
                    .setAction(
                            StreamDialogDefaultEntry.START_HERE_ON_BACKGROUND,
                            (f, i) -> NavigationHelper.playOnBackgroundPlayer(
                                    context, getPlayQueueStartingAt(item), true))
                    .setAction(
                            StreamDialogDefaultEntry.SET_AS_PLAYLIST_THUMBNAIL,
                            (f, i) ->
                                    changeThumbnailStreamId(item.getStreamEntity().getUid(),
                                            true))
                    .setAction(
                            StreamDialogDefaultEntry.DELETE,
                            (f, i) -> deleteItem(item))
                    .create()
                    .show();
        } catch (final IllegalArgumentException e) {
            InfoItemDialog.Builder.reportErrorDuringInitialization(e, infoItem);
        }
    }

    private void setInitialData(final long pid, final String title) {
        this.playlistId = pid;
        this.name = !TextUtils.isEmpty(title) ? title : "";
    }

    private void setStreamCountAndOverallDuration(final List<LocalItem> itemsList) {
        if (activity != null) {
            final long streamCount = itemsList.size();
            final long playlistOverallDurationSeconds = itemsList.stream()
                    .filter(PlaylistStreamEntry.class::isInstance)
                    .map(PlaylistStreamEntry.class::cast)
                    .map(PlaylistStreamEntry::getStreamEntity)
                    .mapToLong(StreamEntity::getDuration)
                    .sum();
            page.setSummary(Localization.localizeStreamCount(activity, streamCount) + ", "
                    + Localization.getDurationString(playlistOverallDurationSeconds, true, true));
        }
    }

    @Override
    public PlayQueue getPlayQueue() {
        return getPlayQueue(0);
    }

    private PlayQueue getPlayQueue(final int index) {
        final List<LocalItem> infoItems = localItems.getItemsList();
        final List<StreamInfoItem> streamInfoItems = new ArrayList<>(infoItems.size());
        for (final LocalItem item : infoItems) {
            if (item instanceof PlaylistStreamEntry) {
                streamInfoItems.add(((PlaylistStreamEntry) item).toStreamInfoItem());
            }
        }
        return new SinglePlayQueue(streamInfoItems, index);
    }

    /**
     * Creates a dialog to confirm whether the user wants to share the playlist
     * with the playlist details or just the list of stream URLs.
     * After the user has made a choice, the playlist is shared.
     */
    private void createShareConfirmationDialog() {
        TunnelDialogs.choose(requireActivity(), getString(R.string.share_playlist), name, List.of(
                choice(R.string.share_playlist_with_titles, WindTunnelIcons.INSTANCE.getQueue(),
                        () -> sharePlaylist(WITH_TITLES)),
                choice(R.string.share_playlist_with_list, WindTunnelIcons.INSTANCE.getShare(),
                        () -> sharePlaylist(JUST_URLS)),
                choice(R.string.share_playlist_as_youtube_temporary_playlist,
                        WindTunnelIcons.INSTANCE.getPlaylist(),
                        () -> sharePlaylist(YOUTUBE_TEMP_PLAYLIST))));
    }

    /**
     * Opens a confirmation dialog to remove watched streams from the playlist.
     * The user can also choose to remove partially watched streams.
     */
    private void openRemoveWatchedConfirmationDialog() {
        TunnelDialogs.askWithOption(requireActivity(),
                getString(R.string.remove_watched_popup_title),
                getString(R.string.remove_watched_popup_warning),
                getString(R.string.remove_watched_popup_partially_watched_streams),
                getString(R.string.remove_watched), this::removeWatchedStreams);
    }

    public void setTabsPagerAdapter(
            @Nullable final MainFragment.SelectedTabsPagerAdapter tabsPagerAdapter) {
        this.tabsPagerAdapter = tabsPagerAdapter;
    }
}

