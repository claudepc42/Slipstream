package org.schabi.newpipe.fragments.detail;

import static org.schabi.newpipe.extractor.utils.Utils.isBlank;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import org.schabi.newpipe.BaseFragment;
import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.external_communication.ShareUtils;
import org.schabi.newpipe.util.image.ImageStrategy;
import org.schabi.newpipe.util.text.TextLinkifier;

import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public abstract class BaseDescriptionFragment extends BaseFragment implements DescriptionEvents {
    private final CompositeDisposable descriptionDisposables = new CompositeDisposable();
    protected final DescriptionPageState page = new DescriptionPageState();

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        page.setFacts(List.of());
        setupDescription();
        setupMetadata();
        page.setTags(getTags().stream().sorted(String.CASE_INSENSITIVE_ORDER).distinct()
                .collect(Collectors.toList()));
        return DescriptionPages.create(this, page, this);
    }

    @Override
    public void onDestroy() {
        descriptionDisposables.clear();
        super.onDestroy();
    }

    /**
     * Get the description to display.
     * @return description object, if available
     */
    @NonNull
    protected abstract Description getDescription();

    /**
     * Get the streaming service. Used for generating description links.
     * @return streaming service
     */
    @NonNull
    protected abstract StreamingService getService();

    /**
     * Get the streaming service ID. Used for tag links.
     * @return service ID
     */
    protected abstract int getServiceId();

    /**
     * Get the URL of the described video or audio, used to generate description links.
     * @return stream URL
     */
    @Nullable
    protected abstract String getStreamUrl();

    /**
     * Get the list of tags to display below the description.
     * @return tag list
     */
    @NonNull
    public abstract List<String> getTags();

    /**
     * Add additional metadata to display.
     */
    protected abstract void setupMetadata();

    private void setupDescription() {
        final Description description = getDescription();
        if (Description.EMPTY_DESCRIPTION.equals(description)) {
            page.setText(null);
            return;
        }
        // finding the links in a long text takes a moment
        final Context context = requireContext();
        descriptionDisposables.add(Single.fromCallable(() -> TextLinkifier.linkify(context,
                        description, getService(), getStreamUrl(), descriptionDisposables))
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(page::setText, throwable -> page.setText(description.content())));
    }

    /**
     * @param linkifyContent whether there may be links in it
     * @param type           what it is about
     * @param content        nothing is added if this is blank
     */
    protected void addMetadataItem(final boolean linkifyContent,
                                   @StringRes final int type,
                                   @Nullable final String content) {
        if (isBlank(content)) {
            return;
        }
        final CharSequence value = linkifyContent ? TextLinkifier.linkify(requireContext(),
                Description.of(content, Description.Type.PLAIN_TEXT), null, null,
                descriptionDisposables) : content;
        page.add(new Fact(getString(type), value,
                () -> ShareUtils.copyToClipboard(requireContext(), content)));
    }

    private String imageSizeToText(final int heightOrWidth) {
        if (heightOrWidth < 0) {
            return getString(R.string.question_mark);
        } else {
            return String.valueOf(heightOrWidth);
        }
    }

    protected void addImagesMetadataItem(@StringRes final int type,
                                         final List<Image> images) {
        final String preferredImageUrl = ImageStrategy.choosePreferredImage(images);
        if (preferredImageUrl == null) {
            return; // null will be returned in case there is no image
        }

        final SpannableStringBuilder urls = new SpannableStringBuilder();
        for (final Image image : images) {
            if (urls.length() != 0) {
                urls.append(", ");
            }
            final int entryBegin = urls.length();

            if (image.getHeight() != Image.HEIGHT_UNKNOWN
                    || image.getWidth() != Image.WIDTH_UNKNOWN
                    // if even the resolution level is unknown, ?x? will be shown
                    || image.getEstimatedResolutionLevel() == Image.ResolutionLevel.UNKNOWN) {
                urls.append(imageSizeToText(image.getWidth()));
                urls.append('x');
                urls.append(imageSizeToText(image.getHeight()));
            } else {
                switch (image.getEstimatedResolutionLevel()) {
                    case LOW -> urls.append(getString(R.string.image_quality_low));
                    case MEDIUM -> urls.append(getString(R.string.image_quality_medium));
                    case HIGH -> urls.append(getString(R.string.image_quality_high));
                    default -> {
                        // unreachable, Image.ResolutionLevel.UNKNOWN is already filtered out
                    }
                }
            }

            urls.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull final View widget) {
                    ShareUtils.openUrlInBrowser(requireContext(), image.getUrl());
                }
            }, entryBegin, urls.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            if (preferredImageUrl.equals(image.getUrl())) {
                urls.setSpan(new StyleSpan(Typeface.BOLD), entryBegin, urls.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        page.add(new Fact(getString(type), urls,
                () -> ShareUtils.copyToClipboard(requireContext(), preferredImageUrl)));
    }

    @Override
    public void onTag(@NonNull final String tag) {
        if (getParentFragment() != null) {
            NavigationHelper.openSearchFragment(getParentFragment().getParentFragmentManager(),
                    getServiceId(), tag);
        }
    }

    @Override
    public void onTagHeld(@NonNull final String tag) {
        ShareUtils.copyToClipboard(requireContext(), tag);
    }
}
