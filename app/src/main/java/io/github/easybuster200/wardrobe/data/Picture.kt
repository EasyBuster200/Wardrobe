package io.github.easybuster200.wardrobe.data

import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** A rectangle of the original photo, in its pixels. */
data class Crop(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * A picture ready to be stored. [cutout] and [crop] are null when the photo keeps its background.
 * [before] is the part of this same photo the item showed until now, or null if the photo is new.
 */
data class Picture(val photo: File, val cutout: File?, val crop: Crop?, val before: Crop? = null)

/** Height of the outfit canvas as a multiple of its width. */
private const val CANVAS_HEIGHT = 4f / 3f

/**
 * Keeps a garment where it was on an outfit when its cutout is cropped differently: without this,
 * erasing a stray corner would make the garment jump and grow.
 */
fun Piece.refit(before: Crop, after: Crop): Piece {
    val scale = width / before.width
    val dx = (after.left + after.width / 2f - before.left - before.width / 2f) * scale
    val dy = (after.top + after.height / 2f - before.top - before.height / 2f) * scale
    val angle = Math.toRadians(rotation.toDouble())
    val c = cos(angle).toFloat()
    val s = sin(angle).toFloat()
    return copy(
        x = (x + dx * c - dy * s).coerceIn(0f, 1f),
        y = (y + (dx * s + dy * c) / CANVAS_HEIGHT).coerceIn(0f, 1f),
        width = after.width * scale,
    )
}
