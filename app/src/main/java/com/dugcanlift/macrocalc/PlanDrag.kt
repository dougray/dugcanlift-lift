package com.dugcanlift.macrocalc

import android.content.ClipData
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.PlanMove

/*
 * Dragging a planned meal onto another slot (spec "20", Drag). Long press lifts it; the drag carries
 * the meal's id and nothing else, under PlanMove.DRAG_LABEL, and stays inside LIFT: no
 * DRAG_FLAG_GLOBAL, so no other app can read it or take it. Move is the way without a drag.
 */

/** A planned meal, lifted by a long press. */
internal fun Modifier.mealDragSource(id: String): Modifier = dragAndDropSource { _ ->
    // Flags 0: a local drag only.
    DragAndDropTransferData(clipData = ClipData.newPlainText(PlanMove.DRAG_LABEL, id), flags = 0)
}

/**
 * A meal slot that takes a dragged meal: outlined in the accent while one is over it, no words.
 * Reads only a drag of ours ([PlanMove.idFromDrag]).
 */
@Composable
internal fun Modifier.mealDropTarget(onDrop: (String) -> Unit): Modifier {
    var over by remember { mutableStateOf(false) }
    val drop by rememberUpdatedState(onDrop)
    val target = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                over = false
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount == 0) return false
                val id = PlanMove.idFromDrag(clip.description?.label, clip.getItemAt(0).text) ?: return false
                drop(id)
                return true
            }

            override fun onEntered(event: DragAndDropEvent) { over = true }
            override fun onExited(event: DragAndDropEvent) { over = false }
            override fun onEnded(event: DragAndDropEvent) { over = false }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    return this
        .border(2.dp, if (over) accent else Color.Transparent, RoundedCornerShape(8.dp))
        .dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                event.toAndroidDragEvent().clipDescription?.label?.toString() == PlanMove.DRAG_LABEL
            },
            target = target
        )
}
