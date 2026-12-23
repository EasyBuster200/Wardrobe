package io.github.easybuster200.wardrobe

import androidx.compose.ui.test.assertCountEquals
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.view.inspector.WindowInspector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Occasion
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Picture
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.data.toOccasionMask
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.toMask
import io.github.easybuster200.wardrobe.update.Release
import io.github.easybuster200.wardrobe.update.UpdateState
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Drives the real app. The background-removal model can't run on a computer, so photos arrive
 * at the "Couldn't remove the background" card.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    // Runs coroutines on the main thread, as the phone does; navigation insists on it.
    @get:Rule val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())
    private val app = ApplicationProvider.getApplicationContext<WardrobeApp>()
    private val items get() = runBlocking { app.repository.snapshot().items }

    private fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performClick()
    private fun await(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 10_000)

    /** What is on screen. Also saved as a picture when the tests run with the "shots" property set to a folder. */
    private fun shot(name: String): Bitmap {
        compose.waitForIdle()
        val image = Bitmap.createBitmap(1080, compose.activity.window.decorView.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread {
            // Dialogs and sheets are windows of their own, stacked on the main one.
            WindowInspector.getGlobalWindowViews().forEach { view ->
                val at = IntArray(2).also(view::getLocationOnScreen)
                Canvas(image).run { translate(at[0].toFloat(), at[1].toFloat()); view.draw(this) }
            }
        }
        System.getProperty("shots")?.let { folder ->
            File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return image
    }

    /** The wall in [testPhoto], as JPEG stores it. */
    private val wall = Color.rgb(231, 225, 211)

    private val shirts = startingId("Tops", "Shirts")
    private val jumpers = startingId("Tops", "Jumpers")
    private val trainers = startingId("Shoes", "Trainers")
    private val jeansId = startingId("Bottoms", "Jeans")

    private fun answerPicker(vararg photos: File) {
        val activity = shadowOf(compose.activity)
        val request = activity.nextStartedActivityForResult.intent
        val clip = ClipData.newRawUri(null, Uri.fromFile(photos[0]))
        photos.drop(1).forEach { clip.addItem(ClipData.Item(Uri.fromFile(it))) }
        compose.runOnUiThread { activity.receiveResult(request, Activity.RESULT_OK, Intent().apply { clipData = clip }) }
    }

    private fun addItem(name: String, category: Long, color: GarmentColor?, season: Season, notes: String) = runBlocking {
        app.repository.addItem(Picture(testPhoto(app, name, color!!.argb.toInt()), null, null), category, color, setOf(season).toMask(), notes)
    }

    @Before fun newPhone() = forgetSharedFolders()

    @Config(qualifiers = TALL)
    @Test fun addsSeveralPhotosInOneGo() {
        await("Choose from gallery")
        tap("Choose from gallery")
        answerPicker(testPhoto(app, "one"), testPhoto(app, "two", Color.BLUE), testPhoto(app, "three", Color.GREEN))

        await("Item 1 of 3")
        await("Use photo")
        shot("add-failed")
        tap("Use photo")
        compose.onNodeWithText("Save and next").assertIsNotEnabled()
        tap("Shoes")
        compose.onNodeWithText("Save and next").assertIsNotEnabled() // A sub-category is needed too.
        tap("Boots")
        compose.onNodeWithText("Notes, optional").performTextInput("trainers")
        shot("add-batch")
        tap("Save and next")

        await("Item 2 of 3")
        compose.onNodeWithText("Save and next").assertIsNotEnabled() // The form starts empty again.
        tap("Skip")

        await("Item 3 of 3")
        await("Use photo")
        tap("Use photo")
        tap("Tops")
        tap("Shirts")
        tap("Save item")
        await("Wardrobe")
        compose.waitUntil(10_000) { items.size == 2 }
        assertEquals(listOf(startingId("Shoes", "Boots") to "trainers", shirts to ""), items.map { it.categoryId to it.notes })
    }

    @Test fun leavingABatchAsksFirst() {
        await("Choose from gallery")
        tap("Choose from gallery")
        answerPicker(testPhoto(app, "one"), testPhoto(app, "two"))
        await("Item 1 of 2")
        compose.onNodeWithContentDescription("Close").performClick()
        await("Stop adding?")
        tap("Stop")
        await("No clothes yet")
        assertTrue(items.isEmpty())
    }

    @Test fun fixesACutoutByHandAndChangesIt() {
        addItem("shirt", shirts, GarmentColor.Red, Season.Summer, "")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Tops, Shirts, red"), 10_000)
        compose.onNodeWithContentDescription("Tops, Shirts, red").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Edit"), 10_000)
        compose.onNodeWithContentDescription("Edit").performClick()
        await("Fix cutout")
        tap("Dresses"); tap("Long dresses") // A choice made before opening the editor must still be there after.
        shot("edit")
        tap("Fix cutout")

        val area = hasContentDescription("Photo to paint on")
        compose.waitUntilAtLeastOneExists(area, 10_000)
        compose.onNodeWithText("Done").assertIsNotEnabled()
        // The photo is centred: paint its whole top quarter away, in rows closer than the brush is wide.
        compose.onNode(area).performTouchInput {
            val scale = minOf(width / 300f, height / 400f)
            val top = (height - 400 * scale) / 2
            var y = top
            while (y < top + 90 * scale) {
                swipe(Offset(1f, y), Offset(width - 2f, y), 100)
                y += 10 * scale
            }
        }
        val shown = shot("editor")
        // The erased wall fades to a ghost over the grey mat, and the rest stays as it was.
        assertNotEquals(wall, shown.getPixel(540, 500))
        assertEquals(wall, shown.getPixel(540, 1500))
        compose.onNodeWithText("Done").assertIsEnabled().performClick()
        await("Keep original photo")
        // The preview settles on the cutout, which leaves the edge of the mat bare.
        compose.waitUntil(10_000) { shot("edit-fixed").getPixel(60, 500) != wall }
        tap("Save changes")
        compose.waitUntil(10_000) { items.single().isCutout }

        val item = items.single()
        assertEquals(startingId("Dresses", "Long dresses"), item.categoryId)
        assertEquals(0, item.cropLeft)
        assertTrue("top ${item.cropTop}", item.cropTop!! in 80..110)
        val cutout = BitmapFactory.decodeFile(app.repository.file(item.image).path)
        assertEquals(400, item.cropTop!! + cutout.height)

        // Opened again, the editor continues from the saved cutout; undo takes a stroke back.
        compose.waitUntilAtLeastOneExists(hasContentDescription("Edit"), 10_000)
        compose.onNodeWithContentDescription("Edit").performClick()
        await("Fix cutout")
        tap("Fix cutout")
        compose.waitUntilAtLeastOneExists(area, 10_000)
        compose.onNode(area).performTouchInput { swipe(center, center + Offset(100f, 0f)) }
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.onNodeWithText("Done").assertIsNotEnabled()

        // A pinch zooms and paints nothing.
        compose.onNode(area).performTouchInput { pinch(center - Offset(50f, 0f), center - Offset(200f, 0f), center + Offset(50f, 0f), center + Offset(200f, 0f)) }
        compose.onNodeWithText("Done").assertIsNotEnabled()
        shot("editor-again")
    }

    @Test fun findsClothesByColourSeasonAndWords() {
        addItem("a", shirts, GarmentColor.Red, Season.Summer, "linen shirt")
        addItem("b", jumpers, GarmentColor.Blue, Season.Winter, "wool jumper")
        addItem("c", trainers, GarmentColor.Blue, Season.Summer, "trainers")
        val shirt = hasContentDescription("Tops, Shirts, red, linen shirt")
        val jumper = hasContentDescription("Tops, Jumpers, blue, wool jumper")
        val shoes = hasContentDescription("Shoes, Trainers, blue, trainers")
        compose.waitUntilAtLeastOneExists(shoes, 10_000)

        compose.onNodeWithContentDescription("Filter").performClick()
        await("Season")
        compose.onNodeWithContentDescription("Blue").performClick()
        await("Show 2 items")
        tap("Summer")
        await("Show 1 item")
        shot("filter")
        tap("Show 1 item")
        compose.waitUntilDoesNotExist(jumper, 10_000)
        compose.onNode(shoes).assertIsDisplayed()

        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithText("Search your clothes").performTextInput("wool")
        await("Nothing matches")
        shot("nothing")
        tap("Show all clothes")
        compose.waitUntilAtLeastOneExists(shirt, 10_000)
        shot("wardrobe")
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithText("Search your clothes").performTextInput("JUMPER")
        compose.waitUntilDoesNotExist(shirt, 10_000)
        compose.onNode(jumper).assertIsDisplayed()
        shot("search")
    }

    @Test fun offersAnUpdateOverTheWardrobeAndAnswersInSettings() {
        fun show(state: UpdateState) = compose.runOnUiThread { app.updater.state = state }
        val release = Release("9.0.0", "https://example.com/wardrobe.apk", 47_000_000, null, "https://example.com/page")
        await("No clothes yet")
        show(UpdateState.Available(release))
        await("Update available")
        shot("update-available")
        tap("Later")
        compose.waitUntilDoesNotExist(hasText("Update available"), 10_000)

        val phone = shadowOf(compose.activity)
        show(UpdateState.NeedsPermission(release))
        await("Allow updates")
        tap("Open settings")
        assertEquals("android.settings.MANAGE_UNKNOWN_APP_SOURCES" to "package:${app.packageName}", phone.nextStartedActivity.let { it.action to it.dataString })

        show(UpdateState.Downloading(release, 0.4f))
        await("Downloading the update")
        tap("Cancel")
        compose.waitUntilDoesNotExist(hasText("Downloading the update"), 10_000)

        // Android's installer opens by itself, once, and may read the file.
        val file = File(app.cacheDir, "updates/test.apk").apply { parentFile!!.mkdirs(); writeText("apk") }
        show(UpdateState.Ready(release, file))
        await("Ready to install")
        val opened = phone.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW to "application/vnd.android.package-archive", opened.action to opened.type)
        assertEquals("content://${app.packageName}.files/updates/test.apk", opened.dataString)
        assertTrue(opened.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertNull(phone.nextStartedActivity)
        tap("Install")
        assertEquals(opened.data, phone.nextStartedActivity.data)

        show(UpdateState.Failed(release, "Couldn't download the update."))
        await("Open release page")
        shot("update-failed")
        tap("Open release page")
        assertEquals(release.page, phone.nextStartedActivity.dataString)

        compose.onNodeWithContentDescription("Settings").performClick()
        await("Check for updates")
        show(UpdateState.UpToDate)
        await("You have the latest version, ${BuildConfig.VERSION_NAME}")
        shot("update-settings")
    }

    @Config(qualifiers = TALL)
    @Test fun buildsLabelsFindsAndSharesAnOutfit() {
        addItem("jeans", jeansId, GarmentColor.Blue, Season.Winter, "jeans")
        val jeans = hasContentDescription("Bottoms, Jeans, blue, jeans")
        compose.waitUntilAtLeastOneExists(jeans, 10_000)
        compose.onNode(jeans).performClick()
        await("New outfit with this")
        compose.onNodeWithText("New outfit with this").performClick()

        // It opens with the jeans on the canvas, and leaving right away asks nothing.
        await("Save")
        compose.onNodeWithText("Save").assertIsEnabled()
        shot("new-outfit")
        compose.onNodeWithContentDescription("Close").performClick()
        await("New outfit with this")
        // The dialog that names an outfit can't be shown here: a text field in a dialog never settles
        // on a computer. StorageTest covers the saving itself.
        val outfit = Outfit(name = "Outfit 1", createdAt = 1, occasions = setOf(Occasion.Work).toOccasionMask())
        val piece = Piece(outfitId = 0, itemId = items.single().id, x = 0.5f, y = 0.5f, width = 0.6f, rotation = 0f, z = 0)
        runBlocking { app.repository.saveOutfit(outfit, listOf(piece)) }
        await("Outfits with this")
        await("Outfit 1")
        compose.onNodeWithText("Outfit 1")
        shot("item-outfits")
        compose.onNodeWithContentDescription("Back").performClick()

        await("Outfits")
        tap("Outfits")
        compose.waitUntilAtLeastOneExists(hasText("Work"), 10_000)
        shot("outfits")
        compose.onNodeWithContentDescription("Filter").performClick()
        await("Occasion")
        tap("Sport")
        await("Show 0 outfits")
        shot("outfit-filter")
        tap("Show 0 outfits")
        await("Nothing matches")
        tap("Show all outfits")
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithText("Search your outfits").performTextInput("jeans")
        await("Outfit 1")

        compose.onNodeWithContentDescription("Options for Outfit 1").performClick()
        await("Share picture")
        shot("outfit-menu")
        tap("Share picture")
        var sent: Intent? = null
        compose.waitUntil(10_000) { shadowOf(compose.activity).nextStartedActivity?.also { sent = it } != null }
        assertEquals(Intent.ACTION_CHOOSER, sent!!.action)
    }

    @Test fun remindsAboutABackupUntilPutOff() {
        addItem("shirt", shirts, GarmentColor.Red, Season.Summer, "")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Tops, Shirts, red"), 10_000)
        compose.onAllNodesWithText("Time for a backup").assertCountEquals(0)
        runBlocking { app.repository.updateItem(items.single().copy(createdAt = System.currentTimeMillis() - 40L * 24 * 60 * 60 * 1000)) }
        await("Time for a backup")
        shot("backup-reminder")
        tap("Back up")
        await("Export everything")
        compose.onNodeWithContentDescription("Back").performClick()
        await("Time for a backup")
        tap("Later")
        compose.waitUntilDoesNotExist(hasText("Time for a backup"), 10_000)
    }

    @Test fun choosingACategoryShowsItsSubCategoriesAndAWayBack() {
        addItem("a", shirts, GarmentColor.Red, Season.Summer, "")
        addItem("b", jumpers, GarmentColor.Blue, Season.Winter, "")
        addItem("c", trainers, GarmentColor.Blue, Season.Summer, "")
        val shirt = hasContentDescription("Tops, Shirts, red")
        val jumper = hasContentDescription("Tops, Jumpers, blue")
        val shoes = hasContentDescription("Shoes, Trainers, blue")
        compose.waitUntilAtLeastOneExists(shoes, 10_000)
        tap("Tops")
        await("Long sleeves")
        compose.onNodeWithText("Bottoms").assertDoesNotExist()
        compose.onNode(shirt).assertIsDisplayed()
        compose.onNode(jumper).assertIsDisplayed()
        compose.onNode(shoes).assertDoesNotExist()
        shot("subs")
        tap("Shirts")
        compose.waitUntilDoesNotExist(jumper, 10_000)
        compose.onNode(shirt).assertIsDisplayed()
        tap("Long sleeves")
        await("No long sleeves yet")
        tap("All")
        compose.waitUntilAtLeastOneExists(jumper, 10_000)
        compose.onNodeWithContentDescription("Tops, back to all categories").performClick()
        await("Bottoms")
        compose.onNode(shoes).assertIsDisplayed()
        // The phone's Back button leads back too, instead of closing the app.
        tap("Bottoms")
        await("Jeans")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        await("Bottoms")

        // The sheet for picking clothes for an outfit works the same way.
        tap("Outfits")
        tap("New outfit")
        compose.waitUntilAtLeastOneExists(hasContentDescription("All clothes"), 10_000)
        compose.onNodeWithContentDescription("All clothes").performClick()
        await("Tops")
        tap("Tops")
        await("T-shirts")
        tap("T-shirts")
        compose.waitForIdle()
        shot("outfit-sheet")
        compose.onNodeWithContentDescription("Tops, back to all categories").assertIsDisplayed()
    }

    @Config(qualifiers = TALL)
    @Test fun makesCategoriesWhileAddingAnItem() {
        await("Choose from gallery")
        tap("Choose from gallery")
        answerPicker(testPhoto(app, "one"))
        await("Use photo")
        tap("Use photo")
        tap("New category")
        await("Its first sub-category")
        fun type(label: String, text: String) = compose.onNode(hasText(label) and hasSetTextAction()).performTextInput(text)
        type("New category", "tops")
        await("There is already one called tops.")
        compose.onNodeWithText("Add").assertIsNotEnabled()
        type("New category", "wear") // Now "topswear" or "weartops", either way new.
        compose.onNodeWithText("Add").assertIsNotEnabled() // It needs a sub-category.
        type("Its first sub-category", "Capes")
        shot("new-category")
        compose.onNodeWithText("Add").performClick()
        await("New sub-category")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Capes").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Save item").assertIsEnabled()

        compose.onNodeWithText("New sub-category").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction() and hasText("New sub-category of", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction() and hasText("New sub-category of", substring = true)).performTextInput("Ponchos")
        compose.onNodeWithText("Save item").assertIsNotEnabled() // Not until it is added or cancelled.
        compose.onNodeWithText("Add").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Save item") and isEnabled(), 10_000)
        tap("Save item")
        compose.waitUntil(10_000) { items.size == 1 }
        assertEquals("Ponchos", runBlocking { app.repository.snapshot() }.let { s -> s.categories.single { it.id == s.items.single().categoryId }.name })
    }

    @Test fun managesCategoriesInSettings() {
        addItem("a", shirts, GarmentColor.Red, Season.Summer, "")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Tops, Shirts, red"), 10_000)
        compose.onNodeWithContentDescription("Settings").performClick()
        await("Categories")
        tap("Categories")
        await("7 sub-categories, 1 item")
        shot("categories")
        tap("Tops")
        await("Polos")

        compose.onNodeWithContentDescription("Options for Polos").performClick()
        await("Rename")
        tap("Rename")
        compose.onNode(hasSetTextAction()).performTextReplacement("Polo shirts")
        tap("Rename")
        await("Polo shirts")
        shot("subcategories")

        // Its clothes have to go somewhere first.
        compose.onNodeWithContentDescription("Options for Shirts").performClick()
        await("Delete")
        tap("Delete")
        await("Where should its 1 item go?")
        compose.onNodeWithText("Move and delete").assertIsNotEnabled()
        shot("delete-category")
        compose.onNode(hasText("Hoodies") and isSelectable()).performClick()
        tap("Move and delete")
        compose.waitUntil(10_000) { items.single().categoryId == startingId("Tops", "Hoodies") }
        compose.waitUntilDoesNotExist(hasContentDescription("Options for Shirts"), 10_000)
    }
}

/** Room for a whole form: with this test clock, performScrollTo never returns, on any screen that scrolls. */
private const val TALL = "w411dp-h1500dp-420dpi"
