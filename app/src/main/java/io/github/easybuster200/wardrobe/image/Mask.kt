package io.github.easybuster200.wardrobe.image

/** Pure maths for turning the model's output into a cutout, kept apart so it can be unit tested. */
object Mask {
    /** Below this the model isn't confident there is any object in the picture. */
    private const val MIN_PEAK = 0.5f

    /** Stretches the model output to 0..255, or null if it found nothing worth cutting out. */
    fun toAlpha(raw: FloatArray): IntArray? {
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (v in raw) {
            if (v < min) min = v
            if (v > max) max = v
        }
        if (max < MIN_PEAK || max - min < 1e-3f) return null
        val alpha = IntArray(raw.size) { (((raw[it] - min) / (max - min)) * 255f).toInt().coerceIn(0, 255) }
        val covered = alpha.count { it > 127 }.toFloat() / alpha.size
        return if (covered < 0.01f) null else alpha
    }

    data class Bounds(val left: Int, val top: Int, val width: Int, val height: Int)

    /** The smallest box holding every pixel more opaque than [threshold]. */
    fun bounds(width: Int, height: Int, threshold: Int = 24, alphaAt: (Int, Int) -> Int): Bounds? {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (alphaAt(x, y) > threshold) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return if (right < 0) null else Bounds(left, top, right - left + 1, bottom - top + 1)
    }
}
