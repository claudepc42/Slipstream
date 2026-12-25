package org.schabi.newpipe.fragments.detail;

import static com.google.android.exoplayer2.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW;
import static com.google.android.exoplayer2.PlaybackException.ERROR_CODE_DECODING_FAILED;
import static com.google.android.exoplayer2.PlaybackException.ERROR_CODE_UNSPECIFIED;

import android.content.Context;
import android.util.Log;
import android.util.Pair;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.PlaybackException;

import org.schabi.newpipe.player.Player;
import org.schabi.newpipe.windtunnel.Choice;
import org.schabi.newpipe.windtunnel.TunnelDialogs;

import java.io.IOException;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import kotlin.Unit;

/**
 * Outsourced logic for crashing the player in the {@link VideoDetailFragment}.
 */
public final class VideoDetailPlayerCrasher {

    // This has to be <= 23 chars on devices running Android 7 or lower (API <= 25)
    // or it fails with an IllegalArgumentException
    // https://stackoverflow.com/a/54744028
    private static final String TAG = "VideoDetPlayerCrasher";

    private static final String DEFAULT_MSG = "Dummy";

    private static final List<Pair<String, Supplier<ExoPlaybackException>>>
            AVAILABLE_EXCEPTION_TYPES = List.of(
                    new Pair<>("Source", () -> ExoPlaybackException.createForSource(
                            new IOException(DEFAULT_MSG),
                            ERROR_CODE_BEHIND_LIVE_WINDOW
                    )),
                    new Pair<>("Renderer", () -> ExoPlaybackException.createForRenderer(
                            new Exception(DEFAULT_MSG),
                            "Dummy renderer",
                            0,
                            null,
                            C.FORMAT_HANDLED,
                            /*isRecoverable=*/false,
                            ERROR_CODE_DECODING_FAILED
                    )),
                    new Pair<>("Unexpected", () -> ExoPlaybackException.createForUnexpected(
                            new RuntimeException(DEFAULT_MSG),
                            ERROR_CODE_UNSPECIFIED
                    )),
                    new Pair<>("Remote", () -> ExoPlaybackException.createForRemote(DEFAULT_MSG))
            );

    private VideoDetailPlayerCrasher() {
        // No impls
    }

    public static void onCrashThePlayer(
            @NonNull final Context context,
            @Nullable final Player player
    ) {
        if (player == null) {
            Log.d(TAG, "Player is not available");
            Toast.makeText(context, "Player is not available", Toast.LENGTH_SHORT)
                    .show();

            return;
        }

        final List<Choice> choices = AVAILABLE_EXCEPTION_TYPES.stream()
                .map(entry -> new Choice(entry.first, null, false, () -> {
                    tryCrashPlayerWith(player, entry.second.get());
                    return Unit.INSTANCE;
                }))
                .collect(Collectors.toList());
        TunnelDialogs.choose(context, "Choose an exception", null, choices);
    }

    /**
     * Note that this method does not crash the underlying exoplayer directly (it's not possible).
     * It simply supplies a Exception to {@link Player#onPlayerError(PlaybackException)}.
     * @param player
     * @param exception
     */
    private static void tryCrashPlayerWith(
            @NonNull final Player player,
            @NonNull final ExoPlaybackException exception
    ) {
        Log.d(TAG, "Crashing the player using player.onPlayerError(ex)");
        try {
            player.onPlayerError(exception);
        } catch (final Exception exPlayer) {
            Log.e(TAG,
                    "Run into an exception while crashing the player:",
                    exPlayer);
        }
    }
}
