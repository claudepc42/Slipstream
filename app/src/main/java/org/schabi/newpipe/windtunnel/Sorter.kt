package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay

/** Lets entries of a list be dragged to another place. The list goes on by itself near its ends. */
@Stable
class Sorter internal constructor(private val list: LazyListState, private val haptics: HapticFeedback) {
    internal var keys = emptyList<Any>()
    internal var onMove: (from: Int, to: Int) -> Unit = { _, _ -> }

    /** The entry that is being dragged, and how far it is from its place. */
    var held by mutableStateOf<Any?>(null)
        private set
    var shift by mutableFloatStateOf(0f)
        private set
    private var speed = 0f

    internal fun start(key: Any) {
        held = key
        shift = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    internal fun stop() {
        held = null
        shift = 0f
        speed = 0f
    }

    internal fun drag(amount: Float) {
        shift += amount
        settle()
    }

    internal suspend fun runAlong() {
        while (held != null) {
            if (speed != 0f) {
                shift += list.scrollBy(speed)
                settle()
            }
            delay(16)
        }
    }

    private fun settle() {
        val all = list.layoutInfo.visibleItemsInfo
        val mine = all.firstOrNull { it.key == held } ?: return
        val middle = mine.offset + shift + mine.size / 2f
        val other = all.firstOrNull { it.key != held && middle > it.offset && middle < it.offset + it.size && it.key in keys }
        if (other != null) {
            val from = keys.indexOf(held)
            val to = keys.indexOf(other.key)
            // only once it has passed the middle of its neighbour, else they would swap back and forth
            val passed = if (to > from) middle > other.offset + other.size / 2f else middle < other.offset + other.size / 2f
            if (passed && from >= 0) {
                shift += if (to > from) -other.size.toFloat() else other.size.toFloat()
                onMove(from, to)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        val start = list.layoutInfo.viewportStartOffset + 90
        val end = list.layoutInfo.viewportEndOffset - 160
        val top = mine.offset + shift
        speed = when {
            top < start -> (top - start) / 12f
            top + mine.size > end -> (top + mine.size - end) / 12f
            else -> 0f
        }
    }
}

/**
 * @param keys of the entries that can be moved, in their order
 * @param onMove takes one entry out of the list and puts it back in at another place
 */
@Composable
fun rememberSorter(list: LazyListState, keys: List<Any>, onMove: (from: Int, to: Int) -> Unit): Sorter {
    val haptics = LocalHapticFeedback.current
    val sorter = remember(list) { Sorter(list, haptics) }
    sorter.keys = keys
    sorter.onMove = onMove
    LaunchedEffect(sorter.held) { sorter.runAlong() }
    return sorter
}

/** What an entry is dragged by. */
fun Modifier.sortHandle(sorter: Sorter, key: Any): Modifier = pointerInput(sorter, key) {
    detectVerticalDragGestures({ sorter.start(key) }, sorter::stop, sorter::stop) { change, amount ->
        change.consume()
        sorter.drag(amount)
    }
}

/** For entries that can also be dragged by the rest of them, after holding them for a moment. */
fun Modifier.sortAfterHolding(sorter: Sorter, key: Any): Modifier = pointerInput(sorter, key) {
    detectDragGesturesAfterLongPress({ sorter.start(key) }, sorter::stop, sorter::stop) { change, amount ->
        change.consume()
        sorter.drag(amount.y)
    }
}
