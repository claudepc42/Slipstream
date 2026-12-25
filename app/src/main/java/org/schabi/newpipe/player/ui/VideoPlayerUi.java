package org.schabi.newpipe.player.ui;

import static org.schabi.newpipe.MainActivity.DEBUG;
import static org.schabi.newpipe.ktx.ViewUtils.animate;
import static org.schabi.newpipe.player.Player.RENDERER_UNAVAILABLE;
import static org.schabi.newpipe.player.Player.STATE_BUFFERING;
import static org.schabi.newpipe.player.Player.STATE_COMPLETED;
import static org.schabi.newpipe.player.Player.STATE_PAUSED;
import static org.schabi.newpipe.player.Player.STATE_PAUSED_SEEK;
import static org.schabi.newpipe.player.Player.STATE_PLAYING;
import static org.schabi.newpipe.player.helper.PlayerHelper.formatSpeed;
import static org.schabi.newpipe.player.helper.PlayerHelper.retrieveSeekDurationFromPreferences;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.compose.ui.graphics.vector.ImageVector;
import androidx.core.graphics.BitmapCompat;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.exoplayer2.Tracks;
import com.google.android.exoplayer2.text.Cue;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.CaptionStyleCompat;
import com.google.android.exoplayer2.video.VideoSize;

import org.schabi.newpipe.App;
import org.schabi.newpipe.R;
import org.schabi.newpipe.databinding.PlayerBinding;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamSegment;
import org.schabi.newpipe.extractor.stream.VideoStream;
import org.schabi.newpipe.fragments.detail.VideoDetailFragment;
import org.schabi.newpipe.player.Player;
import org.schabi.newpipe.player.gesture.BasePlayerGestureListener;
import org.schabi.newpipe.player.gesture.DisplayPortion;
import org.schabi.newpipe.player.helper.PlayerHelper;
import org.schabi.newpipe.player.mediaitem.MediaItemTag;
import org.schabi.newpipe.player.playback.SurfaceHolderCallback;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.seekbarpreview.SeekbarPreviewThumbnailHolder;
import org.schabi.newpipe.util.DeviceUtils;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.windtunnel.Choice;
import org.schabi.newpipe.windtunnel.WindTunnelIcons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import kotlin.Unit;

/**
 * What the player in the app and the one in the popup have in common: the video and the controls on
 * top of it. The controls are drawn by {@link PlayerOverlayKt#PlayerOverlay}; this class tells them
 * what to show through {@link #overlay}, and does what is tapped there.
 */
public abstract class VideoPlayerUi extends PlayerUi implements PlayerOverlayEvents, GustEvents {
    private static final String TAG = VideoPlayerUi.class.getSimpleName();

    // time constants
    public static final long DEFAULT_CONTROLS_DURATION = 300; // 300 millis
    public static final long DEFAULT_CONTROLS_HIDE_TIME = 2000;  // 2 Seconds
    public static final long DPAD_CONTROLS_HIDE_TIME = 7000;  // 7 Seconds

    /*//////////////////////////////////////////////////////////////////////////
    // Views
    //////////////////////////////////////////////////////////////////////////*/

    protected PlayerBinding binding;

    /** What lies on top of the video. */
    @NonNull
    protected final PlayerOverlayState overlay;
    private final Handler controlsVisibilityHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private SurfaceHolderCallback surfaceHolderCallback;
    boolean surfaceIsSetup = false;

    /** Whether there is something to choose from right now, so that the controls have to wait. */
    protected boolean isSomePopupMenuVisible = false;


    /*//////////////////////////////////////////////////////////////////////////
    // Gestures
    //////////////////////////////////////////////////////////////////////////*/

    private GestureDetector gestureDetector;
    private BasePlayerGestureListener playerGestureListener;

    @NonNull
    private final SeekbarPreviewThumbnailHolder seekbarPreviewThumbnailHolder =
            new SeekbarPreviewThumbnailHolder();

    @NonNull
    protected List<StreamSegment> currentChapters = Collections.emptyList();
    @Nullable
    private StreamSegment lastChapterForHaptic = null;

    /** Languages of the captions that come with the video. */
    @NonNull
    private List<String> captionLanguages = Collections.emptyList();
    @Nullable
    private String selectedCaptionLanguage = null;


    /*//////////////////////////////////////////////////////////////////////////
    // Constructor, setup, destroy
    //////////////////////////////////////////////////////////////////////////*/
    //region Constructor, setup, destroy

    protected VideoPlayerUi(@NonNull final Player player,
                            @NonNull final PlayerBinding playerBinding,
                            final boolean isPopup) {
        super(player);
        binding = playerBinding;
        overlay = new PlayerOverlayState(isPopup, this);
        setupFromView();
    }

