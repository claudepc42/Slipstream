package org.schabi.newpipe.download;

import static org.schabi.newpipe.extractor.stream.DeliveryMethod.PROGRESSIVE_HTTP;
import static org.schabi.newpipe.util.ListHelper.getStreamsOfSpecifiedDelivery;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.collection.SparseArrayCompat;
import androidx.core.os.BundleCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceManager;

import com.evernote.android.state.State;
import com.livefront.bridge.Bridge;
import com.nononsenseapps.filepicker.Utils;

import org.schabi.newpipe.MainActivity;
import org.schabi.newpipe.R;
import org.schabi.newpipe.RouterActivity;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.Stream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.stream.VideoStream;
import org.schabi.newpipe.qr.QrPresetSelector;
import org.schabi.newpipe.settings.NewPipeSettings;
import org.schabi.newpipe.streams.io.NoFileManagerSafeGuard;
import org.schabi.newpipe.streams.io.StoredDirectoryHelper;
import org.schabi.newpipe.streams.io.StoredFileHelper;
import org.schabi.newpipe.util.AudioTrackAdapter.AudioTracksWrapper;
import org.schabi.newpipe.util.FilePickerActivityHelper;
import org.schabi.newpipe.util.FilenameUtils;
import org.schabi.newpipe.util.ListHelper;
import org.schabi.newpipe.util.PermissionHelper;
import org.schabi.newpipe.util.SecondaryStreamHelper;
import org.schabi.newpipe.util.StreamItemAdapter;
import org.schabi.newpipe.util.StreamItemAdapter.StreamInfoWrapper;
import org.schabi.newpipe.util.SubtitleHelper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import us.shandian.giga.get.MissionRecoveryInfo;
import us.shandian.giga.postprocessing.Postprocessing;
import us.shandian.giga.service.DownloadManager;
import us.shandian.giga.service.DownloadManagerService;
import us.shandian.giga.service.DownloadManagerService.DownloadManagerBinder;
import us.shandian.giga.service.MissionState;

/**
 * Lets the user choose what to download of a video and starts the download. This class decides
 * where files go and what happens to existing ones; {@link DownloadSheets} draws the sheet.
 */
public class DownloadDialog extends DialogFragment implements DownloadSheetEvents {
    private static final String TAG = "DialogFragment";
    private static final String KEY_KIND = "sheet_kind";
    private static final String KEY_FILE_NAME = "sheet_file_name";
    private static final String KEY_SAVE_CAPTIONS = "sheet_save_captions";
    private static final boolean DEBUG = MainActivity.DEBUG;

    @State
    StreamInfo currentInfo;
    @State
    StreamInfoWrapper<VideoStream> wrappedVideoStreams;
    @State
    StreamInfoWrapper<SubtitlesStream> wrappedSubtitleStreams;
    @State
    AudioTracksWrapper wrappedAudioTracks;
    @State
    int selectedAudioTrackIndex;
    @State
    int selectedVideoIndex; // set in the constructor
    @State
    int selectedAudioIndex = 0; // default to the first item
    @State
    int selectedSubtitleIndex = 0; // default to the first item
    @State
    int selectedCompanionSubtitleIndex = 0;

    private StoredDirectoryHelper mainStorageAudio = null;
    private StoredDirectoryHelper mainStorageVideo = null;
    private DownloadManager downloadManager = null;
    private Context context = null;
    private boolean askForSavePath;

    // QR quick-download preset, see setQrPreset(). Not saved across a re-created dialog.
    private boolean qrPresetActive = false;
    private boolean qrPresetAudio = false;
    private int qrPresetQuality = 0;
    private boolean qrPresetApplied = false;
    private boolean qrPresetStarted = false;

    private StreamItemAdapter<AudioStream, Stream> audioStreamsAdapter;
    private StreamItemAdapter<VideoStream, AudioStream> videoStreamsAdapter;
    private StreamItemAdapter<SubtitlesStream, Stream> subtitleStreamsAdapter;

    private final CompositeDisposable disposables = new CompositeDisposable();

    private DownloadSheetState sheet;

    private SharedPreferences prefs;

    // Variables for file name and MIME type when picking new folder because it's not set yet
    private String filenameTmp;
    private String mimeTmp;

    private final ActivityResultLauncher<Intent> requestDownloadSaveAsLauncher =
            registerForActivityResult(
                    new StartActivityForResult(), this::requestDownloadSaveAsResult);
    private final ActivityResultLauncher<Intent> requestDownloadPickAudioFolderLauncher =
            registerForActivityResult(
                    new StartActivityForResult(), this::requestDownloadPickAudioFolderResult);
    private final ActivityResultLauncher<Intent> requestDownloadPickVideoFolderLauncher =
            registerForActivityResult(
                    new StartActivityForResult(), this::requestDownloadPickVideoFolderResult);

    /*//////////////////////////////////////////////////////////////////////////
    // Instance creation
    //////////////////////////////////////////////////////////////////////////*/

    public DownloadDialog() {
        // Just an empty default no-arg ctor to keep Fragment.instantiate() happy
        // otherwise InstantiationException will be thrown when fragment is recreated
        // TODO: Maybe use a custom FragmentFactory instead?
    }

