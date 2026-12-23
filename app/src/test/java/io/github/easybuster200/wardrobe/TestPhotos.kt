package io.github.easybuster200.wardrobe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import io.github.easybuster200.wardrobe.image.Images
import java.io.File

/** A 300 x 400 photo of a coloured rectangle, from (50, 100) to (250, 300), on a pale wall. */
fun testPhoto(context: Context, name: String, color: Int = Color.RED): File {
    val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.rgb(230, 225, 210))
        drawRect(50f, 100f, 250f, 300f, Paint().apply { this.color = color })
    }
    return File(context.cacheDir, "$name.jpg").also { Images.save(bitmap, it) }
}
