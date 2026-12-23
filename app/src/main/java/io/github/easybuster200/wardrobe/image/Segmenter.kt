package io.github.easybuster200.wardrobe.image

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Removes the background with the U²-Net (lightweight) model bundled in the app. */
class Segmenter(private val context: Context) {
    private val environment by lazy { OrtEnvironment.getEnvironment() }
    private val session: OrtSession by lazy {
        environment.createSession(context.assets.open("u2netp.onnx").use { it.readBytes() })
    }

    /** The garment on a transparent background, cropped to its edges, or null if none was found. */
    @Synchronized
    fun cutout(photo: Bitmap): Bitmap? {
        val alpha = Mask.toAlpha(run(photo)) ?: return null

        val small = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        small.setPixels(IntArray(alpha.size) { Color.argb(alpha[it], 0, 0, 0) }, 0, SIZE, 0, 0, SIZE, SIZE)
        val mask = Bitmap.createScaledBitmap(small, photo.width, photo.height, true)

        val width = photo.width
        val pixels = IntArray(width * photo.height)
        val maskPixels = IntArray(pixels.size)
        photo.getPixels(pixels, 0, width, 0, 0, width, photo.height)
        mask.getPixels(maskPixels, 0, width, 0, 0, width, photo.height)
        for (i in pixels.indices) pixels[i] = (maskPixels[i] and 0xFF000000.toInt()) or (pixels[i] and 0x00FFFFFF)

        val box = Mask.bounds(width, photo.height) { x, y -> pixels[y * width + x] ushr 24 } ?: return null
        val full = Bitmap.createBitmap(pixels, width, photo.height, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(full, box.left, box.top, box.width, box.height)
    }

    private fun run(photo: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(photo, SIZE, SIZE, true)
        val pixels = IntArray(SIZE * SIZE)
        scaled.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        var peak = 1
        for (p in pixels) peak = maxOf(peak, Color.red(p), Color.green(p), Color.blue(p))

        // Channel-first RGB, normalised the way the model was trained.
        val input = ByteBuffer.allocateDirect(3 * SIZE * SIZE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (p in pixels) input.put((Color.red(p).toFloat() / peak - 0.485f) / 0.229f)
        for (p in pixels) input.put((Color.green(p).toFloat() / peak - 0.456f) / 0.224f)
        for (p in pixels) input.put((Color.blue(p).toFloat() / peak - 0.406f) / 0.225f)
        input.rewind()

        OnnxTensor.createTensor(environment, input, longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                val output = (result[0] as OnnxTensor).floatBuffer
                return FloatArray(SIZE * SIZE).also { output.get(it) }
            }
        }
    }

    private companion object {
        const val SIZE = 320
    }
}
