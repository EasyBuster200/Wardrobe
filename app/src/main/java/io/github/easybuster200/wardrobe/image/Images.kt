package io.github.easybuster200.wardrobe.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import io.github.easybuster200.wardrobe.data.Crop
import java.io.File
import java.io.IOException

/** A garment without its background, and the part of the photo it came from. */
class Cutout(val bitmap: Bitmap, val crop: Crop)

object Images {
    const val MAX_SIDE = 1600

    /** Reads a picked or captured photo, upright and no larger than [MAX_SIDE]. */
    fun decode(context: Context, uri: Uri): Bitmap {
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open photo")
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight, MAX_SIDE)
        options.inJustDecodeBounds = false
        val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Not a readable picture")
        val exif = open().use { ExifInterface(it) }
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** The size of a stored picture, or null if it can't be read. */
    fun bounds(file: File): Crop? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return if (options.outWidth > 0) Crop(0, 0, options.outWidth, options.outHeight) else null
    }

    /** Keeps the parts of [photo] where the same-sized [mask] is opaque, cropped to its edges. Null if nothing is left. */
    fun cut(photo: Bitmap, mask: Bitmap): Cutout? {
        val width = photo.width
        val pixels = IntArray(width * photo.height)
        val maskPixels = IntArray(pixels.size)
        photo.getPixels(pixels, 0, width, 0, 0, width, photo.height)
        mask.getPixels(maskPixels, 0, width, 0, 0, width, photo.height)
        for (i in pixels.indices) pixels[i] = (maskPixels[i] and 0xFF000000.toInt()) or (pixels[i] and 0x00FFFFFF)

        val crop = Mask.bounds(width, photo.height) { x, y -> pixels[y * width + x] ushr 24 } ?: return null
        val cutout = Bitmap.createBitmap(
            pixels, crop.top * width + crop.left, width, crop.width, crop.height, Bitmap.Config.ARGB_8888,
        )
        return Cutout(cutout, crop)
    }

    fun save(bitmap: Bitmap, file: File) {
        val format = if (file.extension == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        // JPEG has no transparency, so put see-through pictures on white rather than black.
        val opaque = if (format == Bitmap.CompressFormat.JPEG && bitmap.hasAlpha()) {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
            }
        } else bitmap
        file.outputStream().use { if (!opaque.compress(format, 90, it)) throw IOException("Couldn't write ${file.name}") }
    }

    /** The largest power of two that still leaves the longer side at least [target] pixels. */
    fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= target) sample *= 2
        return sample
    }
}

/** A stored picture sized for the screen, with the soft halo and thin rim that lift it off the mat. */
class Garment(
    val bitmap: Bitmap,
    val halo: Bitmap?,
    val haloOffsetX: Int,
    val haloOffsetY: Int,
    val rim: Bitmap?,
    val rimWidth: Int,
)

object GarmentCache {
    private val cache = object : LruCache<String, Garment>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: Garment) =
            value.bitmap.byteCount + (value.halo?.byteCount ?: 0) + (value.rim?.byteCount ?: 0)
    }

    private fun key(file: File, side: Int) = "${file.path}@$side"

    fun peek(file: File, side: Int): Garment? = cache.get(key(file, side))

    /** Null when the file is missing or unreadable. */
    fun load(file: File, side: Int, cutout: Boolean, density: Float): Garment? {
        peek(file, side)?.let { return it }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0) return null
        options.inSampleSize = Images.sampleSize(options.outWidth, options.outHeight, side)
        options.inJustDecodeBounds = false
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        val garment = if (cutout) edged(bitmap, density) else Garment(bitmap, null, 0, 0, null, 0)
        cache.put(key(file, side), garment)
        return garment
    }

    private fun edged(bitmap: Bitmap, density: Float): Garment {
        val offset = IntArray(2)
        val blur = Paint().apply { maskFilter = BlurMaskFilter(4 * density, BlurMaskFilter.Blur.NORMAL) }
        val halo = bitmap.extractAlpha(blur, offset)

        // The rim is the silhouette stamped 1dp out in eight directions.
        val width = maxOf(1, density.toInt())
        val alpha = bitmap.extractAlpha()
        val rim = Bitmap.createBitmap(bitmap.width + 2 * width, bitmap.height + 2 * width, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(rim)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (dx in -1..1) for (dy in -1..1) {
            if (dx != 0 || dy != 0) canvas.drawBitmap(alpha, (width + dx * width).toFloat(), (width + dy * width).toFloat(), paint)
        }
        return Garment(bitmap, halo, offset[0], offset[1], rim, width)
    }
}
