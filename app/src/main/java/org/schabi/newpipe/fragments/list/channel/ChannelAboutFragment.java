package org.schabi.newpipe.fragments.list.channel;

import static org.schabi.newpipe.extractor.stream.StreamExtractor.UNKNOWN_SUBSCRIBER_COUNT;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.evernote.android.state.State;

import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.fragments.detail.BaseDescriptionFragment;
import org.schabi.newpipe.util.Localization;

import java.util.List;

public class ChannelAboutFragment extends BaseDescriptionFragment {
    @State
    protected ChannelInfo channelInfo;

    ChannelAboutFragment(@NonNull final ChannelInfo channelInfo) {
        this.channelInfo = channelInfo;
    }

    public ChannelAboutFragment() {
        // keep empty constructor for State when resuming fragment from memory
    }

    @NonNull
    @Override
    protected Description getDescription() {
        return Description.of(channelInfo.getDescription(), Description.Type.PLAIN_TEXT);
    }

    @NonNull
    @Override
    protected StreamingService getService() {
        return channelInfo.getService();
    }

    @Override
    protected int getServiceId() {
        return channelInfo.getServiceId();
    }

    @Nullable
    @Override
    protected String getStreamUrl() {
        return null;
    }

    @NonNull
    @Override
    public List<String> getTags() {
        return channelInfo.getTags();
    }

    @Override
    protected void setupMetadata() {
        // There is no upload date available for channels

        if (channelInfo == null) {
            return;
        }

        if (channelInfo.getSubscriberCount() != UNKNOWN_SUBSCRIBER_COUNT) {
            addMetadataItem(false, R.string.metadata_subscribers,
                    Localization.localizeNumber(channelInfo.getSubscriberCount()));
        }

        addImagesMetadataItem(R.string.metadata_avatars,
                channelInfo.getAvatars());
        addImagesMetadataItem(R.string.metadata_banners,
                channelInfo.getBanners());
    }
}
