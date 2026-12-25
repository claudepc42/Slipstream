package org.schabi.newpipe.fragments.list.playlist;

import org.schabi.newpipe.player.playqueue.PlayQueue;

/**
 * A page with a list of videos that can be played, see
 * {@link org.schabi.newpipe.util.PlayButtonHelper}.
 */
public interface PlaylistControlViewHolder {
    PlayQueue getPlayQueue();
}
