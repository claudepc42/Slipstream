package org.schabi.newpipe.util.text

import android.content.Context
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.disposables.CompositeDisposable
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.MetaInfo
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.util.Localization

/** What a service wants to tell about a video or a search, for example who pays for a channel. */
object MetaInfoText {
    /** All of it as one text with links, or null if there is nothing or if it is switched off in the settings. */
    @JvmStatic
    fun of(context: Context, infos: List<MetaInfo>?, disposables: CompositeDisposable): CharSequence? {
        val wanted = PreferenceManager.getDefaultSharedPreferences(context).getBoolean(context.getString(R.string.show_meta_info_key), true)
        if (infos.isNullOrEmpty() || !wanted) return null
        return TextLinkifier.linkify(context, Description(html(infos), Description.Type.HTML), null, null, disposables)
    }

    internal fun html(infos: List<MetaInfo>): String = infos.joinToString("<br/><br/>") { info ->
        val title = info.title.orEmpty()
        val links = info.urls.indices.joinToString("<br/><br/>") { "<a href=\"${info.urls[it]}\">${withoutShouting(info.urlTexts[it].trim())}</a>" }
        listOf(if (title.isEmpty()) "" else "<b>$title</b>", info.content.content().trim().removeSuffix("."), links)
            .filter { it.isNotEmpty() }
            .joinToString(Localization.DOT_SEPARATOR)
    }

    private fun withoutShouting(text: String) = if (text.any { it.isLowerCase() }) text else text.lowercase().replaceFirstChar { it.uppercase() }
}
