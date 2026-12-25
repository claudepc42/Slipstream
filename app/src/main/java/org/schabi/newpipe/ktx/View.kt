@file:JvmName("ViewUtils")

package org.schabi.newpipe.ktx

import android.view.View
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator

/**
 * Fades a view in or out.
 *
 * @param isShown   whether it is there in the end
 * @param duration  how long that takes, in milliseconds
 * @param execOnEnd will be executed when it is done, unless something else happens to the view first
 */
@JvmOverloads
fun View.animate(isShown: Boolean, duration: Long, execOnEnd: Runnable? = null) {
    animate().setListener(null).cancel()
    if (isVisible == isShown) {
        alpha = if (isShown) 1f else 0f
        execOnEnd?.run()
        return
    }
    if (isShown) alpha = 0f
    isVisible = true
    animate().setInterpolator(FastOutSlowInInterpolator()).alpha(if (isShown) 1f else 0f).setDuration(duration).withEndAction {
        isVisible = isShown
        execOnEnd?.run()
    }
}