    /**
     * Create a new download dialog with the video, audio and subtitle streams from the provided
     * stream info. Video streams and video-only streams will be put into a single list menu,
     * sorted according to their resolution and the default video resolution will be selected.
     *
     * @param context the context to use just to obtain preferences and strings (will not be stored)
     * @param info    the info from which to obtain downloadable streams and other info (e.g. title)
     */
    public DownloadDialog(@NonNull final Context context, @NonNull final StreamInfo info) {
        this.currentInfo = info;

        final List<AudioStream> audioStreams =
                getStreamsOfSpecifiedDelivery(info.getAudioStreams(), PROGRESSIVE_HTTP);
        final List<List<AudioStream>> groupedAudioStreams =
                ListHelper.getGroupedAudioStreams(context, audioStreams);
        this.wrappedAudioTracks = new AudioTracksWrapper(groupedAudioStreams, context);
        this.selectedAudioTrackIndex =
                ListHelper.getDefaultAudioTrackGroup(context, groupedAudioStreams);

        // TODO: Adapt this code when the downloader support other types of stream deliveries
        final List<VideoStream> videoStreams = ListHelper.getSortedStreamVideosList(
                context,
                getStreamsOfSpecifiedDelivery(info.getVideoStreams(), PROGRESSIVE_HTTP),
                getStreamsOfSpecifiedDelivery(info.getVideoOnlyStreams(), PROGRESSIVE_HTTP),
                false,
                // If there are multiple languages available, prefer streams without audio
                // to allow language selection
                wrappedAudioTracks.size() > 1
        );

        this.wrappedVideoStreams = new StreamInfoWrapper<>(videoStreams, context);
        this.wrappedSubtitleStreams = new StreamInfoWrapper<>(
                getStreamsOfSpecifiedDelivery(info.getSubtitles(), PROGRESSIVE_HTTP), context);

        this.selectedVideoIndex = ListHelper.getDefaultResolutionIndex(context, videoStreams);
    }

    /**
     * Use a QR quick-download preset: preselect the matching stream and start the download as
     * soon as the download service is connected. If the preset's kind of stream is not available
     * the dialog opens as usual and nothing starts by itself. Call before showing the dialog.
     *
     * @param audio   true for an audio-only download, false for video
     * @param quality target video height in pixels, or target audio bitrate in kbit/s
     */
    public void setQrPreset(final boolean audio, final int quality) {
        this.qrPresetActive = true;
        this.qrPresetAudio = audio;
        this.qrPresetQuality = quality;
    }


    /*//////////////////////////////////////////////////////////////////////////
    // Android lifecycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (DEBUG) {
            Log.d(TAG, "onCreate() called with: "
                    + "savedInstanceState = [" + savedInstanceState + "]");
        }

        if (!PermissionHelper.checkStoragePermissions(getActivity(),
                PermissionHelper.DOWNLOAD_DIALOG_REQUEST_CODE)) {
            dismiss();
            return;
        }

        // context will remain null if dismiss() was called above, allowing to check whether the
        // dialog is being dismissed in onViewCreated()
        context = getContext();

        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme);
        Bridge.restoreInstanceState(this, savedInstanceState);
        prefs = PreferenceManager.getDefaultSharedPreferences(context);

        this.subtitleStreamsAdapter = new StreamItemAdapter<>(wrappedSubtitleStreams);
        updateSecondaryStreams();
        setupSheet(savedInstanceState);

        final Intent intent = new Intent(context, DownloadManagerService.class);
        context.startService(intent);

        context.bindService(intent, new ServiceConnection() {
            @Override
            public void onServiceConnected(final ComponentName cname, final IBinder service) {
                final DownloadManagerBinder mgr = (DownloadManagerBinder) service;

                mainStorageAudio = mgr.getMainStorageAudio();
                mainStorageVideo = mgr.getMainStorageVideo();
                downloadManager = mgr.getDownloadManager();
                askForSavePath = mgr.askForSavePath();

                sheet.setReady(true);

                if (qrPresetApplied && !qrPresetStarted) {
                    qrPresetStarted = true;
                    prepareSelectedDownload();
                }

                context.unbindService(this);
            }

            @Override
            public void onServiceDisconnected(final ComponentName name) {
                // nothing to do
            }
        }, Context.BIND_AUTO_CREATE);
    }

    /**
     * Update the displayed video streams based on the selected audio track.
     */
    private void updateSecondaryStreams() {
        final StreamInfoWrapper<AudioStream> audioStreams = getWrappedAudioStreams();
        final var secondaryStreams = new SparseArrayCompat<SecondaryStreamHelper<AudioStream>>(4);
        final List<VideoStream> videoStreams = wrappedVideoStreams.getStreamsList();
        wrappedVideoStreams.resetInfo();

        for (int i = 0; i < videoStreams.size(); i++) {
            if (!videoStreams.get(i).isVideoOnly()) {
                continue;
            }
            final AudioStream audioStream = SecondaryStreamHelper.getAudioStreamFor(
                    context, audioStreams.getStreamsList(), videoStreams.get(i));

            if (audioStream != null) {
                secondaryStreams.append(i, new SecondaryStreamHelper<>(audioStreams, audioStream));
            } else if (DEBUG) {
                final MediaFormat mediaFormat = videoStreams.get(i).getFormat();
                if (mediaFormat != null) {
                    Log.w(TAG, "No audio stream candidates for video format "
                            + mediaFormat.name());
                } else {
                    Log.w(TAG, "No audio stream candidates for unknown video format");
                }
            }
        }

        this.videoStreamsAdapter = new StreamItemAdapter<>(wrappedVideoStreams, secondaryStreams);
        this.audioStreamsAdapter = new StreamItemAdapter<>(audioStreams);
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             final ViewGroup container,
                             final Bundle savedInstanceState) {
        if (context == null) {
            // the dialog is being dismissed, see the call to dismiss() in onCreate()
            return new View(requireContext());
        }
        return DownloadSheets.download(this, sheet, this);
    }

