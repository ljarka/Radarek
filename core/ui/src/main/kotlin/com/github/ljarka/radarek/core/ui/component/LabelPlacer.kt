package com.github.ljarka.radarek.core.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/** Finds a place for the label of a horizontal line where it covers neither the price line nor other labels. */
internal class LabelPlacer(private val line: List<Offset>, private val area: Size, private val margin: Float) {
    class Place(val box: Rect, val free: Boolean)

    private val taken = mutableListOf<Rect>()

    /** Keeps labels off all horizontal lines, not only their own. */
    fun avoid(lines: List<Float>) {
        taken += lines.map { Rect(0f, it, area.width, it) }
    }

    fun place(y: Float, label: Size): Place {
        val gap = margin / 2
        val corners = listOf(margin, area.width - label.width - margin).flatMap { x ->
            listOf(Offset(x, y - label.height - gap), Offset(x, y + gap))
        }
        val boxes = corners.map { Rect(it, label) }
        val free = boxes.firstOrNull { it.top >= 0 && it.bottom <= area.height && isFree(it) }
        val box = free ?: boxes.first()
        taken += box
        return Place(box, free != null)
    }

    private fun isFree(box: Rect): Boolean =
        taken.none { it.left < box.right && it.right > box.left && it.top < box.bottom && it.bottom > box.top } &&
            line.zipWithNext().none { (from, to) -> crosses(from, to, box.inflate(margin)) } &&
            line.none { box.inflate(margin * 2).contains(it) }

    private fun crosses(from: Offset, to: Offset, box: Rect): Boolean {
        if (to.x < box.left || from.x > box.right) return false
        fun heightAt(x: Float) =
            if (to.x == from.x) from.y else from.y + (to.y - from.y) * ((x - from.x) / (to.x - from.x))
        val a = heightAt(maxOf(from.x, box.left))
        val b = heightAt(minOf(to.x, box.right))
        return minOf(a, b) <= box.bottom && maxOf(a, b) >= box.top
    }
}
