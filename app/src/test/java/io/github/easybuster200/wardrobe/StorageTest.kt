package io.github.easybuster200.wardrobe

import io.github.easybuster200.wardrobe.data.toOccasionMask
import io.github.easybuster200.wardrobe.data.toMask
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.Occasion
import org.robolectric.Shadows.shadowOf
import io.github.easybuster200.wardrobe.ui.OutfitPicture
import io.github.easybuster200.wardrobe.ui.CanvasViewModel
import androidx.lifecycle.viewmodel.testing.viewModelScenario
import androidx.lifecycle.createSavedStateHandle
import androidx.core.content.IntentCompat
import android.os.Looper
import android.net.Uri
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import io.github.easybuster200.wardrobe.data.BackupFormat
import io.github.easybuster200.wardrobe.data.Categories
import io.github.easybuster200.wardrobe.data.STARTING_CATEGORIES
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
import org.junit.Before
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

    @Before fun newPhone() = forgetSharedFolders()

    @Test fun wardrobeFromVersion1Dot0SurvivesTheUpdate() = survives(1)

    @Test fun wardrobeFromVersion1Dot2SurvivesTheUpdate() = survives(2)

    @Test fun wardrobeFromVersion1Dot3SurvivesTheUpdate() = survives(3)

    /** Builds the database exactly as an older version did, from its recorded schema. */
    private fun survives(databaseVersion: Int) = runBlocking {
        val schema = JSONObject(File("schemas/io.github.easybuster200.wardrobe.data.WardrobeDatabase/$databaseVersion.json").readText())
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
            db.execSQL("INSERT INTO outfits (id, name, createdAt) VALUES (3, 'Work', 20)")
            db.execSQL("INSERT INTO pieces (outfitId, itemId, x, y, width, rotation, z) VALUES (3, 7, 0.5, 0.25, 0.4, 15, 0)")
            db.version = databaseVersion
        }
        val snapshot = Repository(app).snapshot()
        val item = snapshot.items.single()
        assertEquals("wool", item.notes)
        assertEquals("a.png", item.image)
        assertNull(item.cropLeft)
        assertEquals(STARTING_CATEGORIES, snapshot.categories)
        assertEquals("Tops", Categories(snapshot.categories)[item.categoryId]!!.name)
        assertEquals(Outfit(3, "Work", 20, 0, 0), snapshot.outfits.single())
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
        val id = repository.addItem(Picture(photo, null, null), startingId("Tops", "T-shirts"), null, 0, "")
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

    private fun savedOutfit(): Outfit = runBlocking {
        val id = app.repository.addItem(Picture(testPhoto(app, "p", Color.BLUE), null, null), startingId("Tops", "T-shirts"), null, 0, "")
        // The photo fills the canvas from side to side.
        val outfit = app.repository.saveOutfit(Outfit(name = "Friday", createdAt = 1), listOf(Piece(outfitId = 0, itemId = id, x = 0.5f, y = 0.5f, width = 0.5f, rotation = 0f, z = 0)))
        app.repository.outfit(outfit)!!
    }

    private fun assertShowsOutfit(picture: Bitmap) {
        assertEquals(1080, picture.width)
        assertEquals(1440, picture.height)
        val centre = picture.getPixel(540, 720)
        assertTrue("centre ${Integer.toHexString(centre)}", Color.blue(centre) > 200 && Color.red(centre) < 60)
        assertEquals("mat", Color.rgb(0xD8, 0xD8, 0xD8), picture.getPixel(20, 20))
    }

    @Test fun sharesAnOutfitAsAPicture() = runBlocking {
        val chooser = OutfitPicture.share(app.repository, savedOutfit())
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("Friday.png", uri.lastPathSegment)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertShowsOutfit(BitmapFactory.decodeFile(File(app.cacheDir, "share/Friday.png").path))
    }

    /** What happens when Android closes the app in the background and the user comes back. */
    @Test fun anUnfinishedOutfitSurvivesTheAppBeingClosed() {
        val outfit = savedOutfit()
        viewModelScenario { CanvasViewModel(app, createSavedStateHandle()) }.use { scenario ->
            fun settle(done: () -> Boolean) = repeat(400) { if (!done()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } }
            scenario.viewModel.load(outfit.id)
            settle { scenario.viewModel.outfit != null }
            val key = scenario.viewModel.pieces.single().key
            scenario.viewModel.update(key) { it.copy(x = 0.2f, rotation = 30f) }
            scenario.viewModel.add(scenario.viewModel.pieces.single().itemId)

            scenario.recreate()
            val back = scenario.viewModel
            back.load(outfit.id)
            settle { back.outfit != null }
            assertEquals(2, back.pieces.size)
            assertEquals(0.2f, back.pieces[0].x, 0f)
            assertEquals(30f, back.pieces[0].rotation, 0f)
            assertEquals(back.pieces[1].key, back.selected)
            assertTrue(back.changed)
            assertEquals("Friday", back.suggestedName)
        }
    }

    @Test fun savingKeepsTheLabelsAndTheSameOutfit() {
        val outfit = savedOutfit()
        viewModelScenario { CanvasViewModel(app, createSavedStateHandle()) }.use { scenario ->
            fun settle(done: () -> Boolean) = repeat(400) { if (!done()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } }
            scenario.viewModel.load(outfit.id)
            settle { scenario.viewModel.outfit != null }
            var saved = false
            scenario.viewModel.save("Friday night", setOf(Occasion.GoingOut).toOccasionMask(), setOf(Season.Winter).toMask()) { saved = true }
            settle { saved }
            val stored = runBlocking { app.repository.snapshot() }
            assertEquals("Friday night", stored.outfits.single().name)
            assertEquals("Going out, Winter", stored.outfits.single().labels)
            assertEquals(outfit.id, stored.outfits.single().id)
            assertEquals(1, stored.pieces.size)
        }
    }

    @Test fun anUnchangedOutfitIsReadAgain() {
        val outfit = savedOutfit()
        viewModelScenario { CanvasViewModel(app, createSavedStateHandle()) }.use { scenario ->
            repeat(2) {
                scenario.viewModel.load(outfit.id)
                repeat(400) { if (scenario.viewModel.outfit == null) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } }
                assertEquals(1, scenario.viewModel.pieces.size)
                assertFalse(scenario.viewModel.changed)
                scenario.recreate()
            }
        }
    }

    private fun categories() = runBlocking { Categories(app.repository.snapshot().categories) }

    @Test fun categoriesCanBeAddedRenamedAndReordered() = runBlocking {
        val repository = app.repository
        val bikinis = repository.addCategory(" Swimwear ", "Bikinis")
        assertEquals("Swimwear", categories().mains.last().name)
        assertEquals("Swimwear", categories().mainOf(bikinis)!!.name)
        val swimwear = categories().mainOf(bikinis)!!
        repository.addSubcategory("Trunks", swimwear.id)
        repository.renameCategory(categories()[bikinis]!!, "Swimsuits")
        assertEquals(listOf("Swimsuits", "Trunks"), categories().subsOf(swimwear.id).map { it.name })
        repository.moveCategory(categories()[bikinis]!!, 1)
        repository.moveCategory(categories()[bikinis]!!, 1) // Already last.
        assertEquals(listOf("Trunks", "Swimsuits"), categories().subsOf(swimwear.id).map { it.name })
        repository.moveCategory(swimwear, -1)
        assertEquals("Accessories", categories().mains.last().name)
    }

    @Test fun deletingACategoryNeverLosesClothes() = runBlocking {
        val repository = app.repository
        val shirts = startingId("Tops", "T-shirts")
        val id = repository.addItem(Picture(testPhoto(app, "p"), null, null), shirts, null, 0, "")
        val tops = categories().mainOf(shirts)!!
        assertTrue(runCatching { repository.deleteCategory(tops, null) }.isFailure)
        assertTrue("into itself", runCatching { repository.deleteCategory(tops, startingId("Tops", "Hoodies")) }.isFailure)
        assertEquals(shirts, repository.item(id)!!.categoryId)

        val boots = startingId("Shoes", "Boots")
        repository.deleteCategory(tops, boots)
        assertEquals(boots, repository.item(id)!!.categoryId)
        assertNull(categories()[tops.id])
        assertTrue(categories().subsOf(tops.id).isEmpty())
        // Empty ones need no destination.
        repository.deleteCategory(categories()[startingId("Shoes", "Heels")]!!, null)
        assertNull(categories()[startingId("Shoes", "Heels")])
    }

    @Test fun theLastSubCategoryHasToStay() = runBlocking {
        val only = app.repository.addCategory("Swimwear", "Bikinis")
        assertTrue(runCatching { app.repository.deleteCategory(categories()[only]!!, null) }.isFailure)
        assertEquals("Bikinis", categories()[only]!!.name)
    }

    @Test fun aBackupBringsItsOwnCategories() = runBlocking {
        val repository = app.repository
        val trunks = repository.addCategory("Swimwear", "Trunks")
        repository.addItem(Picture(testPhoto(app, "p"), null, null), trunks, null, 0, "blue")
        val file = File(app.cacheDir, "backup.zip")
        BackupFormat.write(repository.snapshot(), repository.imageDir, file.outputStream()) { _, _ -> }
        repository.deleteCategory(categories().mainOf(trunks)!!, startingId("Shoes", "Boots"))

        repository.commitRestore(repository.stageRestore(Uri.fromFile(file)) {})
        val back = repository.snapshot()
        assertEquals("Swimwear, Trunks, blue", Categories(back.categories).describe(back.items.single()))
    }
}
