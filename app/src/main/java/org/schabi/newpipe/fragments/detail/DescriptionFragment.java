package org.schabi.newpipe.fragments.detail;

import static org.schabi.newpipe.extractor.stream.StreamExtractor.NO_AGE_LIMIT;
import static org.schabi.newpipe.util.Localization.getAppLocale;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.evernote.android.state.State;

import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.util.Localization;

import java.util.List;

public class DescriptionFragment extends BaseDescriptionFragment {

    @State
    StreamInfo streamInfo;

    public DescriptionFragment(final StreamInfo streamInfo) {
        this.streamInfo = streamInfo;
    }

    public DescriptionFragment() {
        // keep empty constructor for State when resuming fragment from memory
    }

    @NonNull
    @Override
    protected Description getDescription() {
        return streamInfo.getDescription() != null ? streamInfo.getDescription()
                : Description.EMPTY_DESCRIPTION;
    }

    @NonNull
    @Override
    protected StreamingService getService() {
        return streamInfo.getService();
    }

    @Override
    protected int getServiceId() {
        return streamInfo.getServiceId();
    }

    @NonNull
    @Override
    protected String getStreamUrl() {
        return streamInfo.getUrl();
    }

    @NonNull
    @Override
    public List<String> getTags() {
        return streamInfo.getTags();
    }

    @Override
    protected void setupMetadata() {
        page.setDate(streamInfo == null || streamInfo.getUploadDate() == null ? ""
                : Localization.localizeUploadDate(activity,
                streamInfo.getUploadDate().offsetDateTime()));

        if (streamInfo == null) {
            return;
        }

        addMetadataItem(false, R.string.metadata_category,
                streamInfo.getCategory());

        addMetadataItem(false, R.string.metadata_licence,
                streamInfo.getLicence());

        addPrivacyMetadataItem();

        if (streamInfo.getAgeLimit() != NO_AGE_LIMIT) {
            addMetadataItem(false, R.string.metadata_age_limit,
                    String.valueOf(streamInfo.getAgeLimit()));
        }

        if (streamInfo.getLanguageInfo() != null) {
            addMetadataItem(false, R.string.metadata_language,
                    streamInfo.getLanguageInfo().getDisplayLanguage(getAppLocale()));
        }

        addMetadataItem(true, R.string.metadata_support,
                streamInfo.getSupportInfo());
        addMetadataItem(true, R.string.metadata_host,
                streamInfo.getHost());

        addImagesMetadataItem(R.string.metadata_thumbnails,
                streamInfo.getThumbnails());
        addImagesMetadataItem(R.string.metadata_uploader_avatars,
                streamInfo.getUploaderAvatars());
        addImagesMetadataItem(R.string.metadata_subchannel_avatars,
                streamInfo.getSubChannelAvatars());
    }

    private void addPrivacyMetadataItem() {
        if (streamInfo.getPrivacy() != null) {
            @StringRes final int contentRes;
            switch (streamInfo.getPrivacy()) {
                case PUBLIC:
                    contentRes = R.string.metadata_privacy_public;
                    break;
                case UNLISTED:
                    contentRes = R.string.metadata_privacy_unlisted;
                    break;
                case PRIVATE:
                    contentRes = R.string.metadata_privacy_private;
                    break;
                case INTERNAL:
                    contentRes = R.string.metadata_privacy_internal;
                    break;
                case OTHER:
                default:
                    contentRes = 0;
                    break;
            }

            if (contentRes != 0) {
                addMetadataItem(false, R.string.metadata_privacy,
                        getString(contentRes));
            }
        }
    }
}
