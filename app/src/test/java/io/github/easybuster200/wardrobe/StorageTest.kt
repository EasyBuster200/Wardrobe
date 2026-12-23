package io.github.easybuster200.wardrobe

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import io.github.easybuster200.wardrobe.data.Category
import io.github.easybuster200.wardrobe.data.Crop
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Picture
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.image.Images
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StorageTest {
    private val app = ApplicationProvider.getApplicationContext<WardrobeApp>()

    /** Builds the database exactly as version 1.0 did, from its recorded schema. */
    @Test fun wardrobeFromVersion1SurvivesTheUpdate() = runBlocking {
        val schema = JSONObject(File("schemas/io.github.easybuster200.wardrobe.data.WardrobeDatabase/1.json").readText())
            .getJSONObject("database")
        val path = app.getDatabasePath("wardrobe.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) entities.getJSONObject(i).let { entity ->
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", entity.getString("tableName")))
                run(entity.getString("createSql"))
                entity.optJSONArray("indices")?.let { for (n in 0 until it.length()) run(it.getJSONObject(n).getString("createSql")) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO items (id, image, isCutout, photo, category, color, seasons, notes, createdAt) VALUES (7, 'a.png', 1, 'a.jpg', 'Tops', 'Red', 5, 'wool', 10)")
            db.execSQL("INSERT INTO outfits VALUES (3, 'Work', 20)")
            db.execSQL("INSERT INTO pieces (outfitId, itemId, x, y, width, rotation, z) VALUES (3, 7, 0.5, 0.25, 0.4, 15, 0)")
            db.version = 1
        }
        val snapshot = Repository(app).snapshot()
        val item = snapshot.items.single()
        assertEquals("wool", item.notes)
        assertEquals("a.png", item.image)
        assertNull(item.cropLeft)
        assertEquals("Work", snapshot.outfits.single().name)
        assertEquals(7L, snapshot.pieces.single().itemId)
    }

    @Test fun cutKeepsOnlyTheMaskedPart() {
        val photo = BitmapFactory.decodeFile(testPhoto(app, "cut").path)
        val mask = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        assertNull(Images.cut(photo, mask))
        Canvas(mask).drawRect(60f, 110f, 160f, 210f, Paint().apply { color = Color.BLACK })
        val cutout = Images.cut(photo, mask)!!
        assertEquals(Crop(60, 110, 100, 100), cutout.crop)
        assertEquals(photo.getPixel(70, 120), cutout.bitmap.getPixel(10, 10))
    }

    @Test fun changingAPictureReplacesTheFilesAndKeepsOutfitsLinedUp() = runBlocking {
        val repository = app.repository
        val photo = testPhoto(app, "first")
        val id = repository.addItem(Picture(photo, null, null), Category.Tops, null, 0, "")
        val outfit = repository.saveOutfit(Outfit(name = "O", createdAt = 1), listOf(Piece(outfitId = 0, itemId = id, x = 0.5f, y = 0.5f, width = 0.6f, rotation = 0f, z = 0)))
        val old = repository.item(id)!!

        val cutout = File(app.cacheDir, "cut.png").also { Images.save(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888), it) }
        repository.updateItem(old, Picture(repository.file(old.photo), cutout, Crop(50, 100, 200, 200), before = Crop(0, 0, 300, 400)))

        val new = repository.item(id)!!
        assertTrue(new.isCutout)
        assertEquals(50, new.cropLeft)
        assertTrue(repository.file(new.image).isFile && repository.file(new.photo).isFile)
        assertFalse(repository.file(old.photo).exists())
        assertEquals(0.4f, repository.piecesOf(outfit).single().width, 1e-4f)
    }
}
