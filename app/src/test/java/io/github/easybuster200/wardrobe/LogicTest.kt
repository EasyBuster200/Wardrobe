package io.github.easybuster200.wardrobe

import java.util.zip.ZipInputStream
import io.github.easybuster200.wardrobe.ui.OutfitPicture
import io.github.easybuster200.wardrobe.data.toOccasionMask
import io.github.easybuster200.wardrobe.data.snoozeFrom
import io.github.easybuster200.wardrobe.data.isBackupDue
import io.github.easybuster200.wardrobe.data.BackupTimes
import io.github.easybuster200.wardrobe.data.OutfitFilter
import io.github.easybuster200.wardrobe.data.Occasion
import io.github.easybuster200.wardrobe.ui.View
import io.github.easybuster200.wardrobe.data.refit
import io.github.easybuster200.wardrobe.data.WardrobeFilter
import io.github.easybuster200.wardrobe.data.BackupFormat
import io.github.easybuster200.wardrobe.data.BadBackupException
import io.github.easybuster200.wardrobe.data.Crop
import io.github.easybuster200.wardrobe.data.Categories
import io.github.easybuster200.wardrobe.data.STARTING_CATEGORIES
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.Snapshot
import io.github.easybuster200.wardrobe.data.seasonsOf
import io.github.easybuster200.wardrobe.data.toMask
import io.github.easybuster200.wardrobe.image.Images
import io.github.easybuster200.wardrobe.image.Mask
import io.github.easybuster200.wardrobe.ui.Box
import io.github.easybuster200.wardrobe.ui.CanvasMath
import io.github.easybuster200.wardrobe.ui.nothingFits
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LogicTest {
    @get:Rule val temp = TemporaryFolder()

    private val item = Item(1, "a.png", true, "a.jpg", startingId("Tops", "Jumpers"), GarmentColor.Brown, 5, "wool \"jumper\"", 10)
    private val starting = Categories(STARTING_CATEGORIES)
    private val snapshot = Snapshot(
        listOf(item, item.copy(id = 2, image = "b.jpg", photo = "b.jpg", isCutout = false, color = null)),
        listOf(Outfit(3, "Outfit 1", 20)),
        listOf(Piece(outfitId = 3, itemId = 1, x = 0.5f, y = 0.25f, width = 0.4f, rotation = 15f, z = 0)),
        STARTING_CATEGORIES,
    )

    @Test fun backupRoundTrips() {
        val source = temp.newFolder()
        listOf("a.png", "a.jpg", "b.jpg").forEach { source.resolve(it).writeText(it) }
        val bytes = ByteArrayOutputStream()
        BackupFormat.write(snapshot, source, bytes) { _, _ -> }
        val staging = temp.newFolder()
        val restored = BackupFormat.read(ByteArrayInputStream(bytes.toByteArray()), staging) {}
        assertEquals(snapshot, restored)
        assertArrayEquals("a.png".toByteArray(), staging.resolve("a.png").readBytes())
    }

    @Test fun backupMissingAPictureIsRejected() {
        val bytes = ByteArrayOutputStream()
        BackupFormat.write(snapshot, temp.newFolder(), bytes) { _, _ -> }
        assertThrows(BadBackupException::class.java) {
            BackupFormat.read(ByteArrayInputStream(bytes.toByteArray()), temp.newFolder()) {}
        }
    }

    @Test fun garbageIsNotABackup() {
        assertThrows(BadBackupException::class.java) {
            BackupFormat.read(ByteArrayInputStream("hello".toByteArray()), temp.newFolder()) {}
        }
    }

    @Test fun backupCannotWriteOutsideItsFolder() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { it.putNextEntry(ZipEntry("images/../evil.png")); it.write(1) }
        val staging = temp.newFolder()
        assertThrows(BadBackupException::class.java) {
            BackupFormat.read(ByteArrayInputStream(bytes.toByteArray()), staging) {}
        }
        assertFalse(staging.parentFile!!.resolve("evil.png").exists())
    }

    @Test fun seasonsRoundTrip() {
        val seasons = setOf(Season.Spring, Season.Winter)
        assertEquals(seasons, seasonsOf(seasons.toMask()))
    }

    @Test fun maskNeedsAConfidentObject() {
        assertNull(Mask.toAlpha(floatArrayOf(0.1f, 0.2f, 0.1f)))
        assertArrayEquals(intArrayOf(0, 255), Mask.toAlpha(floatArrayOf(0f, 0.9f)))
    }

    @Test fun boundsFitTheOpaquePixels() {
        val box = Mask.bounds(10, 10) { x, y -> if (x in 2..4 && y in 5..8) 255 else 0 }
        assertEquals(Crop(2, 5, 3, 4), box)
        assertNull(Mask.bounds(4, 4) { _, _ -> 0 })
    }

    @Test fun hitTestingFollowsRotation() {
        val tall = Box(100f, 100f, 20f, 80f, 0f)
        assertTrue(CanvasMath.contains(tall, 100f, 135f))
        assertFalse(CanvasMath.contains(tall, 135f, 100f))
        assertTrue(CanvasMath.contains(tall.copy(rotation = 90f), 135f, 100f))
        assertTrue(CanvasMath.onCorner(tall, 111f, 141f, 5f))
        assertEquals(345f, CanvasMath.degrees(-15f), 0.001f)
    }

    @Test fun sampleSizeKeepsEnoughPixels() {
        assertEquals(1, Images.sampleSize(1600, 1200, 1600))
        assertEquals(2, Images.sampleSize(4000, 3000, 1600))
    }

    @Test fun backupKeepsCropsAndAcceptsOlderBackupsWithoutThem() {
        fun roundTrip(crop: Int?): Item {
            val source = temp.newFolder()
            listOf("a.png", "a.jpg").forEach { source.resolve(it).writeText(it) }
            val bytes = ByteArrayOutputStream()
            BackupFormat.write(Snapshot(listOf(item.copy(cropLeft = crop, cropTop = crop)), emptyList(), emptyList(), STARTING_CATEGORIES), source, bytes) { _, _ -> }
            return BackupFormat.read(ByteArrayInputStream(bytes.toByteArray()), temp.newFolder()) {}.items.single()
        }
        assertEquals(12, roundTrip(12).cropLeft)
        // Without a crop nothing is written, which is what version 1.0 produced.
        assertNull(roundTrip(null).cropLeft)
    }

    @Test fun filterCombinesChoices() {
        fun shows(filter: WardrobeFilter) = filter.matches(item, starting) // Brown tops for spring and autumn, wool "jumper"
        assertTrue(shows(WardrobeFilter()))
        assertFalse(shows(WardrobeFilter(categoryId = STARTING_CATEGORIES.single { it.name == "Shoes" }.id)))
        assertTrue(shows(WardrobeFilter(colors = setOf(GarmentColor.Red, GarmentColor.Brown))))
        assertFalse(shows(WardrobeFilter(colors = setOf(GarmentColor.Red))))
        assertTrue(shows(WardrobeFilter(seasons = setOf(Season.Spring, Season.Summer))))
        assertFalse(shows(WardrobeFilter(seasons = setOf(Season.Winter))))
        assertFalse(shows(WardrobeFilter(colors = setOf(GarmentColor.Brown), seasons = setOf(Season.Winter))))
    }

    @Test fun searchIgnoresCaseAccentsAndWordOrder() {
        val shirt = item.copy(notes = "Camisa de Algodão")
        assertTrue(WardrobeFilter(query = " algodao CAMISA ").matches(shirt, starting))
        assertTrue(WardrobeFilter(query = "brown top").matches(shirt, starting))
        assertFalse(WardrobeFilter(query = "camisa seda").matches(shirt, starting))
        assertFalse(WardrobeFilter(query = "  ").isNarrowed)
    }

    @Test fun recroppingLeavesTheGarmentWhereItWas() {
        val before = Crop(0, 0, 100, 200)
        val after = Crop(20, 40, 50, 100)
        // Where a point of the photo lands on the canvas, in canvas widths.
        fun place(p: Piece, crop: Crop, px: Float, py: Float): Pair<Float, Float> {
            val scale = p.width / crop.width
            val (dx, dy) = CanvasMath.rotate((px - crop.left - crop.width / 2f) * scale, (py - crop.top - crop.height / 2f) * scale, p.rotation)
            return p.x + dx to p.y * 4 / 3 + dy
        }
        for (rotation in listOf(0f, 30f, 90f)) {
            val piece = Piece(outfitId = 1, itemId = 1, x = 0.5f, y = 0.5f, width = 0.4f, rotation = rotation, z = 0)
            val (x0, y0) = place(piece, before, 45f, 70f)
            val (x1, y1) = place(piece.refit(before, after), after, 45f, 70f)
            assertEquals(x0, x1, 1e-4f)
            assertEquals(y0, y1, 1e-4f)
        }
    }

    @Test fun zoomingKeepsThePointUnderTheFingers() {
        val fit = View.fitting(300f, 400f, 1200f, 1600f)
        val zoomed = fit.moved(100f, 150f, 2f, 0f, 0f, fit.scale, 300f, 400f, 1200f, 1600f)
        assertEquals(fit.toPhoto(100f, 150f).x, zoomed.toPhoto(100f, 150f).x, 0.01f)
        assertEquals(fit.toPhoto(100f, 150f).y, zoomed.toPhoto(100f, 150f).y, 0.01f)
        // Never smaller than the screen allows.
        assertEquals(fit.scale, fit.moved(0f, 0f, 0.1f, 0f, 0f, fit.scale, 300f, 400f, 1200f, 1600f).scale, 0f)
    }

    @Test fun backupKeepsOutfitLabelsAndAcceptsOlderBackupsWithoutThem() {
        fun read(edit: (String) -> String): Outfit {
            val bytes = ByteArrayOutputStream()
            val labelled = Outfit(3, "O", 20, setOf(Occasion.Work).toOccasionMask(), setOf(Season.Autumn).toMask())
            BackupFormat.write(Snapshot(emptyList(), listOf(labelled), emptyList(), STARTING_CATEGORIES), temp.newFolder(), bytes) { _, _ -> }
            val json = ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { it.nextEntry; it.readBytes().decodeToString() }
            val edited = ByteArrayOutputStream()
            ZipOutputStream(edited).use { it.putNextEntry(ZipEntry("wardrobe.json")); it.write(edit(json).toByteArray()) }
            return BackupFormat.read(ByteArrayInputStream(edited.toByteArray()), temp.newFolder()) {}.outfits.single()
        }
        assertEquals("Work, Autumn", read { it }.labels)
        assertEquals("", read { it.replace(Regex(",?\"(occasions|seasons)\":\\d+"), "").replace("{,", "{") }.labels)
    }

    @Test fun outfitFilterLooksAtLabelsAndClothes() {
        val outfit = Outfit(1, "Friday", 1, setOf(Occasion.Work, Occasion.GoingOut).toOccasionMask(), setOf(Season.Winter).toMask())
        fun shows(filter: OutfitFilter) = filter.matches(outfit, listOf(item), starting)
        assertTrue(shows(OutfitFilter()))
        assertTrue(shows(OutfitFilter(occasions = setOf(Occasion.Work, Occasion.Sport))))
        assertFalse(shows(OutfitFilter(occasions = setOf(Occasion.Sport))))
        assertFalse(shows(OutfitFilter(occasions = setOf(Occasion.Work), seasons = setOf(Season.Summer))))
        assertTrue(shows(OutfitFilter(query = "friday jumper")))
        assertTrue(shows(OutfitFilter(query = "going out")))
        assertFalse(shows(OutfitFilter(query = "friday dress")))
    }

    @Test fun backupReminderWaitsAMonthAndOnlyForNewThings() {
        val day = 24 * 60 * 60 * 1000L
        val now = 1000 * day
        fun due(added: Long, last: Long = 0, snoozed: Long = 0) =
            BackupTimes(last, snoozed).isBackupDue(listOf(item.copy(createdAt = added)), emptyList(), now)
        assertFalse(BackupTimes(0, 0).isBackupDue(emptyList(), emptyList(), now))
        assertFalse(due(added = now - 29 * day))
        assertTrue(due(added = now - 31 * day))
        assertFalse("nothing new", due(added = now - 90 * day, last = now - 60 * day))
        assertTrue(due(added = now - day, last = now - 60 * day))
        assertFalse("recent backup", due(added = now - day, last = now - 5 * day))
        assertFalse("put off", due(added = now - 31 * day, snoozed = snoozeFrom(now - 6 * day)))
        assertTrue(due(added = now - 31 * day, snoozed = snoozeFrom(now - 8 * day)))
    }

    @Test fun pictureNamesAreSafe() {
        assertEquals("Verão  praia.png", OutfitPicture.fileName("Verão / praia?"))
        assertEquals("Outfit.png", OutfitPicture.fileName("../.."))
    }

    /** The list agreed with the owner of the app. */
    @Test fun aNewWardrobeStartsWithTheAgreedCategories() = assertEquals(
        """
        Tops: T-shirts, Long sleeves, Shirts, Polos, Tank tops, Jumpers, Hoodies
        Bottoms: Jeans, Trousers, Shorts, Skirts, Leggings, Joggers
        Dresses: Short dresses, Long dresses, Jumpsuits
        Outerwear: Jackets, Coats, Blazers, Raincoats, Gilets
        Shoes: Trainers, Boots, Sandals, Formal shoes, Heels
        Accessories: Bags, Belts, Hats, Scarves, Watches, Sunglasses, Jewellery
        """.trimIndent(),
        starting.mains.joinToString("\n") { main -> "${main.name}: ${starting.subsOf(main.id).joinToString { it.name }}" },
    )

    @Test fun filtersByCategoryOrSubCategory() {
        val tops = starting.mains.first().id
        fun shows(id: Long, of: Item = item) = WardrobeFilter(categoryId = id).matches(of, starting)
        assertTrue(shows(tops))
        assertTrue(shows(startingId("Tops", "Jumpers")))
        assertFalse(shows(startingId("Tops", "Hoodies")))
        // From before sub-categories existed.
        val old = item.copy(categoryId = tops)
        assertTrue(shows(tops, old))
        assertFalse(shows(startingId("Tops", "Jumpers"), old))
        assertEquals("Tops, brown, wool \"jumper\"", starting.describe(old))
        assertEquals("Tops, Jumpers, brown, wool \"jumper\"", starting.describe(item))
    }

    @Test fun categoryNamesMustBeNewWhereTheyAre() {
        val tops = starting.mains.first()
        assertNull(starting.problemWith("Swimwear", null))
        assertEquals("Enter a name.", starting.problemWith("  ", null))
        assertEquals("There is already one called TOPS.", starting.problemWith(" TOPS ", null))
        assertNull("renaming to itself", starting.problemWith("tops", null, except = tops.id))
        assertNull("same name elsewhere", starting.problemWith("Boots", tops.id))
        assertNotNull(starting.problemWith("hoodies", tops.id))
    }

    @Test fun readsBackupsFromBeforeCategoriesCouldChange() {
        val old = """{"version":1,"items":[{"id":1,"image":"a.jpg","isCutout":false,"photo":"a.jpg","category":"Shoes","seasons":0,"notes":"","createdAt":1}],"outfits":[],"pieces":[]}"""
        fun read(json: String): Snapshot {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(ZipEntry("wardrobe.json")); zip.write(json.toByteArray())
                zip.putNextEntry(ZipEntry("images/a.jpg")); zip.write(1)
            }
            return BackupFormat.read(ByteArrayInputStream(bytes.toByteArray()), temp.newFolder()) {}
        }
        val restored = read(old)
        assertEquals(STARTING_CATEGORIES, restored.categories)
        assertEquals("Shoes", starting[restored.items.single().categoryId]!!.name)
        // An item in a category that isn't there would break the wardrobe, so the file is refused.
        val broken = old.replace("\"version\":1", "\"version\":2,\"categories\":[{\"id\":1,\"name\":\"Tops\",\"position\":0}]")
            .replace("\"category\":\"Shoes\"", "\"categoryId\":9")
        assertThrows(BadBackupException::class.java) { read(broken) }
    }

    @Test fun anEmptyResultBlamesOnlyWhatIsInUse() {
        assertEquals("No clothes fit this search.", nothingFits("clothes", "wool", 0))
        assertEquals("No shoes fit this filter.", nothingFits("shoes", " ", 1))
        assertEquals("No outfits fit this search and these filters.", nothingFits("outfits", "wool", 2))
    }
}
