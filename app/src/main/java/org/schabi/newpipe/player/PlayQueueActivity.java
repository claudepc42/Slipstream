package org.schabi.newpipe.player;

import static org.schabi.newpipe.player.helper.PlayerHelper.formatSpeed;
import static org.schabi.newpipe.player.helper.PlayerHelper.retrieveSeekDurationFromPreferences;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.compose.ui.graphics.vector.ImageVector;

import com.google.android.exoplayer2.PlaybackParameters;

import org.schabi.newpipe.QueueItemMenu;
import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.local.dialog.PlaylistDialog;
import org.schabi.newpipe.player.event.PlayerEventListener;
import org.schabi.newpipe.player.helper.PlaybackParameterDialog;
import org.schabi.newpipe.player.mediaitem.MediaItemTag;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.player.playqueue.PlayQueueItem;
import org.schabi.newpipe.player.ui.PlayAction;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.PermissionHelper;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.windtunnel.Choice;
import org.schabi.newpipe.windtunnel.OverlaySheets;
import org.schabi.newpipe.windtunnel.SystemBars;
import org.schabi.newpipe.windtunnel.WindTunnelIcons;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import kotlin.Unit;

/**
 * The page of the play queue. What it looks like is up to {@link QueuePageKt#QueueScreen}.
 */
