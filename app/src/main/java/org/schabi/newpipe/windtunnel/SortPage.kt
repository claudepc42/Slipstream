package org.schabi.newpipe.windtunnel

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.schabi.newpipe.R

/**
 * One thing that can be put somewhere else.
 *
 * @param sign a drawable to show if there is no picture, or 0 for a film
 * @param isChosen whether it is the one in use, or null if there is no such thing
 */
class SortItem @JvmOverloads constructor(
    val key: Any,
    val title: String,
    val detail: String = "",
    val pictures: List<String> = emptyList(),
    @DrawableRes val sign: Int = 0,
    val isChosen: Boolean? = null
)

/**
 * For putting a list into another order: small pictures on one string, to be dragged by their
 * handles. A page of its own, as the winding pages have no room for handles.
 *
 * @param onMove takes one entry out of the list and puts it back in at another place
 */
@Composable
fun SortPage(title: String, items: List<SortItem>, onMove: (from: Int, to: Int) -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        SortedList(items, PaddingValues(top = statusBarHeight() + 76.dp, bottom = navigationBarHeight() + 96.dp), onMove, Modifier.fillMaxSize())
        TopShade(true)
        Row(
            Modifier.padding(start = TITLE_LEFT, top = statusBarHeight() + 12.dp, end = 10.dp).fillMaxWidth(),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) {
            Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.SheetTitle)
            Text(
                stringResource(R.string.done),
                Modifier.clip(CircleShape).clickable(onClick = onDone).padding(14.dp),
                WindTunnel.Coral,
                style = WindTunnel.Button
            )
        }
    }
}

/**
 * Things on one string that can be dragged to another place.
 *
 * @param onRemove for those that can be wiped away
 * @param onPick for those where one of them is in use
 * @param before is shown above them
 * @param after is shown below them
 */
@Composable
fun SortedList(
    items: List<SortItem>,
    padding: PaddingValues,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    list: LazyListState = rememberLazyListState(),
    onRemove: ((SortItem) -> Unit)? = null,
    onPick: ((SortItem) -> Unit)? = null,
    before: (@Composable () -> Unit)? = null,
    after: (@Composable () -> Unit)? = null
) {
    val sorter = rememberSorter(list, items.map { it.key }, onMove)
    LazyColumn(modifier.clearOfTheSides(), list, padding) {
        if (before != null) item("before") { before() }
        item("strings") { StringsArriving() }
        itemsIndexed(items, { _, item -> item.key }) { index, item ->
            if (onRemove == null) {
                SortedRow(items, index, sorter, onMove, null, onPick, placed(sorter, item.key))
            } else {
                val wipe = rememberSwipeToDismissBoxState()
                LaunchedEffect(wipe.currentValue) {
                    if (wipe.currentValue != SwipeToDismissBoxValue.Settled) {
                        onRemove(item)
                        // in case it has to stay
                        wipe.reset()
                    }
                }
                SwipeToDismissBox(
                    wipe,
                    {
                        // the rows are see-through, so this may only be there while one is being wiped away
                        val direction = wipe.dismissDirection
                        if (direction != SwipeToDismissBoxValue.Settled) {
                            Box(Modifier.fillMaxSize().padding(horizontal = 26.dp), if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                                Icon(WindTunnelIcons.Delete, null, Modifier.size(20.dp), WindTunnel.Coral)
                            }
                        }
                    },
                    placed(sorter, item.key),
                    gesturesEnabled = sorter.held == null
                ) { SortedRow(items, index, sorter, onMove, onRemove, onPick, Modifier) }
            }
        }
        item("after") { Box(Modifier.fillMaxWidth().heightIn(min = 1.dp).stringsLeaving()) { after?.invoke() } }
    }
}

/** Follows the finger while it is held, and makes room for others otherwise. */
@Composable
private fun LazyItemScope.placed(sorter: Sorter, key: Any): Modifier = if (sorter.held == key) Modifier.zIndex(1f).graphicsLayer { translationY = sorter.shift } else Modifier.animateItem()

@Composable
private fun SortedRow(
    items: List<SortItem>,
    index: Int,
    sorter: Sorter,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: ((SortItem) -> Unit)?,
    onPick: ((SortItem) -> Unit)?,
    modifier: Modifier
) {
    val item = items[index]
    val isHeld = sorter.held == item.key
    val up = stringResource(R.string.sort_move_up)
    val down = stringResource(R.string.sort_move_down)
    val remove = stringResource(R.string.delete)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (isHeld) Modifier else Modifier.stringsPassing())
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(WindTunnel.Control.copy(alpha = if (isHeld) 0.95f else 0f))
            .then(if (onPick != null) Modifier.clickable(role = Role.RadioButton) { onPick(item) } else Modifier)
            .semantics {
                if (item.isChosen != null) selected = item.isChosen
                customActions = listOfNotNull(
                    CustomAccessibilityAction(up) {
                        onMove(index, index - 1)
                        true
                    }.takeIf { index > 0 },
                    CustomAccessibilityAction(down) {
                        onMove(index, index + 1)
                        true
                    }.takeIf { index < items.size - 1 },
                    CustomAccessibilityAction(remove) {
                        onRemove?.invoke(item)
                        true
                    }.takeIf { onRemove != null }
                )
            }
            .sortAfterHolding(sorter, item.key)
            .heightIn(min = 68.dp)
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically
    ) {
        Box(Modifier.size(52.dp).rim(if (item.isChosen == true) 1f else 0f)) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
                VideoPicture(item.pictures, Modifier.fillMaxSize()) { SignIcon(if (item.sign == 0) R.drawable.ic_smart_display else item.sign, Modifier.size(23.dp), WindTunnel.Milk.copy(alpha = 0.85f)) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, color = if (item.isChosen == true) WindTunnel.Coral else WindTunnel.Milk, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.LabelStrong)
            if (item.detail.isNotEmpty()) Text(item.detail, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
        }
        val handle = stringResource(R.string.sort_handle)
        Box(Modifier.size(52.dp).semantics { contentDescription = handle }.sortHandle(sorter, item.key), Alignment.Center) {
            Icon(WindTunnelIcons.Handle, null, Modifier.size(24.dp), if (isHeld) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.7f))
        }
    }
}