    @Override
    public void onStart() {
        super.onStart();
        DownloadSheets.fillScreen(getDialog());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        disposables.clear();
    }

    @Override
    public void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        if (sheet != null) {
            selectedCompanionSubtitleIndex = sheet.getSelectedCaptions();
            outState.putSerializable(KEY_KIND, sheet.getKind());
            outState.putString(KEY_FILE_NAME, sheet.getFileName());
            outState.putBoolean(KEY_SAVE_CAPTIONS, sheet.getSaveCaptions());
        }
        Bridge.saveInstanceState(this, outState);
    }


    /*//////////////////////////////////////////////////////////////////////////
    // What the sheet shows
    //////////////////////////////////////////////////////////////////////////*/

    /**
     * Fill the sheet with what the video offers, and with the choices made before the dialog was
     * re-created, if it was.
     *
     * @param savedInstanceState the choices from before, or null for a new dialog
     */
    private void setupSheet(@Nullable final Bundle savedInstanceState) {
        sheet = new DownloadSheetState(currentInfo);
        sheet.setCanOpenWith(getActivity() instanceof RouterActivity);
        sheet.setThreads(prefs.getInt(getString(R.string.default_download_threads), 3));
        sheet.setAudioTracks(DownloadOptions.audioTrackNames(context, wrappedAudioTracks));
        sheet.setSelectedAudioTrack(selectedAudioTrackIndex);
        sheet.setCaptionLanguages(DownloadOptions.captionNames(context, wrappedSubtitleStreams));

        if (savedInstanceState == null) {
            sheet.setFileName(FilenameUtils.createFilename(context, currentInfo.getName()));
            selectedAudioIndex = ListHelper.getDefaultAudioFormat(context,
                    getWrappedAudioStreams().getStreamsList());
            selectedSubtitleIndex = getSubtitleIndexBy(subtitleStreamsAdapter.getAll());
            selectedCompanionSubtitleIndex = selectedSubtitleIndex;
        } else {
            sheet.setFileName(savedInstanceState.getString(KEY_FILE_NAME, ""));
            sheet.setSaveCaptions(savedInstanceState.getBoolean(KEY_SAVE_CAPTIONS));
        }
        sheet.setSelectedCaptions(selectedCompanionSubtitleIndex);

        final DownloadKind previousKind = savedInstanceState == null ? null
                : BundleCompat.getSerializable(savedInstanceState, KEY_KIND, DownloadKind.class);
        setupKinds(previousKind);
        fetchStreamsSize();
    }

    /**
     * Find out whether there is video, audio and captions, and which of them to start with.
     *
     * @param previousKind what was chosen before the dialog was re-created, if it was
     */
    private void setupKinds(@Nullable final DownloadKind previousKind) {
        final List<DownloadKind> kinds = new ArrayList<>();
        if (videoStreamsAdapter.getCount() > 0) {
            kinds.add(DownloadKind.VIDEO);
        }
        if (audioStreamsAdapter.getCount() > 0) {
            kinds.add(DownloadKind.AUDIO);
        }
        if (subtitleStreamsAdapter.getCount() > 0) {
            kinds.add(DownloadKind.CAPTIONS);
        }
        sheet.setKinds(kinds);

        final DownloadKind lastUsedKind = getLastUsedKind();
        if (previousKind != null && kinds.contains(previousKind)) {
            onKindChosen(previousKind);
        } else if (qrPresetActive && qrPresetAudio && kinds.contains(DownloadKind.AUDIO)) {
            selectedAudioIndex = QrPresetSelector.pickAudioIndex(
                    getWrappedAudioStreams().getStreamsList(), qrPresetQuality);
            onKindChosen(DownloadKind.AUDIO);
            qrPresetApplied = true;
        } else if (qrPresetActive && !qrPresetAudio && kinds.contains(DownloadKind.VIDEO)) {
            selectedVideoIndex = QrPresetSelector.pickVideoIndex(
                    wrappedVideoStreams.getStreamsList(), qrPresetQuality);
            onKindChosen(DownloadKind.VIDEO);
            qrPresetApplied = true;
        } else if (kinds.contains(lastUsedKind)) {
            onKindChosen(lastUsedKind);
        } else if (!kinds.isEmpty()) {
            onKindChosen(kinds.get(0));
        } else {
            Toast.makeText(context, R.string.no_streams_available_download,
                    Toast.LENGTH_SHORT).show();
            dismiss();
        }
    }

    @NonNull
    private DownloadKind getLastUsedKind() {
        final String lastUsed = prefs.getString(getString(R.string.last_used_download_type),
                getString(R.string.last_download_type_video_key));
        if (lastUsed.equals(getString(R.string.last_download_type_audio_key))) {
            return DownloadKind.AUDIO;
        } else if (lastUsed.equals(getString(R.string.last_download_type_subtitle_key))) {
            return DownloadKind.CAPTIONS;
        } else {
            return DownloadKind.VIDEO;
        }
    }

    /**
     * Show the streams of the chosen kind, with their sizes as far as they are known.
     */
    private void showOptions() {
        if (sheet.getKind() == DownloadKind.VIDEO) {
            sheet.setOptions(DownloadOptions.ofVideo(wrappedVideoStreams,
                    index -> videoStreamsAdapter.getAllSecondary().get(index)));
            sheet.setSelectedOption(selectedVideoIndex);
        } else if (sheet.getKind() == DownloadKind.AUDIO) {
            sheet.setOptions(DownloadOptions.ofAudio(context, getWrappedAudioStreams()));
            sheet.setSelectedOption(selectedAudioIndex);
        } else if (sheet.getKind() == DownloadKind.CAPTIONS) {
            sheet.setOptions(DownloadOptions.ofCaptions(context, wrappedSubtitleStreams));
            sheet.setSelectedOption(selectedSubtitleIndex);
        }
    }

    private void fetchStreamsSize() {
        disposables.clear();
        disposables.add(StreamInfoWrapper.fetchMoreInfoForWrapper(wrappedVideoStreams)
                .subscribe(result -> showOptions(), throwable -> ErrorUtil.showSnackbar(context,
                        new ErrorInfo(throwable, UserAction.DOWNLOAD_OPEN_DIALOG,
                                "Downloading video stream size", currentInfo))));
        disposables.add(StreamInfoWrapper.fetchMoreInfoForWrapper(getWrappedAudioStreams())
                .subscribe(result -> showOptions(), throwable -> ErrorUtil.showSnackbar(context,
                        new ErrorInfo(throwable, UserAction.DOWNLOAD_OPEN_DIALOG,
                                "Downloading audio stream size", currentInfo))));
        disposables.add(StreamInfoWrapper.fetchMoreInfoForWrapper(wrappedSubtitleStreams)
                .subscribe(result -> showOptions(), throwable -> ErrorUtil.showSnackbar(context,
                        new ErrorInfo(throwable, UserAction.DOWNLOAD_OPEN_DIALOG,
                                "Downloading subtitle stream size", currentInfo))));
    }


    /*//////////////////////////////////////////////////////////////////////////
    // Activity results
    //////////////////////////////////////////////////////////////////////////*/

    private void requestDownloadPickAudioFolderResult(final ActivityResult result) {
        requestDownloadPickFolderResult(
                result, getString(R.string.download_path_audio_key), DownloadManager.TAG_AUDIO);
    }

    private void requestDownloadPickVideoFolderResult(final ActivityResult result) {
        requestDownloadPickFolderResult(
                result, getString(R.string.download_path_video_key), DownloadManager.TAG_VIDEO);
    }

    private void requestDownloadSaveAsResult(@NonNull final ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK) {
            return;
        }

        if (result.getData() == null || result.getData().getData() == null) {
            showFailedDialog(R.string.general_error);
            return;
        }

        if (FilePickerActivityHelper.isOwnFileUri(context, result.getData().getData())) {
            final File file = Utils.getFileForUri(result.getData().getData());
            checkSelectedDownload(null, Uri.fromFile(file), file.getName(),
                    StoredFileHelper.DEFAULT_MIME);
            return;
        }

        final DocumentFile docFile = DocumentFile.fromSingleUri(context,
                result.getData().getData());
        if (docFile == null) {
            showFailedDialog(R.string.general_error);
            return;
        }

        // check if the selected file was previously used
        checkSelectedDownload(null, result.getData().getData(), docFile.getName(),
                docFile.getType());
    }

    private void requestDownloadPickFolderResult(@NonNull final ActivityResult result,
                                                 final String key,
                                                 final String tag) {
        if (result.getResultCode() != Activity.RESULT_OK) {
            return;
        }

        if (result.getData() == null || result.getData().getData() == null) {
            showFailedDialog(R.string.general_error);
            return;
        }

        Uri uri = result.getData().getData();
        if (FilePickerActivityHelper.isOwnFileUri(context, uri)) {
            uri = Uri.fromFile(Utils.getFileForUri(uri));
        } else {
            context.grantUriPermission(context.getPackageName(), uri,
                    StoredDirectoryHelper.PERMISSION_FLAGS);
        }

        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(key,
                uri.toString()).apply();

        try {
            final StoredDirectoryHelper mainStorage = new StoredDirectoryHelper(context, uri, tag);
            checkSelectedDownload(mainStorage, mainStorage.findFile(filenameTmp),
                    filenameTmp, mimeTmp);
        } catch (final IOException e) {
            showFailedDialog(R.string.general_error);
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // What the user does on the sheet
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onKindChosen(@NonNull final DownloadKind kind) {
        sheet.setKind(kind);
        showOptions();
        updateFileName();
    }

    @Override
    public void onOptionChosen(final int index) {
        if (sheet.getKind() == DownloadKind.VIDEO) {
            selectedVideoIndex = index;
        } else if (sheet.getKind() == DownloadKind.AUDIO) {
            selectedAudioIndex = index;
        } else {
            selectedSubtitleIndex = index;
        }
        sheet.setSelectedOption(index);
        updateFileName();
    }

    @Override
    public void onAudioTrackChosen(final int index) {
        if (selectedAudioTrackIndex == index) {
            return;
        }
        selectedAudioTrackIndex = index;
        sheet.setSelectedAudioTrack(index);
        updateSecondaryStreams();
        // the other track may come in other qualities
        selectedAudioIndex = ListHelper.getDefaultAudioFormat(context,
                getWrappedAudioStreams().getStreamsList());
        showOptions();
        fetchStreamsSize();
    }

    @Override
    public void onThreadsChosen(final int threads) {
        prefs.edit().putInt(getString(R.string.default_download_threads), threads).apply();
        sheet.setThreads(threads);
    }

    @Override
    public void onDownload() {
        prepareSelectedDownload();
    }

    @Override
    public void onOpenWith(@StringRes final int key) {
        if (getActivity() instanceof RouterActivity) {
            ((RouterActivity) getActivity()).openWith(getString(key));
            if (key == R.string.add_to_playlist_key) {
                // the playlists open in the same activity; in all other cases it finishes by itself
                dismiss();
            }
        }
    }

    @Override
    public void onDismiss() {
        dismiss();
    }

    /**
     * Captions get their language added to the name. A name that was edited stays as it is.
     */
    private void updateFileName() {
        final String fileName = FilenameUtils.createFilename(context, currentInfo.getName());
        final String previous = sheet.getFileName();
        if (!previous.isEmpty() && !previous.equals(fileName)
                && !previous.startsWith(getString(R.string.caption_file_name, fileName, ""))) {
            return;
        }

        if (sheet.getKind() == DownloadKind.CAPTIONS) {
            sheet.setFileName(getString(R.string.caption_file_name, fileName,
                    subtitleStreamsAdapter.getItem(selectedSubtitleIndex).getLanguageTag()));
        } else {
            sheet.setFileName(fileName);
        }
    }


    /*//////////////////////////////////////////////////////////////////////////
    // Download
    //////////////////////////////////////////////////////////////////////////*/

    private StreamInfoWrapper<AudioStream> getWrappedAudioStreams() {
        if (selectedAudioTrackIndex < 0 || selectedAudioTrackIndex > wrappedAudioTracks.size()) {
            return StreamInfoWrapper.empty();
        }
        return wrappedAudioTracks.getTracksList().get(selectedAudioTrackIndex);
    }

    private int getSubtitleIndexBy(@NonNull final List<SubtitlesStream> streams) {
        final Localization preferredLocalization = NewPipe.getPreferredLocalization();

        int candidate = 0;
        boolean foundLanguage = false;
        for (int i = 0; i < streams.size(); i++) {
            final Locale streamLocale = streams.get(i).getLocale();

            final boolean languageEquals = streamLocale.getLanguage() != null
                    && preferredLocalization.getLanguageCode() != null
                    && streamLocale.getLanguage()
                    .equals(new Locale(preferredLocalization.getLanguageCode()).getLanguage());
            final boolean countryEquals = streamLocale.getCountry() != null
                    && streamLocale.getCountry().equals(preferredLocalization.getCountryCode());

            if (languageEquals) {
                if (countryEquals) {
                    return i;
                }

                // prefer captions written by a person
                if (!foundLanguage || !streams.get(i).isAutoGenerated()) {
                    candidate = i;
                    foundLanguage = true;
                }
            }
        }

        return candidate;
    }

    @NonNull
    private String getChosenFileName() {
        final String str = sheet.getFileName().trim();

        return FilenameUtils.createFilename(context, str.isEmpty() ? currentInfo.getName() : str);
    }

    private void showFailedDialog(@StringRes final int msg) {
        new AlertDialog.Builder(context, R.style.WindTunnelDialogTheme)
                .setTitle(R.string.general_error)
                .setMessage(msg)
                .setNegativeButton(getString(R.string.ok), null)
                .show();
    }

    private void launchDirectoryPicker(final ActivityResultLauncher<Intent> launcher) {
        NoFileManagerSafeGuard.launchSafe(launcher, StoredDirectoryHelper.getPicker(context), TAG,
                context);
    }

    private void prepareSelectedDownload() {
        final StoredDirectoryHelper mainStorage;
        final MediaFormat format;
        final String selectedMediaType;
        final long size;

        // first, build the filename and get the output folder (if possible)
        // later, run a very very very large file checking logic

        filenameTmp = getChosenFileName().concat(".");

        final DownloadKind selectedKind = sheet.getKind();
        if (selectedKind == DownloadKind.AUDIO) {
            selectedMediaType = getString(R.string.last_download_type_audio_key);
            mainStorage = mainStorageAudio;
            format = audioStreamsAdapter.getItem(selectedAudioIndex).getFormat();
            size = getWrappedAudioStreams().getSizeInBytes(selectedAudioIndex);
            if (format == MediaFormat.WEBMA_OPUS) {
                mimeTmp = "audio/ogg";
                filenameTmp += "opus";
            } else if (format != null) {
                mimeTmp = format.mimeType;
                filenameTmp += format.getSuffix();
            }
        } else if (selectedKind == DownloadKind.VIDEO) {
            selectedMediaType = getString(R.string.last_download_type_video_key);
            mainStorage = mainStorageVideo;
            format = videoStreamsAdapter.getItem(selectedVideoIndex).getFormat();
            size = wrappedVideoStreams.getSizeInBytes(selectedVideoIndex);
            if (format != null) {
                mimeTmp = format.mimeType;
                filenameTmp += format.getSuffix();
            }
        } else if (selectedKind == DownloadKind.CAPTIONS) {
            selectedMediaType = getString(R.string.last_download_type_subtitle_key);
            mainStorage = mainStorageVideo; // subtitle & video files go together
            format = subtitleStreamsAdapter.getItem(selectedSubtitleIndex).getFormat();
            size = wrappedSubtitleStreams.getSizeInBytes(selectedSubtitleIndex);
            if (format != null) {
                mimeTmp = format.mimeType;
            }

            if (format == MediaFormat.TTML) {
                filenameTmp += MediaFormat.SRT.getSuffix();
            } else if (format != null) {
                filenameTmp += format.getSuffix();
            }
        } else {
            throw new RuntimeException("No stream selected");
        }

        if (!askForSavePath && (mainStorage == null
                || mainStorage.isDirect() == NewPipeSettings.useStorageAccessFramework(context)
                || mainStorage.isInvalidSafStorage())) {
            // Pick new download folder if one of:
            // - Download folder is not set
            // - Download folder uses SAF while SAF is disabled
            // - Download folder doesn't use SAF while SAF is enabled
            // - Download folder uses SAF but the user manually revoked access to it
            Toast.makeText(context, getString(R.string.no_dir_yet),
                    Toast.LENGTH_LONG).show();

            if (selectedKind == DownloadKind.AUDIO) {
                launchDirectoryPicker(requestDownloadPickAudioFolderLauncher);
            } else {
                launchDirectoryPicker(requestDownloadPickVideoFolderLauncher);
            }

            return;
        }

        if (askForSavePath) {
            final Uri initialPath;
            if (NewPipeSettings.useStorageAccessFramework(context)) {
                initialPath = null;
            } else {
                final File initialSavePath;
                if (selectedKind == DownloadKind.AUDIO) {
                    initialSavePath = NewPipeSettings.getDir(Environment.DIRECTORY_MUSIC);
                } else {
                    initialSavePath = NewPipeSettings.getDir(Environment.DIRECTORY_MOVIES);
                }
                initialPath = Uri.parse(initialSavePath.getAbsolutePath());
            }

            NoFileManagerSafeGuard.launchSafe(requestDownloadSaveAsLauncher,
                    StoredFileHelper.getNewPicker(context, filenameTmp, mimeTmp, initialPath), TAG,
                    context);

            return;
        }

        // Check for free storage space
        final long freeSpace = mainStorage.getFreeStorageSpace();
        if (freeSpace <= size) {
            Toast.makeText(context, getString(R.
                    string.error_insufficient_storage), Toast.LENGTH_LONG).show();
            // move the user to storage setting tab
            final Intent storageSettingsIntent = new Intent(Settings.
                    ACTION_INTERNAL_STORAGE_SETTINGS);
            if (storageSettingsIntent.resolveActivity(context.getPackageManager())
                    != null) {
                startActivity(storageSettingsIntent);
            }
            return;
        }

        // check for existing file with the same name
        checkSelectedDownload(mainStorage, mainStorage.findFile(filenameTmp), filenameTmp,
                mimeTmp);

        // remember the last media type downloaded by the user
        prefs.edit().putString(getString(R.string.last_used_download_type), selectedMediaType)
                .apply();
    }

    private void checkSelectedDownload(final StoredDirectoryHelper mainStorage,
                                       final Uri targetFile,
                                       final String filename,
                                       final String mime) {
        StoredFileHelper storage;

        try {
            if (mainStorage == null) {
                // using SAF on older android version
                storage = new StoredFileHelper(context, null, targetFile, "");
            } else if (targetFile == null) {
                // the file does not exist, but it is probably used in a pending download
                storage = new StoredFileHelper(mainStorage.getUri(), filename, mime,
                        mainStorage.getTag());
            } else {
                // the target filename is already use, attempt to use it
                storage = new StoredFileHelper(context, mainStorage.getUri(), targetFile,
                        mainStorage.getTag());
            }
        } catch (final Exception e) {
            ErrorUtil.createNotification(requireContext(),
                    new ErrorInfo(e, UserAction.DOWNLOAD_FAILED, "Getting storage"));
            return;
        }

        // get state of potential mission referring to the same file
        final MissionState state = downloadManager.checkForExistingMission(storage);
        @StringRes final int msgBtn;
        @StringRes final int msgBody;

        // this switch checks if there is already a mission referring to the same file
        switch (state) {
            case Finished: // there is already a finished mission
                msgBtn = R.string.overwrite;
                msgBody = R.string.overwrite_finished_warning;
                break;
            case Pending:
                msgBtn = R.string.overwrite;
                msgBody = R.string.download_already_pending;
                break;
            case PendingRunning:
                msgBtn = R.string.generate_unique_name;
                msgBody = R.string.download_already_running;
                break;
            case None: // there is no mission referring to the same file
                if (mainStorage == null) {
                    // This part is called if:
                    // * using SAF on older android version
                    // * save path not defined
                    // * if the file exists overwrite it, is not necessary ask
                    if (!storage.existsAsFile() && !storage.create()) {
                        showFailedDialog(R.string.error_file_creation);
                        return;
                    }
                    continueSelectedDownload(storage);
                    return;
                } else if (targetFile == null) {
                    // This part is called if:
                    // * the filename is not used in a pending/finished download
                    // * the file does not exist, create

                    if (!mainStorage.mkdirs()) {
                        showFailedDialog(R.string.error_path_creation);
                        return;
                    }

                    storage = mainStorage.createFile(filename, mime);
                    if (storage == null || !storage.canWrite()) {
                        showFailedDialog(R.string.error_file_creation);
                        return;
                    }

                    continueSelectedDownload(storage);
                    return;
                }
                msgBtn = R.string.overwrite;
                msgBody = R.string.overwrite_unrelated_warning;
                break;
            default:
                return; // unreachable
        }

        final AlertDialog.Builder askDialog = new AlertDialog.Builder(context,
                R.style.WindTunnelDialogTheme)
                .setTitle(R.string.download_dialog_title)
                .setMessage(msgBody)
                .setNegativeButton(R.string.cancel, null);
        final StoredFileHelper finalStorage = storage;


        if (mainStorage == null) {
            // This part is called if:
            // * using SAF on older android version
            // * save path not defined
            switch (state) {
                case Pending:
                case Finished:
                    askDialog.setPositiveButton(msgBtn, (dialog, which) -> {
                        dialog.dismiss();
                        downloadManager.forgetMission(finalStorage);
                        continueSelectedDownload(finalStorage);
                    });
                    break;
            }

            askDialog.show();
            return;
        }

        askDialog.setPositiveButton(msgBtn, (dialog, which) -> {
            dialog.dismiss();

            StoredFileHelper storageNew;
            switch (state) {
                case Finished:
                case Pending:
                    downloadManager.forgetMission(finalStorage);
                case None:
                    if (targetFile == null) {
                        storageNew = mainStorage.createFile(filename, mime);
                    } else {
                        try {
                            // try take (or steal) the file
                            storageNew = new StoredFileHelper(context, mainStorage.getUri(),
                                    targetFile, mainStorage.getTag());
                        } catch (final IOException e) {
                            Log.e(TAG, "Failed to take (or steal) the file in "
                                    + targetFile.toString());
                            storageNew = null;
                        }
                    }

                    if (storageNew != null && storageNew.canWrite()) {
                        continueSelectedDownload(storageNew);
                    } else {
                        showFailedDialog(R.string.error_file_creation);
                    }
                    break;
                case PendingRunning:
                    storageNew = mainStorage.createUniqueFile(filename, mime);
                    if (storageNew == null) {
                        showFailedDialog(R.string.error_file_creation);
                    } else {
                        continueSelectedDownload(storageNew);
                    }
                    break;
            }
        });

        askDialog.show();
    }

    private void downloadCompanionSubtitle() {
        if (wrappedSubtitleStreams.getStreamsList().isEmpty()) {
            return;
        }
        final int idx = sheet.getSelectedCaptions();
        if (idx < 0 || idx >= wrappedSubtitleStreams.getStreamsList().size()) {
            return;
        }

        final SubtitlesStream stream = subtitleStreamsAdapter.getItem(idx);
        final String baseName = FilenameUtils.createFilename(context, currentInfo.getName());
        final String langCode = stream.getLanguageTag();
        final MediaFormat fmt = stream.getFormat();

        final String ext;
        final String mime;
        String psName = null;
        String[] psArgs = null;

        if (fmt == MediaFormat.TTML) {
            ext = MediaFormat.SRT.getSuffix();
            mime = MediaFormat.SRT.mimeType;
            psName = Postprocessing.ALGORITHM_TTML_CONVERTER;
            psArgs = new String[]{fmt.getSuffix(), "false"};
        } else if (fmt != null) {
            ext = fmt.getSuffix();
            mime = fmt.mimeType;
        } else {
            ext = "vtt";
            mime = "text/vtt";
        }

        final String captionFilename = getString(R.string.caption_file_name, baseName, langCode)
                + "." + ext;

        if (mainStorageVideo == null || !mainStorageVideo.mkdirs()) {
            return;
        }

        final StoredFileHelper captionStorage = mainStorageVideo.createFile(captionFilename, mime);
        if (captionStorage == null || !captionStorage.canWrite()) {
            return;
        }

        DownloadManagerService.startMission(context,
                new String[]{stream.getContent()}, captionStorage, 's', 1,
                currentInfo, psName, psArgs, 0,
                new ArrayList<>(List.of(new MissionRecoveryInfo(stream))));

        SubtitleHelper.INSTANCE.storeSubtitleUri(context, currentInfo.getId(),
                captionStorage.getUri());
    }

    private void continueSelectedDownload(@NonNull final StoredFileHelper storage) {
        if (!storage.canWrite()) {
            showFailedDialog(R.string.permission_denied);
            return;
        }

        // check if the selected file has to be overwritten, by simply checking its length
        try {
            if (storage.length() > 0) {
                storage.truncate();
            }
        } catch (final IOException e) {
            Log.e(TAG, "Failed to truncate the file: " + storage.getUri().toString(), e);
            showFailedDialog(R.string.overwrite_failed);
            return;
        }

        final Stream selectedStream;
        Stream secondaryStream = null;
        final char kind;
        int threads = sheet.getThreads();
        final String[] urls;
        final List<MissionRecoveryInfo> recoveryInfo;
        String psName = null;
        String[] psArgs = null;
        long nearLength = 0;

        // more download logic: select muxer, subtitle converter, etc.
        final DownloadKind selectedKind = sheet.getKind();
        if (selectedKind == DownloadKind.AUDIO) {
            kind = 'a';
            selectedStream = audioStreamsAdapter.getItem(selectedAudioIndex);

            if (selectedStream.getFormat() == MediaFormat.M4A) {
                psName = Postprocessing.ALGORITHM_M4A_NO_DASH;
            } else if (selectedStream.getFormat() == MediaFormat.WEBMA_OPUS) {
                psName = Postprocessing.ALGORITHM_OGG_FROM_WEBM_DEMUXER;
            }
        } else if (selectedKind == DownloadKind.VIDEO) {
            kind = 'v';
            selectedStream = videoStreamsAdapter.getItem(selectedVideoIndex);

            final SecondaryStreamHelper<AudioStream> secondary = videoStreamsAdapter
                    .getAllSecondary()
                    .get(wrappedVideoStreams.getStreamsList().indexOf(selectedStream));

            if (secondary != null) {
                secondaryStream = secondary.getStream();

                if (selectedStream.getFormat() == MediaFormat.MPEG_4) {
                    psName = Postprocessing.ALGORITHM_MP4_FROM_DASH_MUXER;
                } else {
                    psName = Postprocessing.ALGORITHM_WEBM_MUXER;
                }

                final long videoSize = wrappedVideoStreams.getSizeInBytes(
                        (VideoStream) selectedStream);

                // set nearLength, only, if both sizes are fetched or known. This probably
                // does not work on slow networks but is later updated in the downloader
                if (secondary.getSizeInBytes() > 0 && videoSize > 0) {
                    nearLength = secondary.getSizeInBytes() + videoSize;
                }
            }
        } else if (selectedKind == DownloadKind.CAPTIONS) {
            threads = 1; // use unique thread for subtitles due small file size
            kind = 's';
            selectedStream = subtitleStreamsAdapter.getItem(selectedSubtitleIndex);

            if (selectedStream.getFormat() == MediaFormat.TTML) {
                psName = Postprocessing.ALGORITHM_TTML_CONVERTER;
                psArgs = new String[]{
                        selectedStream.getFormat().getSuffix(),
                        "false" // ignore empty frames
                };
            }
        } else {
            return;
        }

        if (secondaryStream == null) {
            urls = new String[] {
                    selectedStream.getContent()
            };
            recoveryInfo = List.of(new MissionRecoveryInfo(selectedStream));
        } else {
            if (secondaryStream.getDeliveryMethod() != PROGRESSIVE_HTTP) {
                throw new IllegalArgumentException("Unsupported stream delivery format"
                        + secondaryStream.getDeliveryMethod());
            }

            urls = new String[] {
                    selectedStream.getContent(), secondaryStream.getContent()
            };
            recoveryInfo = List.of(
                    new MissionRecoveryInfo(selectedStream),
                    new MissionRecoveryInfo(secondaryStream)
            );
        }

        DownloadManagerService.startMission(context, urls, storage, kind, threads,
                currentInfo, psName, psArgs, nearLength, new ArrayList<>(recoveryInfo));

        // If the user asked to download captions alongside a video, queue that too
        if (selectedKind == DownloadKind.VIDEO && sheet.getSaveCaptions()) {
            downloadCompanionSubtitle();
        }

        if (selectedKind != DownloadKind.CAPTIONS) {
            // the downloads page shows who made the video and how long it is
            EpisodeInfo.save(context, currentInfo);
        }

        Toast.makeText(context, getString(R.string.download_has_started),
                Toast.LENGTH_SHORT).show();

        dismiss();
    }
}