public final class PlayQueueActivity extends AppCompatActivity
        implements PlayerEventListener, QueuePageEvents, PlaybackParameterDialog.Callback {

    private static final String TAG = PlayQueueActivity.class.getSimpleName();

    private Player player;

    private boolean serviceBound;
    private ServiceConnection serviceConnection;

    private final QueuePageState page = new QueuePageState(new SeekClock(this::seekTo));

    ////////////////////////////////////////////////////////////////////////////
    // Activity Lifecycle
    ////////////////////////////////////////////////////////////////////////////

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        ThemeHelper.setTheme(this);
        SystemBars.clear(this);
        super.onCreate(savedInstanceState);

        setContentView(QueuePages.create(this, page, this));

        serviceConnection = getServiceConnection();
        bind();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        OverlaySheets.forget(this);
        unbind();
    }

    ////////////////////////////////////////////////////////////////////////////
    // Service Connection
    ////////////////////////////////////////////////////////////////////////////

    private void bind() {
        // Note: this code should not really exist, and PlayerHolder should be used instead, but
        // it will be rewritten when NewPlayer will replace the current player.
        final Intent bindIntent = new Intent(this, PlayerService.class);
        bindIntent.setAction(PlayerService.BIND_PLAYER_HOLDER_ACTION);
        final boolean success = bindService(bindIntent, serviceConnection, BIND_AUTO_CREATE);
        if (!success) {
            unbindService(serviceConnection);
        }
        serviceBound = success;
    }

    private void unbind() {
        if (serviceBound) {
            unbindService(serviceConnection);
            serviceBound = false;
            if (player != null) {
                player.removeActivityListener(this);
            }

            onQueueUpdate(null);
            player = null;
        }
    }

    private ServiceConnection getServiceConnection() {
        return new ServiceConnection() {
            @Override
            public void onServiceDisconnected(final ComponentName name) {
                Log.d(TAG, "Player service is disconnected");
            }

            @Override
            public void onServiceConnected(final ComponentName name, final IBinder service) {
                Log.d(TAG, "Player service is connected");

                if (service instanceof PlayerService.LocalBinder) {
                    player = ((PlayerService.LocalBinder) service).getService().getPlayer();
                }

                if (player == null || player.getPlayQueue() == null || player.exoPlayerIsNull()) {
                    unbind();
                } else {
                    page.setSkipSeconds(retrieveSeekDurationFromPreferences(player) / 1000);
                    onQueueUpdate(player.getPlayQueue());
                    player.setActivityListener(PlayQueueActivity.this);
                }
            }
        };
    }

    ////////////////////////////////////////////////////////////////////////////
    // What the page asks for
    ////////////////////////////////////////////////////////////////////////////

    private void seekTo(final long ms) {
        if (player != null) {
            player.seekTo(ms);
        }
    }

    @Override
    public void onBack() {
        finish();
    }

    @Override
    public void onPicked(@NonNull final PlayQueueItem item) {
        if (player != null) {
            player.selectQueueItem(item);
        }
    }

    @Override
    public void onHeld(@NonNull final PlayQueueItem item) {
        if (player != null && player.getPlayQueue().indexOf(item) != -1) {
            QueueItemMenu.show(this, player.getPlayQueue(), item, false,
                    getSupportFragmentManager());
        }
    }

    @Override
    public void onRepeat() {
        if (player != null) {
            player.cycleNextRepeatMode();
        }
    }

    @Override
    public void onPrevious() {
        if (player != null) {
            player.playPrevious();
        }
    }

    @Override
    public void onRewind() {
        if (player != null) {
            player.fastRewind();
        }
    }

    @Override
    public void onPlayPause() {
        if (player != null) {
            player.playPause();
        }
    }

    @Override
    public void onForward() {
        if (player != null) {
            player.fastForward();
        }
    }

    @Override
    public void onNext() {
        if (player != null) {
            player.playNext();
        }
    }

    @Override
    public void onShuffle() {
        if (player != null) {
            player.toggleShuffleModeEnabled();
        }
    }

    @Override
    public void onLive() {
        if (player != null) {
            player.seekToDefault();
        }
    }

    @Override
    public void onMute() {
        if (player != null) {
            player.toggleMute();
        }
    }

    @NonNull
    @Override
    public List<Choice> menu() {
        final List<Choice> choices = new ArrayList<>();
        final WindTunnelIcons icons = WindTunnelIcons.INSTANCE;
        if (player != null) {
            choices.add(choice(getString(R.string.local_player_speed,
                            formatSpeed(player.getPlaybackSpeed()).replace("x", "")),
                    icons.getSpeed(), this::openPlaybackParameterDialog));
            if (getAudioTracks().map(tracks -> tracks.getAudioStreams().size()).orElse(0) > 1) {
                final String name = player.getSelectedAudioStream()
                        .map(stream -> Localization.audioTrackName(this, stream)).orElse("");
                choices.add(choice(getString(R.string.play_queue_audio_track, name),
                        icons.getMusic(), this::chooseAudioTrack));
            }
            choices.add(choice(R.string.add_to_playlist, icons.getPlaylist(), () ->
                    PlaylistDialog.showForPlayQueue(player, getSupportFragmentManager())));
            choices.add(choice(R.string.switch_to_main, icons.getFilm(), () -> {
                player.setRecovery();
                NavigationHelper.playOnMainPlayer(this, player.getPlayQueue(), true);
            }));
            if (!player.popupPlayerSelected()) {
                choices.add(choice(R.string.switch_to_popup, icons.getPopOut(), () -> {
                    if (PermissionHelper.isPopupEnabledElseAsk(this)) {
                        player.setRecovery();
                        NavigationHelper.playOnPopupPlayer(this, player.getPlayQueue(), true);
                    }
                }));
            }
            if (!player.audioPlayerSelected()) {
                choices.add(choice(R.string.switch_to_background, icons.getSound(), () -> {
                    player.setRecovery();
                    NavigationHelper.playOnBackgroundPlayer(this, player.getPlayQueue(), true);
                }));
            }
        }
        choices.add(new Choice(getString(R.string.play_queue_audio_settings), icons.getVolume(),
                false, () -> {
            startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));
            return Unit.INSTANCE;
        }));
        choices.add(new Choice(getString(R.string.settings), icons.getSettings(), false, () -> {
            NavigationHelper.openSettings(this);
            return Unit.INSTANCE;
        }));
        return choices;
    }

    @NonNull
    private Choice choice(@StringRes final int label, @NonNull final ImageVector icon,
                          @NonNull final Runnable action) {
        return choice(getString(label), icon, action);
    }

    // The player may have gone while the menu was open, so that is looked at again.
    @NonNull
    private Choice choice(@NonNull final String label, @NonNull final ImageVector icon,
                          @NonNull final Runnable action) {
        return new Choice(label, icon, false, () -> {
            if (player != null) {
                action.run();
            }
            return Unit.INSTANCE;
        });
    }

    ////////////////////////////////////////////////////////////////////////////
    // Playback Parameters
    ////////////////////////////////////////////////////////////////////////////

    private void openPlaybackParameterDialog() {
        PlaybackParameterDialog.newInstance(player.getPlaybackSpeed(), player.getPlaybackPitch(),
                player.getPlaybackSkipSilence(), this).show(getSupportFragmentManager(), TAG);
    }

    @Override
    public void onPlaybackParameterChanged(final float playbackTempo, final float playbackPitch,
                                           final boolean playbackSkipSilence) {
        if (player != null) {
            player.setPlaybackParameters(playbackTempo, playbackPitch, playbackSkipSilence);
        }
    }

    ////////////////////////////////////////////////////////////////////////////
    // Binding Service Listener
    ////////////////////////////////////////////////////////////////////////////

    @Override
    public void onQueueUpdate(@Nullable final PlayQueue queue) {
        page.show(queue);
    }

    @Override
    public void onPlaybackUpdate(final int state, final int repeatMode, final boolean shuffled,
                                 final PlaybackParameters parameters) {
        switch (state) {
            case Player.STATE_PAUSED:
                page.setPlayAction(PlayAction.PLAY);
                page.setLoading(false);
                break;
            case Player.STATE_PLAYING:
                page.setPlayAction(PlayAction.PAUSE);
                page.setLoading(false);
                break;
            case Player.STATE_COMPLETED:
                page.setPlayAction(PlayAction.REPLAY);
                page.setLoading(false);
                break;
            default:
                page.setLoading(true);
                break;
        }
        page.setRepeatMode(repeatMode);
        page.setShuffled(shuffled);
        page.setMuted(player != null && player.isMuted());
    }

    @Override
    public void onProgressUpdate(final int currentProgress, final int duration,
                                 final int bufferPercent) {
        page.getClock().setLoaded(bufferPercent / 100f);
        page.getClock().setDurationMs(duration);
        page.getClock().showPosition(currentProgress);
        page.setAtLiveEdge(player != null && player.isLiveEdge());
    }

    @Override
    public void onMetadataUpdate(final StreamInfo info, final PlayQueue queue) {
        if (info != null) {
            page.setTitle(info.getName());
            page.setArtist(info.getUploaderName() == null ? "" : info.getUploaderName());
            page.setLive(info.getStreamType() == StreamType.LIVE_STREAM
                    || info.getStreamType() == StreamType.AUDIO_LIVE_STREAM);
        }
    }

    @Override
    public void onServiceStopped() {
        unbind();
        finish();
    }

    ////////////////////////////////////////////////////////////////////////////
    // Audio tracks
    ////////////////////////////////////////////////////////////////////////////

    @Override
    public void onAudioTrackUpdate() {
        // the menu looks for them when it is opened
    }

    @NonNull
    private Optional<MediaItemTag.AudioTrack> getAudioTracks() {
        return Optional.ofNullable(player)
                .map(Player::getCurrentMetadata)
                .flatMap(MediaItemTag::getMaybeAudioTrack);
    }

    private void chooseAudioTrack() {
        getAudioTracks().ifPresent(tracks -> {
            final List<AudioStream> streams = tracks.getAudioStreams();
            final List<Choice> choices = new ArrayList<>();
            for (int i = 0; i < streams.size(); i++) {
                final AudioStream stream = streams.get(i);
                final boolean isSelected = i == tracks.getSelectedAudioStreamIndex();
                choices.add(new Choice(Localization.audioTrackName(this, stream), null,
                        isSelected, () -> {
                            if (player != null && !isSelected) {
                                player.setAudioTrack(stream.getAudioTrackId());
                            }
                            return Unit.INSTANCE;
                        }));
            }
            OverlaySheets.choose(this, getString(R.string.audio_track), null, choices, null);
        });
    }
}
