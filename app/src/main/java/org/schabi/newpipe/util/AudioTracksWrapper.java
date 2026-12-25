package org.schabi.newpipe.util;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.util.StreamItemAdapter.StreamInfoWrapper;

import java.io.Serializable;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Groups of {@link AudioStream}s (audio tracks).
 */
public class AudioTracksWrapper implements Serializable {
    private final List<StreamInfoWrapper<AudioStream>> tracksList;

    public AudioTracksWrapper(@NonNull final List<List<AudioStream>> groupedAudioStreams,
                              @Nullable final Context context) {
        this.tracksList = groupedAudioStreams.stream().map(streams ->
                new StreamInfoWrapper<>(streams, context)).collect(Collectors.toList());
    }

    public List<StreamInfoWrapper<AudioStream>> getTracksList() {
        return tracksList;
    }

    public int size() {
        return tracksList.size();
    }
}
