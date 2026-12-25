package com.example.playlistsync.ui.theme

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ziehgriff zum Umsortieren einer Zeile in einer festen Zeilenhoehe.
 *
 * Beim Ziehen wird die Zeile schrittweise mit der Nachbarzeile getauscht
 * (Drag & Drop ohne zusaetzliche Bibliothek). [indexProvider] liefert den
 * aktuellen Index der Zeile, [onMove] verschiebt von/nach.
 */
@Composable
fun ReorderHandle(
    indexProvider: () -> Int,
    itemCountProvider: () -> Int,
    rowHeight: Dp,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Verschieben"
) {
    val density = LocalDensity.current
    val threshold = with(density) { rowHeight.toPx() } * 0.55f
    val indexState = rememberUpdatedState(indexProvider)
    val countState = rememberUpdatedState(itemCountProvider)
    val moveState = rememberUpdatedState(onMove)

    Box(
        modifier = modifier
            .size(40.dp)
            .pointerInput(Unit) {
                var dragIndex = -1
                var accumulated = 0f
                detectDragGestures(
                    onDragStart = {
                        dragIndex = indexState.value.invoke()
                        accumulated = 0f
                    },
                    onDragEnd = {
                        dragIndex = -1
                        accumulated = 0f
                    },
                    onDragCancel = {
                        dragIndex = -1
                        accumulated = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val count = countState.value.invoke()
                        if (dragIndex !in 0 until count) {
                            dragIndex = indexState.value.invoke()
                            accumulated = 0f
                        }
                        accumulated += dragAmount.y
                        while (accumulated >= threshold && dragIndex in 0 until count - 1) {
                            moveState.value.invoke(dragIndex, dragIndex + 1)
                            dragIndex += 1
                            accumulated -= threshold
                        }
                        while (accumulated <= -threshold && dragIndex in 1 until count) {
                            moveState.value.invoke(dragIndex, dragIndex - 1)
                            dragIndex -= 1
                            accumulated += threshold
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.DragHandle,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
