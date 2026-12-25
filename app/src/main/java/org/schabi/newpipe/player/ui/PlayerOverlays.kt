package org.schabi.newpipe.player.ui

import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import org.schabi.newpipe.windtunnel.WindTunnelOnVideo
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** Connects [PlayerOverlay] to the views of the player. */
object PlayerOverlays {
    @JvmStatic
    fun show(view: ComposeView, overlay: PlayerOverlayState) = view.setContent { WindTunnelTheme(WindTunnelOnVideo) { PlayerOverlay(overlay) } }

    /** To be called before [root] becomes a window of its own, outside of any activity. */
    @JvmStatic
    fun enterWindow(root: View) {
        val owner = WindowOwner()
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)
    }

    /** From here on [root] belongs to an activity again, which looks after it. */
    @JvmStatic
    fun leaveWindow(root: View) {
        root.setViewTreeLifecycleOwner(null)
        root.setViewTreeSavedStateRegistryOwner(null)
    }

    /** Compose wants to know whether what it draws can be seen. A popup always can. */
    private class WindowOwner : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }
    }
}
