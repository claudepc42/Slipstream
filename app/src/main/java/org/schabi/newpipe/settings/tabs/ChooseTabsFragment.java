package org.schabi.newpipe.settings.tabs;

import static org.schabi.newpipe.settings.tabs.Tab.typeFrom;
import static org.schabi.newpipe.util.ServiceHelper.getNameOfServiceById;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.settings.SelectChannelFragment;
import org.schabi.newpipe.settings.SelectFeedGroupFragment;
import org.schabi.newpipe.settings.SelectKioskFragment;
import org.schabi.newpipe.settings.SelectPlaylistFragment;
import org.schabi.newpipe.settings.SortedPageEvents;
import org.schabi.newpipe.settings.SortedPageState;
import org.schabi.newpipe.settings.SortedPages;
import org.schabi.newpipe.windtunnel.Choice;
import org.schabi.newpipe.windtunnel.SignIcons;
import org.schabi.newpipe.windtunnel.SortItem;
import org.schabi.newpipe.windtunnel.TunnelDialogs;

import java.util.ArrayList;
import java.util.List;

import kotlin.Unit;

/** Which tabs there are on the main page, and in which order. */
public class ChooseTabsFragment extends Fragment implements SortedPageEvents {
    private TabsManager tabsManager;
    private SortedPageState page;

    /** Always as long, and in the same order, as the items of the {@link #page}. */
    private final List<Tab> tabList = new ArrayList<>();
    private int lastKey = 0;

    /*//////////////////////////////////////////////////////////////////////////
    // Lifecycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        page = new SortedPageState(getString(R.string.main_page_content),
                getString(R.string.main_page_content_swipe_remove),
                getString(R.string.tab_choose));
        tabsManager = TabsManager.getManager(requireContext());
        updateTabList();
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater, final ViewGroup container,
                             final Bundle savedInstanceState) {
        return SortedPages.create(this, page, false, this);
    }

    @Override
    public void onResume() {
        super.onResume();
        requireActivity().setTitle(R.string.main_page_content);
    }

    @Override
    public void onPause() {
        super.onPause();
        saveChanges();
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Changing the list
    //////////////////////////////////////////////////////////////////////////*/

    private void updateTabList() {
        tabList.clear();
        page.setItems(List.of());
        tabsManager.getTabs().forEach(this::addTab);
    }

    private void saveChanges() {
        tabsManager.saveTabs(tabList);
    }

    @Override
    public void onRestoreDefaults() {
        TunnelDialogs.ask(requireContext(), getString(R.string.restore_defaults),
                getString(R.string.restore_defaults_confirmation), getString(R.string.ok), () -> {
                    tabsManager.resetTabs();
                    updateTabList();
                });
    }

    @Override
    public void onMoved(final int from, final int to) {
        tabList.add(to, tabList.remove(from));

        final List<SortItem> items = new ArrayList<>(page.getItems());
        items.add(to, items.remove(from));
        page.setItems(items);
    }

    @Override
    public void onRemoved(final int index) {
        tabList.remove(index);

        final List<SortItem> items = new ArrayList<>(page.getItems());
        items.remove(index);
        page.setItems(items);

        if (tabList.isEmpty()) {
            addTab(Tab.Type.BLANK.getTab());
        }
    }

    private void addTab(final Tab tab) {
        tabList.add(tab);

        final List<SortItem> items = new ArrayList<>(page.getItems());
        // some tabs can be there more than once, so the tab itself would not do as a key
        items.add(new SortItem(lastKey++, getTabName(tab), "", List.of(),
                tab.getTabIconRes(requireContext()), null));
        page.setItems(items);
    }

