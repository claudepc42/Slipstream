package org.schabi.newpipe.windtunnel

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import com.google.android.exoplayer2.ui.R as PlayerR
import org.schabi.newpipe.R

/**
 * Line icons for things that are known by a picture from the resources: channel groups, kiosks,
 * tabs, and the buttons of the notification.
 */
object SignIcons {
    private val icons: Map<Int, ImageVector> by lazy {
        mapOf(
            // channel groups
            R.drawable.ic_asterisk to WindTunnelIcons.Asterisk,
            R.drawable.ic_music_note to WindTunnelIcons.Music,
            R.drawable.ic_school to WindTunnelIcons.School,
            R.drawable.ic_fitness_center to WindTunnelIcons.Dumbbell,
            R.drawable.ic_telescope to WindTunnelIcons.Planet,
            R.drawable.ic_computer to WindTunnelIcons.Laptop,
            R.drawable.ic_videogame_asset to WindTunnelIcons.Gamepad,
            R.drawable.ic_directions_bike to WindTunnelIcons.Bike,
            R.drawable.ic_campaign to WindTunnelIcons.Megaphone,
            R.drawable.ic_favorite to WindTunnelIcons.Heart,
            R.drawable.ic_directions_car to WindTunnelIcons.Car,
            R.drawable.ic_motorcycle to WindTunnelIcons.Motorcycle,
            R.drawable.ic_trending_up to WindTunnelIcons.Trend,
            R.drawable.ic_movie to WindTunnelIcons.Clapper,
            R.drawable.ic_backup to WindTunnelIcons.Backup,
            R.drawable.ic_palette to WindTunnelIcons.Palette,
            R.drawable.ic_person to WindTunnelIcons.Person,
            R.drawable.ic_people to WindTunnelIcons.People,
            R.drawable.ic_attach_money to WindTunnelIcons.Money,
            R.drawable.ic_child_care to WindTunnelIcons.Baby,
            R.drawable.ic_fastfood to WindTunnelIcons.Burger,
            R.drawable.ic_insert_emoticon to WindTunnelIcons.Smile,
            R.drawable.ic_explore to WindTunnelIcons.Compass,
            R.drawable.ic_restaurant to WindTunnelIcons.Cutlery,
            R.drawable.ic_mic to WindTunnelIcons.Microphone,
            R.drawable.ic_headset to WindTunnelIcons.Sound,
            R.drawable.ic_radio to WindTunnelIcons.Radio,
            R.drawable.ic_shopping_cart to WindTunnelIcons.Cart,
            R.drawable.ic_watch_later to WindTunnelIcons.Clock,
            R.drawable.ic_work to WindTunnelIcons.Briefcase,
            R.drawable.ic_whatshot to WindTunnelIcons.Fire,
            R.drawable.ic_tv to WindTunnelIcons.Tv,
            R.drawable.ic_bookmark to WindTunnelIcons.Bookmark,
            R.drawable.ic_pets to WindTunnelIcons.Paw,
            R.drawable.ic_public to WindTunnelIcons.Globe,
            R.drawable.ic_stars to WindTunnelIcons.Star,
            R.drawable.ic_wb_sunny to WindTunnelIcons.Light,
            R.drawable.ic_rss_feed to WindTunnelIcons.Feed,
            R.drawable.ic_subscriptions to WindTunnelIcons.Channels,
            // kiosks, services and tabs
            R.drawable.ic_home to WindTunnelIcons.Home,
            R.drawable.ic_add_circle_outline to WindTunnelIcons.New,
            R.drawable.ic_thumb_up to WindTunnelIcons.ThumbUp,
            R.drawable.ic_live_tv to WindTunnelIcons.LiveTv,
            R.drawable.ic_podcasts to WindTunnelIcons.Podcast,
            R.drawable.ic_smart_display to WindTunnelIcons.Film,
            R.drawable.ic_cloud to WindTunnelIcons.Cloud,
            R.drawable.ic_crop_portrait to WindTunnelIcons.Blank,
            R.drawable.ic_history to WindTunnelIcons.History,
            R.drawable.ic_playlist_play to WindTunnelIcons.Playlist,
            R.drawable.ic_add to WindTunnelIcons.Add,
            // the notification
            PlayerR.drawable.exo_icon_previous to WindTunnelIcons.PreviousMark,
            PlayerR.drawable.exo_icon_next to WindTunnelIcons.NextMark,
            PlayerR.drawable.exo_icon_rewind to WindTunnelIcons.Rewind,
            PlayerR.drawable.exo_icon_fastforward to WindTunnelIcons.Forward,
            PlayerR.drawable.exo_icon_repeat_all to WindTunnelIcons.Repeat,
            PlayerR.drawable.exo_icon_shuffle_on to WindTunnelIcons.Shuffle,
            R.drawable.ic_pause to WindTunnelIcons.Pause,
            R.drawable.ic_hourglass_top to WindTunnelIcons.Hourglass,
            R.drawable.ic_close to WindTunnelIcons.Close
        )
    }

    /** @return null for pictures without a counterpart, for example the signs of some services */
    @JvmStatic
    fun of(@DrawableRes drawable: Int): ImageVector? = icons[drawable]
}

/** The line icon for a picture from the resources, or that picture itself. Nothing for 0. */
@Composable
fun SignIcon(@DrawableRes drawable: Int, modifier: Modifier = Modifier, tint: Color = WindTunnel.Milk) {
    val icon = SignIcons.of(drawable)
    if (icon != null) {
        Icon(icon, null, modifier, tint)
    } else if (drawable != 0) {
        Icon(painterResource(drawable), null, modifier, tint)
    }
}
