package com.example.recetario.core.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.collections.immutable.ImmutableList

private class DragState {
    var key by mutableStateOf<Any?>(null)
    var startTop by mutableFloatStateOf(0f)
    var dragged by mutableFloatStateOf(0f)
    var expectedIndex: Int? = null
}

@Composable
fun <T> ReorderableColumn(
    items: ImmutableList<T>,
    keyOf: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    itemContent: @Composable (index: Int, item: T, dragHandle: Modifier, dragging: Boolean) -> Unit,
) {
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)
    val drag = remember { DragState() }
    val tops = remember { mutableStateMapOf<Any, Float>() }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val haptics = LocalHapticFeedback.current

    fun centerOf(key: Any): Float = (tops[key] ?: 0f) + (heights[key] ?: 0) / 2f

    fun dragBy(key: Any, delta: Float) {
        drag.dragged += delta
        val list = currentItems
        val from = list.indexOfFirst { keyOf(it) == key }
        if (from < 0 || drag.expectedIndex?.let { it != from } == true) return
        drag.expectedIndex = null
        val center = drag.startTop + drag.dragged + (heights[key] ?: 0) / 2f
        val next = list.getOrNull(from + 1)?.let(keyOf)
        val previous = list.getOrNull(from - 1)?.let(keyOf)
        val to = when {
            next != null && center > centerOf(next) -> from + 1
            previous != null && center < centerOf(previous) -> from - 1
            else -> return
        }
        drag.expectedIndex = to
        currentOnMove(from, to)
    }

    Column(modifier = modifier, verticalArrangement = verticalArrangement) {
        items.forEachIndexed { index, item ->
            val itemKey = keyOf(item)
            key(itemKey) {
                val dragging = drag.key == itemKey
                val handle = Modifier.pointerInput(itemKey) {
                    detectDragGestures(
                        onDragStart = {
                            drag.key = itemKey
                            drag.startTop = tops[itemKey] ?: 0f
                            drag.dragged = 0f
                            drag.expectedIndex = null
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = { drag.key = null },
                        onDragCancel = { drag.key = null },
                        onDrag = { change, amount ->
                            change.consume()
                            dragBy(itemKey, amount.y)
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .onPlaced { tops[itemKey] = it.positionInParent().y }
                        .onSizeChanged { heights[itemKey] = it.height }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (drag.key == itemKey) {
                                drag.startTop + drag.dragged - (tops[itemKey] ?: 0f)
                            } else {
                                0f
                            }
                        },
                ) {
                    itemContent(index, item, handle, dragging)
                }
            }
        }
    }
}