    private void addTab(final int tabId) {
        final Tab.Type type = typeFrom(tabId);

        if (type == null) {
            ErrorUtil.showSnackbar(this,
                    new ErrorInfo(new IllegalStateException("Tab id not found: " + tabId),
                            UserAction.SOMETHING_ELSE, "Choosing tabs on settings"));
            return;
        }

        switch (type) {
            case KIOSK:
                final SelectKioskFragment selectKioskFragment = new SelectKioskFragment();
                selectKioskFragment.setOnSelectedListener((serviceId, kioskId, kioskName) ->
                        addTab(new Tab.KioskTab(serviceId, kioskId)));
                selectKioskFragment.show(getParentFragmentManager(), "select_kiosk");
                return;
            case CHANNEL:
                final SelectChannelFragment selectChannelFragment = new SelectChannelFragment();
                selectChannelFragment.setOnSelectedListener((serviceId, url, name) ->
                        addTab(new Tab.ChannelTab(serviceId, url, name)));
                selectChannelFragment.show(getParentFragmentManager(), "select_channel");
                return;
            case PLAYLIST:
                final SelectPlaylistFragment selectPlaylistFragment = new SelectPlaylistFragment();
                selectPlaylistFragment.setOnSelectedListener(
                        new SelectPlaylistFragment.OnSelectedListener() {
                            @Override
                            public void onLocalPlaylistSelected(final long id, final String name) {
                                addTab(new Tab.PlaylistTab(id, name));
                            }

                            @Override
                            public void onRemotePlaylistSelected(
                                    final int serviceId, final String url, final String name) {
                                addTab(new Tab.PlaylistTab(serviceId, url, name));
                            }
                        });
                selectPlaylistFragment.show(getParentFragmentManager(), "select_playlist");
                return;
            case FEEDGROUP:
                final SelectFeedGroupFragment selectFeedGroupFragment =
                        new SelectFeedGroupFragment();
                selectFeedGroupFragment.setOnSelectedListener(
                        (groupId, name, iconId) ->
                                addTab(new Tab.FeedGroupTab(groupId, name, iconId)));
                selectFeedGroupFragment.show(getParentFragmentManager(), "select_feed_group");
                return;
            default:
                addTab(type.getTab());
                break;
        }
    }

    @NonNull
    private String getTabName(@NonNull final Tab tab) {
        final Tab.Type type = typeFrom(tab.getTabId());
        if (type == null) {
            return tab.getTabName(requireContext());
        }

        switch (type) {
            case BLANK:
                return getString(R.string.blank_page_summary);
            case DEFAULT_KIOSK:
                return getString(R.string.default_kiosk_page_summary);
            case KIOSK:
                return getNameOfServiceById(((Tab.KioskTab) tab).getKioskServiceId())
                        + "/" + tab.getTabName(requireContext());
            case CHANNEL:
                return getNameOfServiceById(((Tab.ChannelTab) tab).getChannelServiceId())
                        + "/" + tab.getTabName(requireContext());
            case PLAYLIST:
                final int serviceId = ((Tab.PlaylistTab) tab).getPlaylistServiceId();
                final String serviceName = serviceId == -1
                        ? getString(R.string.local)
                        : getNameOfServiceById(serviceId);
                return serviceName + "/" + tab.getTabName(requireContext());
            case FEEDGROUP:
                return getString(R.string.feed_groups_header_title)
                        + "/" + ((Tab.FeedGroupTab) tab).getFeedGroupName();
            default:
                return tab.getTabName(requireContext());
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // What can be added
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onAdd() {
        final List<Choice> choices = getAvailableTabs();
        if (!choices.isEmpty()) {
            TunnelDialogs.choose(requireContext(), getString(R.string.tab_choose), null, choices);
        }
    }

    @NonNull
    private List<Choice> getAvailableTabs() {
        final List<Choice> choices = new ArrayList<>();
        for (final Tab.Type type : Tab.Type.values()) {
            final Tab tab = type.getTab();
            switch (type) {
                case BLANK:
                    if (!tabList.contains(tab)) {
                        choices.add(toChoice(tab, getString(R.string.blank_page_summary)));
                    }
                    break;
                case KIOSK:
                    choices.add(toChoice(tab, getString(R.string.kiosk_page_summary),
                            R.drawable.ic_whatshot));
                    break;
                case CHANNEL:
                    choices.add(toChoice(tab, getString(R.string.channel_page_summary)));
                    break;
                case DEFAULT_KIOSK:
                    if (!tabList.contains(tab)) {
                        choices.add(toChoice(tab, getString(R.string.default_kiosk_page_summary),
                                R.drawable.ic_whatshot));
                    }
                    break;
                case PLAYLIST:
                    choices.add(toChoice(tab, getString(R.string.playlist_page_summary)));
                    break;
                case FEEDGROUP:
                    choices.add(toChoice(tab, getString(R.string.feed_group_page_summary)));
                    break;
                default:
                    if (!tabList.contains(tab)) {
                        choices.add(toChoice(tab, tab.getTabName(requireContext())));
                    }
                    break;
            }
        }
        return choices;
    }

    @NonNull
    private Choice toChoice(@NonNull final Tab tab, @NonNull final String name) {
        return toChoice(tab, name, tab.getTabIconRes(requireContext()));
    }

    @NonNull
    private Choice toChoice(@NonNull final Tab tab, @NonNull final String name,
                            @DrawableRes final int icon) {
        return new Choice(name, SignIcons.of(icon), false, () -> {
            addTab(tab.getTabId());
            return Unit.INSTANCE;
        });
    }
}
