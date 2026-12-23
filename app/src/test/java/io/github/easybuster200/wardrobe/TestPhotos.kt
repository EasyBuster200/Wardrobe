package io.github.easybuster200.wardrobe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import io.github.easybuster200.wardrobe.data.STARTING_CATEGORIES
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

/**
 * FileProvider remembers its folders for as long as the process lives. On a phone they never change,
 * but every test gets a new simulated phone, so tests that share files must start by forgetting them.
 */
fun forgetSharedFolders() {
    val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
    (cache.get(null) as MutableMap<*, *>).clear()
}

/** The id of a sub-category every new wardrobe starts with. */
fun startingId(main: String, sub: String): Long {
    val parent = STARTING_CATEGORIES.single { it.name == main && it.parentId == null }
    return STARTING_CATEGORIES.single { it.name == sub && it.parentId == parent.id }.id
}
