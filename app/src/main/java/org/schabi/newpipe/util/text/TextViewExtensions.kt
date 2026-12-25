package org.schabi.newpipe.util.text

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.core.text.parseAsHtml
import androidx.core.text.toHtml
import androidx.core.text.toSpanned

/**
 * Gets text from string resource with [id] while preserving styling and allowing string format value substitution of [formatArgs]
 */
fun Resources.getText(@StringRes id: Int, vararg formatArgs: Any?): CharSequence = getText(id).toSpanned().toHtml().format(*formatArgs).parseAsHtml()
