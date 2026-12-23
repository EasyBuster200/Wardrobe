package io.github.easybuster200.wardrobe.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A piece as drawn: centre and size in pixels, rotation in degrees clockwise. */
data class Box(val cx: Float, val cy: Float, val width: Float, val height: Float, val rotation: Float)

object CanvasMath {
    const val MIN_WIDTH = 0.08f
    const val MAX_WIDTH = 1.5f

    fun contains(box: Box, x: Float, y: Float): Boolean {
        // Undo the box's rotation, then it is a plain rectangle test.
        val (lx, ly) = rotate(x - box.cx, y - box.cy, -box.rotation)
        return abs(lx) <= box.width / 2 && abs(ly) <= box.height / 2
    }

    fun corners(box: Box): List<Pair<Float, Float>> =
        listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (sx, sy) ->
            val (dx, dy) = rotate(sx * box.width / 2, sy * box.height / 2, box.rotation)
            box.cx + dx to box.cy + dy
        }

    fun onCorner(box: Box, x: Float, y: Float, reach: Float): Boolean =
        corners(box).any { (cx, cy) -> hypot(x - cx, y - cy) <= reach }

    fun rotate(x: Float, y: Float, degrees: Float): Pair<Float, Float> {
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return x * c - y * s to x * s + y * c
    }

    fun width(value: Float) = value.coerceIn(MIN_WIDTH, MAX_WIDTH)

    /** Keeps a piece's centre on the canvas so it can't be lost off the edge. */
    fun position(value: Float) = value.coerceIn(0f, 1f)

    fun degrees(value: Float) = ((value % 360f) + 360f) % 360f
}
