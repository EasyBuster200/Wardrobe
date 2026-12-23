package io.github.easybuster200.wardrobe.ui

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.image.GarmentCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Turns outfits into ordinary pictures, on the light mat, to keep or send. */
object OutfitPicture {
    private const val WIDTH = 1080
    private const val HEIGHT = 1440

    private suspend fun draw(repository: Repository, outfit: Outfit): Bitmap {
        val density = repository.appContext.resources.displayMetrics.density
        val garments = repository.piecesOf(outfit.id).mapNotNull { piece ->
            val item = repository.item(piece.itemId) ?: return@mapNotNull null
            val garment = GarmentCache.load(repository.file(item.image), WIDTH, item.isCutout, density) ?: return@mapNotNull null
            garment to Placed(0, piece.itemId, piece.x, piece.y, piece.width, piece.rotation)
        }
        val picture = ImageBitmap(WIDTH, HEIGHT)
        val size = Size(WIDTH.toFloat(), HEIGHT.toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(picture), size) {
            drawRect(LightGarment.mat)
            garments.forEach { (garment, placed) -> drawPiece(garment, LightGarment, placed, size.width, size.height) }
        }
        return picture.asAndroidBitmap()
    }

    private fun Bitmap.writeTo(out: OutputStream) {
        if (!compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("Couldn't write picture")
    }

    /** The outfit's name without characters that file systems refuse. */
    fun fileName(name: String) =
        name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifEmpty { "Outfit" } + ".png"

    /** A chooser that sends the picture to another app. */
    suspend fun share(repository: Repository, outfit: Outfit): Intent = withContext(Dispatchers.IO) {
        val context = repository.appContext
        // Only the latest shared picture is kept, in the cache.
        val folder = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val file = File(folder, fileName(outfit.name))
        file.outputStream().use { draw(repository, outfit).writeTo(it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(outfit.name, uri) // Lets the chooser show a preview.
        Intent.createChooser(send, null)
    }

    /** Older phones need a storage permission for this, so there the picture can only be shared. */
    val canSave get() = Build.VERSION.SDK_INT >= 29

    /** Adds the picture to the phone's gallery, in Pictures/Wardrobe. */
    @RequiresApi(29)
    suspend fun save(repository: Repository, outfit: Outfit): Uri = withContext(Dispatchers.IO) {
        val resolver = repository.appContext.contentResolver
        val picture = draw(repository, outfit)
        val details = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(outfit.name))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Wardrobe")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), details)
            ?: throw IOException("No gallery")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Can't open")).use { picture.writeTo(it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        uri
    }
}
