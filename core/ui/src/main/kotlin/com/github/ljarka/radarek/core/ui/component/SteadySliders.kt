package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sliders for pages and sheets that scroll. The ones of Material lose a finger that moves a bit up or down to the
 * scrolling, and the range slider also jumps when somebody only scrolls across it. So they are drawn and described to
 * screen readers by Material, but touched through [Touch].
 */
@Composable
fun SteadySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    modifier: Modifier = Modifier,
) = Box {
    Slider(value, onValueChange, modifier, valueRange = valueRange, steps = steps)
    Touch(listOf(value), valueRange, steps) { _, moved -> onValueChange(moved) }
}

@Composable
fun SteadyRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) = Box {
    RangeSlider(value, onValueChange, modifier, valueRange = valueRange, steps = steps)
    Touch(listOf(value.start, value.endInclusive), valueRange, steps) { thumb, moved ->
        onValueChange(
            if (thumb == 0) {
                minOf(moved, value.endInclusive)..value.endInclusive
            } else {
                value.start..maxOf(moved, value.start)
            },
        )
    }
}

/**
 * Lies over a slider and takes its touches. A finger put on a thumb holds it at once, whichever way it goes. Elsewhere
 * a tap or a move to the side brings the nearest thumb, and a move up or down is left to the page.
 */
@Composable
private fun BoxScope.Touch(
    thumbs: List<Float>,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onMove: (Int, Float) -> Unit,
) {
    val current by rememberUpdatedState(thumbs)
    val move by rememberUpdatedState(onMove)
    val length = range.endInclusive - range.start
    Spacer(
        Modifier.matchParentSize().pointerInput(range, steps) {
            fun place(value: Float) = (value - range.start) / length * size.width

            /** Without steps a value is continuous. */
            fun valueAt(x: Float): Float {
                val share = (x / size.width).coerceIn(0f, 1f)
                val snapped = if (steps > 0) (share * (steps + 1)).roundToInt() / (steps + 1f) else share
                return range.start + snapped * length
            }

            /** The thumb nearest to [x]; of two in one place the one that can go towards [toRight]. */
            fun nearest(x: Float, toRight: Boolean): Int {
                val away = current.map { abs(place(it) - x) }
                val closest = away.min()
                val near = away.indices.filter { away[it] - closest < 1f }
                return if (toRight) near.last() else near.first()
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                val x = down.position.x
                val onThumb = current.any { abs(place(it) - x) <= ThumbReach.toPx() }
                val start = if (onThumb) firstSidewaysMove(down) else sidewaysMoveOrTap(down)
                if (start == null) return@awaitEachGesture
                val thumb = nearest(x, toRight = start.position.x > x)
                // A held thumb keeps its distance from the finger instead of jumping under it.
                val offset = if (onThumb) place(current[thumb]) - x else 0f
                move(thumb, valueAt(start.position.x + offset))
                if (!start.pressed) return@awaitEachGesture
                if (onThumb) {
                    do {
                        val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                        change.consume()
                        move(thumb, valueAt(change.position.x + offset))
                    } while (change.pressed)
                } else {
                    horizontalDrag(start.id) {
                        it.consume()
                        move(thumb, valueAt(it.position.x))
                    }
                }
            }
        },
    )
}

/** Keeps every move away from the page. Null when the finger goes up without moving to the side. */
private suspend fun AwaitPointerEventScope.firstSidewaysMove(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val change = awaitPointerEvent().changes.find { it.id == down.id } ?: return null
        if (change.changedToUp()) return null
        change.consume()
        if (abs(change.position.x - down.position.x) >= 1f) return change
    }
}

/** Null when the page takes the finger over. */
private suspend fun AwaitPointerEventScope.sidewaysMoveOrTap(down: PointerInputChange): PointerInputChange? {
    val moved = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
    return moved ?: currentEvent.changes.find { it.id == down.id && it.changedToUp() }
}

private val ThumbReach = 28.dp