    public void setupFromView() {
        setupSubtitleView();
        PlayerOverlays.show(binding.controls, overlay);
        initListeners();
        overlay.getGust().setEvents(this);
        playerGestureListener.doubleTapControls(overlay.getGust());
    }

    abstract BasePlayerGestureListener buildGestureListener();

    protected void initListeners() {
        playerGestureListener = buildGestureListener();
        gestureDetector = new GestureDetector(context, playerGestureListener);
        binding.getRoot().setOnTouchListener(playerGestureListener);
    }

    protected void deinitListeners() {
        binding.getRoot().setOnTouchListener(null);
        playerGestureListener = null;
        gestureDetector = null;
    }

    @Override
    public void setupAfterIntent() {
        super.setupAfterIntent();
        binding.getRoot().setVisibility(View.VISIBLE);
        overlay.focusPlayButton();
    }

    @Override
    public void initPlayer() {
        super.initPlayer();
        setupVideoSurfaceIfNeeded();
    }

    public abstract void removeViewFromParent();

    @Override
    public void destroyPlayer() {
        super.destroyPlayer();
        clearVideoSurface();
    }

    @Override
    public void destroy() {
        super.destroy();
        controlsVisibilityHandler.removeCallbacksAndMessages(null);
        binding.endScreen.setImageDrawable(null);
        overlay.getGust().setEvents(null);
        deinitListeners();
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Broadcast receiver
    //////////////////////////////////////////////////////////////////////////*/
    //region Broadcast receiver

    @Override
    public void onBroadcastReceived(final Intent intent) {
        super.onBroadcastReceived(intent);
        if (Intent.ACTION_CONFIGURATION_CHANGED.equals(intent.getAction())) {
            // When the orientation changes, the screen height might be smaller. If the end screen
            // thumbnail is not re-scaled, it can be larger than the current screen height and thus
            // enlarging the whole player. This causes the seekbar to be out of the visible area.
            updateEndScreenThumbnail(player.getThumbnail());
        }
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Thumbnail
    //////////////////////////////////////////////////////////////////////////*/
    //region Thumbnail

    /**
     * Scale the player audio / end screen thumbnail down if necessary.
     * <p>
     * This is necessary when the thumbnail's height is larger than the device's height
     * and thus is enlarging the player's height
     * causing the bottom playback controls to be out of the visible screen.
     * </p>
     */
    @Override
    public void onThumbnailLoaded(@Nullable final Bitmap bitmap) {
        super.onThumbnailLoaded(bitmap);
        updateEndScreenThumbnail(bitmap);
    }

    private void updateEndScreenThumbnail(@Nullable final Bitmap thumbnail) {
        if (thumbnail == null) {
            // remove end screen thumbnail
            binding.endScreen.setImageDrawable(null);
            return;
        }

        final float endScreenHeight = calculateMaxEndScreenThumbnailHeight(thumbnail);
        final Bitmap endScreenBitmap = BitmapCompat.createScaledBitmap(
                thumbnail,
                (int) (thumbnail.getWidth() / (thumbnail.getHeight() / endScreenHeight)),
                (int) endScreenHeight,
                null,
                true);

        if (DEBUG) {
            Log.d(TAG, "Thumbnail - onThumbnailLoaded() called with: "
                    + "currentThumbnail = [" + thumbnail + "], "
                    + thumbnail.getWidth() + "x" + thumbnail.getHeight()
                    + ", scaled end screen height = " + endScreenHeight
                    + ", scaled end screen width = " + endScreenBitmap.getWidth());
        }

        binding.endScreen.setImageBitmap(endScreenBitmap);
    }

    protected abstract float calculateMaxEndScreenThumbnailHeight(@NonNull Bitmap bitmap);
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Progress loop and updates
    //////////////////////////////////////////////////////////////////////////*/
    //region Progress loop and updates

    @Override
    public void onUpdateProgress(final int currentProgress,
                                 final int duration,
                                 final int bufferPercent) {
        overlay.setDurationMs(duration);
        if (player.getCurrentState() != STATE_PAUSED) {
            overlay.showPosition(currentProgress);
        }
        if (player.isLoading() || bufferPercent > 90) {
            overlay.setLoaded(bufferPercent / 100f);
        }
        if (DEBUG && bufferPercent % 20 == 0) { //Limit log
            Log.d(TAG, "notifyProgressUpdateToListeners() called with: "
                    + "isVisible = " + isControlsVisible() + ", "
                    + "currentProgress = [" + currentProgress + "], "
                    + "duration = [" + duration + "], bufferPercent = [" + bufferPercent + "]");
        }
        overlay.setAtLiveEdge(player.isLiveEdge());
    }

    @Override
    public long currentPosition() {
        return player.exoPlayerIsNull() ? overlay.getPositionMs()
                : Math.max(player.getExoPlayer().getCurrentPosition(), 0);
    }

    @Override
    public void onScrubStart() {
        if (DEBUG) {
            Log.d(TAG, "onScrubStart() called");
        }
        if (player.getCurrentState() != STATE_PAUSED_SEEK) {
            player.changeState(STATE_PAUSED_SEEK);
        }

        showControls(0);
    }

    @Override
    public void onScrub(final long ms) {
        overlay.setPreviewPicture(
                seekbarPreviewThumbnailHolder.getBitmapAt((int) ms).orElse(null));

        // Name of the chapter + haptic feedback at chapter boundaries
        final StreamSegment chapter = getChapterAtMs(ms);
        overlay.setPreviewChapter(chapter == null || chapter.getTitle() == null
                ? "" : chapter.getTitle());
        if (chapter != lastChapterForHaptic) {
            lastChapterForHaptic = chapter;
            binding.controls.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    @Override
    public void onScrubEnd(final long ms) {
        if (DEBUG) {
            Log.d(TAG, "onScrubEnd() called with: ms = [" + ms + "]");
        }
        overlay.setPreviewPicture(null);
        if (player.exoPlayerIsNull()) {
            return;
        }

        player.seekTo(ms);
        if (player.getExoPlayer().getDuration() == ms) {
            player.getExoPlayer().play();
        }

        if (player.getCurrentState() == STATE_PAUSED_SEEK) {
            player.changeState(STATE_BUFFERING);
        }
        if (!player.isProgressLoopRunning()) {
            player.startProgressLoop();
        }

        showControlsThenHide();
    }

    /**
     * Returns the chapter active at the given playback position, or {@code null} if
     * {@code currentChapters} is empty.
     *
     * @param positionMs playback position in milliseconds
     * @return the {@link StreamSegment} whose window contains {@code positionMs}
     */
    @Nullable
    private StreamSegment getChapterAtMs(final long positionMs) {
        StreamSegment result = null;
        for (final StreamSegment seg : currentChapters) {
            if (seg.getStartTimeSeconds() * 1000L > positionMs) {
                break;
            }
            result = seg;
        }
        return result;
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Controls showing / hiding
    //////////////////////////////////////////////////////////////////////////*/
    //region Controls showing / hiding

    public boolean isControlsVisible() {
        return overlay.isShown();
    }

    public void showControlsThenHide() {
        if (DEBUG) {
            Log.d(TAG, "showControlsThenHide() called");
        }

        showOrHideButtons();
        showSystemUIPartially();

        final long hideTime = binding.controls.isInTouchMode()
                ? DEFAULT_CONTROLS_HIDE_TIME
                : DPAD_CONTROLS_HIDE_TIME;
        fadeControls(true, DEFAULT_CONTROLS_DURATION,
                () -> hideControls(DEFAULT_CONTROLS_DURATION, hideTime));
    }

    public void showControls(final long duration) {
        if (DEBUG) {
            Log.d(TAG, "showControls() called");
        }
        showOrHideButtons();
        showSystemUIPartially();
        fadeControls(true, duration, null);
    }

    public void hideControls(final long duration, final long delay) {
        if (DEBUG) {
            Log.d(TAG, "hideControls() called with: duration = [" + duration
                    + "], delay = [" + delay + "]");
        }

        showOrHideButtons();

        controlsVisibilityHandler.removeCallbacksAndMessages(null);
        controlsVisibilityHandler.postDelayed(
                () -> fadeControls(false, duration, this::hideSystemUIIfNeeded), delay);
    }

    /**
     * Shows or hides the controls.
     *
     * @param show     whether they are wanted
     * @param duration of the animation, in milliseconds
     * @param after    done once the controls are as wanted, unless something else happens to them
     */
    private void fadeControls(final boolean show, final long duration,
                              @Nullable final Runnable after) {
        controlsVisibilityHandler.removeCallbacksAndMessages(null);
        final boolean isDone = overlay.isShown() == show;
        overlay.fade(show, duration);
        if (after != null) {
            if (isDone) {
                after.run();
            } else {
                controlsVisibilityHandler.postDelayed(after, duration);
            }
        }
    }

    protected void showOrHideButtons() {
        @Nullable final PlayQueue playQueue = player.getPlayQueue();
        if (playQueue == null) {
            return;
        }

        overlay.setHasPrevious(playQueue.getIndex() != 0);
        overlay.setHasNext(playQueue.getIndex() + 1 != playQueue.getStreams().size());
    }

    protected void showSystemUIPartially() {
        // system UI is really changed only by MainPlayerUi, so overridden there
    }

    protected void hideSystemUIIfNeeded() {
        // system UI is really changed only by MainPlayerUi, so overridden there
    }

    protected boolean isAnyListViewOpen() {
        // only MainPlayerUi has list views for the queue and for segments, so overridden there
        return false;
    }

    public boolean isFullscreen() {
        // only MainPlayerUi can be in fullscreen, so overridden there
        return false;
    }

    /**
     * @param action what the button in the middle does from now on
     */
    private void showPlayButton(@NonNull final PlayAction action) {
        overlay.setPlayAction(action);
        overlay.setArePlayButtonsShown(true);
        if (!isAnyListViewOpen()) {
            overlay.focusPlayButton();
        }
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Playback states
    //////////////////////////////////////////////////////////////////////////*/
    //region Playback states

    @Override
    public void onPrepared() {
        super.onPrepared();
        overlay.setDurationMs((int) player.getExoPlayer().getDuration());
        overlay.setSpeed(formatSpeed(player.getPlaybackSpeed()));
    }

    @Override
    public void onBlocked() {
        super.onBlocked();

        // if we are e.g. switching players, hide controls
        hideControls(DEFAULT_CONTROLS_DURATION, 0);

        overlay.setCanScrub(false);
        overlay.setLoading(PlayerLoading.VIDEO);
        animate(binding.surfaceForeground, true, 100);

        overlay.setPlayAction(PlayAction.PLAY);
        overlay.setArePlayButtonsShown(false);
        binding.getRoot().setKeepScreenOn(false);
    }

    @Override
    public void onPlaying() {
        super.onPlaying();

        updateStreamRelatedViews();

        overlay.setCanScrub(true);
        overlay.setLoading(PlayerLoading.NOTHING);
        showPlayButton(PlayAction.PAUSE);
        binding.getRoot().setKeepScreenOn(true);
    }

    @Override
    public void onBuffering() {
        super.onBuffering();
        overlay.setLoading(PlayerLoading.MORE);
        binding.getRoot().setKeepScreenOn(true);
    }

    @Override
    public void onPaused() {
        super.onPaused();

        // Don't let UI elements popup during double tap seeking. This state is entered sometimes
        // during seeking/loading. This if-else check ensures that the controls aren't popping up.
        if (!playerGestureListener.isDoubleTapping()) {
            showControls(400);
            overlay.setLoading(PlayerLoading.NOTHING);
            showPlayButton(PlayAction.PLAY);
        }

        binding.getRoot().setKeepScreenOn(false);
    }

    @Override
    public void onPausedSeek() {
        super.onPausedSeek();
        overlay.setArePlayButtonsShown(false);
        binding.getRoot().setKeepScreenOn(true);
    }

    @Override
    public void onCompleted() {
        super.onCompleted();

        showPlayButton(PlayAction.REPLAY);
        binding.getRoot().setKeepScreenOn(false);

        // When a (short) video ends the elements have to display the correct values - see #6180
        overlay.showPosition(overlay.getDurationMs());

        showControls(500);
        overlay.setLoading(PlayerLoading.NOTHING);
        animate(binding.surfaceForeground, true, 100);
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Other player listeners
    //////////////////////////////////////////////////////////////////////////*/
    //region Other player listeners

    @Override
    public void onPlaybackParametersChanged(@NonNull final PlaybackParameters playbackParameters) {
        super.onPlaybackParametersChanged(playbackParameters);
        overlay.setSpeed(formatSpeed(playbackParameters.speed));
    }

    @Override
    public void onRenderedFirstFrame() {
        super.onRenderedFirstFrame();
        //TODO check if this causes black screen when switching to fullscreen
        animate(binding.surfaceForeground, false, DEFAULT_CONTROLS_DURATION);
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Metadata & stream related views
    //////////////////////////////////////////////////////////////////////////*/
    //region Metadata & stream related views

    @Override
    public void onMetadataChanged(@NonNull final StreamInfo info) {
        super.onMetadataChanged(info);

        updateStreamRelatedViews();

        overlay.setTitle(info.getName());
        overlay.setChannel(info.getUploaderName() == null ? "" : info.getUploaderName());

        this.seekbarPreviewThumbnailHolder.resetFrom(player.getContext(), info.getPreviewFrames());

        // Chapter markers on the timeline
        currentChapters = info.getStreamSegments() != null
                ? info.getStreamSegments() : Collections.emptyList();
        lastChapterForHaptic = null;
        overlay.setMarks(currentChapters.stream()
                .map(segment -> segment.getStartTimeSeconds() * 1000L)
                .filter(start -> start > 0)
                .collect(Collectors.toList()));
    }

    private void updateStreamRelatedViews() {
        player.getCurrentStreamInfo().ifPresent(info -> {
            overlay.setQuality("");
            overlay.setAudioTrack("");

            switch (info.getStreamType()) {
                case AUDIO_STREAM:
                case POST_LIVE_AUDIO_STREAM:
                    binding.surfaceView.setVisibility(View.GONE);
                    binding.endScreen.setVisibility(View.VISIBLE);
                    overlay.setLive(false);
                    break;

                case AUDIO_LIVE_STREAM:
                    binding.surfaceView.setVisibility(View.GONE);
                    binding.endScreen.setVisibility(View.VISIBLE);
                    overlay.setLive(true);
                    break;

                case LIVE_STREAM:
                    binding.surfaceView.setVisibility(View.VISIBLE);
                    binding.endScreen.setVisibility(View.GONE);
                    overlay.setLive(true);
                    break;

                case VIDEO_STREAM:
                case POST_LIVE_STREAM:
                    if (player.getCurrentMetadata() != null
                            && player.getCurrentMetadata().getMaybeQuality().isEmpty()
                            || (info.getVideoStreams().isEmpty()
                            && info.getVideoOnlyStreams().isEmpty())) {
                        break;
                    }

                    showSelectedQuality();
                    showSelectedAudioTrack();
                    binding.surfaceView.setVisibility(View.VISIBLE);
                    // fallthrough
                default:
                    binding.endScreen.setVisibility(View.GONE);
                    overlay.setLive(false);
                    break;
            }

            overlay.setSpeed(formatSpeed(player.getPlaybackSpeed()));
        });
    }

    private void showSelectedQuality() {
        overlay.setQuality(player.getSelectedVideoStream()
                .map(VideoStream::getResolution).orElse(""));
    }

    /** Only shows it if there is more than one. */
    private void showSelectedAudioTrack() {
        overlay.setAudioTrack(getAudioTracks().size() < 2 ? "" : player.getSelectedAudioStream()
                .map(stream -> Localization.audioTrackName(context, stream)).orElse(""));
    }

    @NonNull
    private List<AudioStream> getAudioTracks() {
        return Optional.ofNullable(player.getCurrentMetadata())
                .flatMap(MediaItemTag::getMaybeAudioTrack)
                .map(MediaItemTag.AudioTrack::getAudioStreams)
                .orElse(Collections.emptyList());
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Things to choose from
    //////////////////////////////////////////////////////////////////////////*/
    //region Things to choose from

    /**
     * Shows something to choose from in a way that is possible for this kind of player.
     *
     * @param title    what is to be chosen
     * @param choices  what there is to choose from
     * @param onClosed to be called when the choices are gone, whether something was picked or not
     */
    protected abstract void showChoices(@NonNull String title, @NonNull List<Choice> choices,
                                        @NonNull Runnable onClosed);

    protected abstract void onPlaybackSpeedClicked();

    /**
     * Shows something to choose from. The controls stay as long as it is there.
     *
     * @param title   what is to be chosen
     * @param choices what there is to choose from
     */
    protected void offer(@StringRes final int title, @NonNull final List<Choice> choices) {
        if (choices.isEmpty()) {
            return;
        }
        isSomePopupMenuVisible = true;
        showChoices(context.getString(title), choices, this::onChoicesClosed);
    }

    /**
     * Called when what was offered to choose from is gone.
     */
    protected void onChoicesClosed() {
        isSomePopupMenuVisible = false;
        if (player.isPlaying()) {
            hideControls(DEFAULT_CONTROLS_DURATION, 0);
            hideSystemUIIfNeeded();
        }
    }

    @NonNull
    protected Choice choice(@NonNull final String label, @Nullable final ImageVector icon,
                            final boolean isChosen, @NonNull final Runnable action) {
        return new Choice(label, icon, isChosen, () -> {
            action.run();
            return Unit.INSTANCE;
        });
    }

    private void onQualityClicked() {
        final MediaItemTag.Quality quality = Optional.ofNullable(player.getCurrentMetadata())
                .flatMap(MediaItemTag::getMaybeQuality).orElse(null);
        if (quality == null) {
            return;
        }

        final List<VideoStream> streams = quality.getSortedVideoStreams();
        final int selected = quality.getSelectedVideoStreamIndex();
        final List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < streams.size(); i++) {
            final String resolution = streams.get(i).getResolution();
            final boolean isSelected = i == selected;
            choices.add(choice(MediaFormat.getNameById(streams.get(i).getFormatId()) + " "
                    + resolution, null, isSelected, () -> {
                        if (!isSelected) {
                            player.setPlaybackQuality(resolution);
                            overlay.setQuality(resolution);
                        }
                    }));
        }
        offer(R.string.player_quality, choices);
    }

    protected void onAudioTracksClicked() {
        final MediaItemTag.AudioTrack tracks = Optional.ofNullable(player.getCurrentMetadata())
                .flatMap(MediaItemTag::getMaybeAudioTrack).orElse(null);
        if (tracks == null) {
            return;
        }

        final List<AudioStream> streams = tracks.getAudioStreams();
        final int selected = tracks.getSelectedAudioStreamIndex();
        final List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < streams.size(); i++) {
            final AudioStream stream = streams.get(i);
            final String name = Localization.audioTrackName(context, stream);
            final boolean isSelected = i == selected;
            choices.add(choice(name, null, isSelected, () -> {
                if (!isSelected) {
                    player.setAudioTrack(stream.getAudioTrackId());
                    overlay.setAudioTrack(name);
                }
            }));
        }
        offer(R.string.audio_track, choices);
    }

    private void onCaptionClicked() {
        final List<Choice> choices = new ArrayList<>();
        // Add option for turning off caption
        choices.add(choice(context.getString(R.string.caption_none), null,
                selectedCaptionLanguage == null, () -> {
                    final int textRendererIndex = player.getCaptionRendererIndex();
                    if (textRendererIndex != RENDERER_UNAVAILABLE) {
                        player.getTrackSelector().setParameters(player.getTrackSelector()
                                .buildUponParameters().setRendererDisabled(textRendererIndex,
                                        true));
                    }
                    player.getPrefs().edit()
                            .remove(context.getString(R.string.caption_user_set_key)).apply();
                }));

        // Add all available captions
        for (final String language : captionLanguages) {
            choices.add(choice(String.valueOf(language), null,
                    Objects.equals(language, selectedCaptionLanguage), () -> {
                        if (player.getCaptionRendererIndex() != RENDERER_UNAVAILABLE) {
                            preferCaptions(language);
                            player.getPrefs().edit().putString(context.getString(
                                    R.string.caption_user_set_key), language).apply();
                        }
                    }));
        }
        offer(R.string.local_player_captions, choices);
    }

    private void preferCaptions(final String language) {
        // DefaultTrackSelector will select for text tracks in the following order.
        // When multiple tracks share the same rank, a random track will be chosen.
        // 1. ANY track exactly matching preferred language name
        // 2. ANY track exactly matching preferred language stem
        // 3. ROLE_FLAG_CAPTION track matching preferred language stem
        // 4. ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND track matching preferred language stem
        // This means if a caption track of preferred language is not available,
        // then an auto-generated track of that language will be chosen automatically.
        player.getTrackSelector().setParameters(player.getTrackSelector().buildUponParameters()
                .setPreferredTextLanguages(language, PlayerHelper.captionLanguageStemOf(language))
                .setPreferredTextRoleFlags(C.ROLE_FLAG_CAPTION)
                .setRendererDisabled(player.getCaptionRendererIndex(), false));
    }

    /**
     * Apply caption language from previous user preference.
     */
    private void applyPreferredCaptions() {
        final int textRendererIndex = player.getCaptionRendererIndex();
        if (textRendererIndex == RENDERER_UNAVAILABLE) {
            return;
        }

        // If user prefers to show no caption, then disable the renderer.
        // Otherwise, DefaultTrackSelector may automatically find an available caption
        // and display that.
        final String userPreferredLanguage =
                player.getPrefs().getString(context.getString(R.string.caption_user_set_key), null);
        if (userPreferredLanguage == null) {
            player.getTrackSelector().setParameters(player.getTrackSelector().buildUponParameters()
                    .setRendererDisabled(textRendererIndex, true));
            return;
        }

        // Only set preferred language if it does not match the user preference,
        // otherwise there might be an infinite cycle at onTextTracksChanged.
        final List<String> selectedPreferredLanguages =
                player.getTrackSelector().getParameters().preferredTextLanguages;
        if (!selectedPreferredLanguages.contains(userPreferredLanguage)) {
            preferCaptions(userPreferredLanguage);
        }
    }

    public boolean isSomePopupMenuVisible() {
        return isSomePopupMenuVisible;
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Captions (text tracks)
    //////////////////////////////////////////////////////////////////////////*/
    //region Captions (text tracks)

    @Override
    public void onTextTracksChanged(@NonNull final Tracks currentTracks) {
        super.onTextTracksChanged(currentTracks);

        final boolean trackTypeTextSupported = !currentTracks.containsType(C.TRACK_TYPE_TEXT)
                || currentTracks.isTypeSupported(C.TRACK_TYPE_TEXT, false);
        if (getPlayer().getTrackSelector().getCurrentMappedTrackInfo() == null
                || !trackTypeTextSupported) {
            overlay.setHasCaptions(false);
            return;
        }

        // Extract all loaded languages
        final List<Tracks.Group> textTracks = currentTracks
                .getGroups()
                .stream()
                .filter(trackGroupInfo -> C.TRACK_TYPE_TEXT == trackGroupInfo.getType())
                .collect(Collectors.toList());
        captionLanguages = textTracks.stream()
                .map(Tracks.Group::getMediaTrackGroup)
                .filter(textTrack -> textTrack.length > 0)
                .map(textTrack -> textTrack.getFormat(0).language)
                .collect(Collectors.toList());

        // Find selected text track
        final Optional<Format> selectedTracks = textTracks.stream()
                .filter(Tracks.Group::isSelected)
                .filter(info -> info.getMediaTrackGroup().length >= 1)
                .map(info -> info.getMediaTrackGroup().getFormat(0))
                .findFirst();

        applyPreferredCaptions();
        selectedCaptionLanguage = player.getTrackSelector().getParameters()
                .getRendererDisabled(player.getCaptionRendererIndex())
                ? null : selectedTracks.map(format -> format.language).orElse(null);
        overlay.setAreCaptionsOn(selectedCaptionLanguage != null);
        overlay.setHasCaptions(!captionLanguages.isEmpty());
    }

    @Override
    public void onCues(@NonNull final List<Cue> cues) {
        super.onCues(cues);
        binding.subtitleView.setCues(cues);
    }

    private void setupSubtitleView() {
        setupSubtitleView(PlayerHelper.getCaptionScale(context));
        final CaptionStyleCompat captionStyle = PlayerHelper.getCaptionStyle(context);
        binding.subtitleView.setApplyEmbeddedStyles(captionStyle == CaptionStyleCompat.DEFAULT);
        binding.subtitleView.setStyle(captionStyle);
    }

    /**
     *
     * @param captionScale Value returned by {@link PlayerHelper#getCaptionScale}.
     */
    protected abstract void setupSubtitleView(float captionScale);
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // What is tapped
    //////////////////////////////////////////////////////////////////////////*/
    //region What is tapped

    /**
     * Does what was tapped, and manages the visibility of the controls after that.
     */
    @Override
    public void onControl(@NonNull final PlayerControl control) {
        if (DEBUG) {
            Log.d(TAG, "onControl() called with: control = [" + control + "]");
        }

        handle(control);

        if (player.getCurrentState() == STATE_COMPLETED) {
            return;
        }
        fadeControls(true, DEFAULT_CONTROLS_DURATION, () -> {
            if (player.getCurrentState() == STATE_PLAYING && !isSomePopupMenuVisible) {
                if (control == PlayerControl.PLAY
                        // Hide controls in fullscreen immediately
                        || (control == PlayerControl.FULL_SCREEN && isFullscreen())) {
                    hideControls(0, 0);
                } else {
                    hideControls(DEFAULT_CONTROLS_DURATION, DEFAULT_CONTROLS_HIDE_TIME);
                }
            }
        });
    }

    protected void handle(@NonNull final PlayerControl control) {
        switch (control) {
            case PLAY:
                player.playPause();
                break;
            case PREVIOUS:
                player.playPrevious();
                break;
            case NEXT:
                player.playNext();
                break;
            case QUALITY:
                onQualityClicked();
                break;
            case AUDIO_TRACK:
                onAudioTracksClicked();
                break;
            case SPEED:
                onPlaybackSpeedClicked();
                break;
            case CAPTIONS:
                onCaptionClicked();
                break;
            case LIVE:
                player.seekToDefault();
                break;
            case OPEN_PAGE:
                player.setRecovery();
                NavigationHelper.playOnMainPlayer(context,
                        Objects.requireNonNull(player.getPlayQueue()), true);
                break;
            case CLOSE:
                // set package to this app's package to prevent the intent from being seen outside
                context.sendBroadcast(new Intent(VideoDetailFragment.ACTION_HIDE_MAIN_PLAYER)
                        .setPackage(App.PACKAGE_NAME));
                break;
            default:
                // the others only exist in MainPlayerUi
                break;
        }
    }

    @Override
    public boolean onControlHeld(@NonNull final PlayerControl control) {
        return false;
    }

    public boolean onKeyDown(final int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BACK:
                if (DeviceUtils.isTv(context) && isControlsVisible()) {
                    hideControls(0, 0);
                    return true;
                }
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if ((binding.getRoot().hasFocus() && !binding.controls.hasFocus())
                        || isAnyListViewOpen()) {
                    // do not interfere with focus in playlist and play queue etc.
                    break;
                }

                if (player.getCurrentState() == org.schabi.newpipe.player.Player.STATE_BLOCKED) {
                    return true;
                }

                if (isControlsVisible()) {
                    hideControls(DEFAULT_CONTROLS_DURATION, DPAD_CONTROLS_HIDE_TIME);
                } else {
                    overlay.focusPlayButton();
                    showControlsThenHide();
                    showSystemUIPartially();
                    return true;
                }
                break;
            default:
                break; // ignore other keys
        }

        return false;
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Tapping one side of the video twice
    //////////////////////////////////////////////////////////////////////////*/
    //region Tapping one side of the video twice

    @Override
    public int directionFor(@NonNull final DisplayPortion portion) {
        if (player.exoPlayerIsNull()) {
            // Abort seeking
            playerGestureListener.endMultiDoubleTap();
            return 0;
        }
        if (portion == DisplayPortion.LEFT) {
            // Check if it's possible to rewind
            // Small puffer to eliminate infinite rewind seeking
            return player.getExoPlayer().getCurrentPosition() < 500L ? 0 : -1;
        } else if (portion == DisplayPortion.RIGHT) {
            // Check if it's possible to fast-forward
            return player.getCurrentState() == STATE_COMPLETED
                    || player.getExoPlayer().getCurrentPosition()
                    >= player.getExoPlayer().getDuration() ? 0 : 1;
        }
        /* portion == DisplayPortion.MIDDLE */
        return 0;
    }

    @Override
    public int secondsPerTap() {
        return retrieveSeekDurationFromPreferences(player) / 1000;
    }

    @Override
    public void go(final boolean forward) {
        playerGestureListener.keepInDoubleTapMode();
        if (forward) {
            player.fastForward();
        } else {
            player.fastRewind();
        }
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Video size
    //////////////////////////////////////////////////////////////////////////*/
    //region Video size

    protected void setResizeMode(@AspectRatioFrameLayout.ResizeMode final int resizeMode) {
        binding.surfaceView.setResizeMode(resizeMode);
    }

    @Override
    public void onVideoSizeChanged(@NonNull final VideoSize videoSize) {
        super.onVideoSizeChanged(videoSize);
        // Starting with ExoPlayer 2.19.0, the VideoSize will report a width and height of 0
        // if the renderer is disabled. In that case, we skip updating the aspect ratio.
        if (videoSize.width == 0 || videoSize.height == 0) {
            return;
        }
        binding.surfaceView.setAspectRatio(((float) videoSize.width) / videoSize.height);
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // SurfaceHolderCallback helpers
    //////////////////////////////////////////////////////////////////////////*/
    //region SurfaceHolderCallback helpers

    /**
     * Connects the video surface to the exo player. This can be called anytime without the risk for
     * issues to occur, since the player will run just fine when no surface is connected. Therefore
     * the video surface will be setup only when all of these conditions are true: it is not already
     * setup (this just prevents wasting resources to setup the surface again), there is an exo
     * player, the root view is attached to a parent and the surface view is valid/unreleased (the
     * latter two conditions prevent "The surface has been released" errors). So this function can
     * be called many times and even while the UI is in unready states.
     */
    public void setupVideoSurfaceIfNeeded() {
        if (!surfaceIsSetup && player.getExoPlayer() != null
                && binding.getRoot().getParent() != null) {
            // make sure there is nothing left over from previous calls
            clearVideoSurface();

            surfaceHolderCallback = new SurfaceHolderCallback(context, player.getExoPlayer());
            binding.surfaceView.getHolder().addCallback(surfaceHolderCallback);

            // ensure player is using an unreleased surface, which the surfaceView might not be
            // when starting playback on background or during player switching
            if (binding.surfaceView.getHolder().getSurface().isValid()) {
                // initially set the surface manually otherwise
                // onRenderedFirstFrame() will not be called
                player.getExoPlayer().setVideoSurfaceHolder(binding.surfaceView.getHolder());
            }

            surfaceIsSetup = true;
        }
    }

    private void clearVideoSurface() {
        if (surfaceHolderCallback != null) {
            binding.surfaceView.getHolder().removeCallback(surfaceHolderCallback);
            surfaceHolderCallback.release();
            surfaceHolderCallback = null;
        }
        Optional.ofNullable(player.getExoPlayer()).ifPresent(ExoPlayer::clearVideoSurface);
        surfaceIsSetup = false;
    }
    //endregion


    /*//////////////////////////////////////////////////////////////////////////
    // Getters
    //////////////////////////////////////////////////////////////////////////*/
    //region Getters

    public PlayerBinding getBinding() {
        return binding;
    }

    @NonNull
    public PlayerOverlayState getOverlay() {
        return overlay;
    }

    @NonNull
    protected static WindTunnelIcons icons() {
        return WindTunnelIcons.INSTANCE;
    }

    public GestureDetector getGestureDetector() {
        return gestureDetector;
    }
    //endregion
}
