package io.github.easybuster200.wardrobe.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.withTransaction
import io.github.easybuster200.wardrobe.image.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

enum class ThemeMode(val label: String) { System("Follow phone"), Light("Light"), Dark("Dark") }

private val Context.settings by preferencesDataStore("settings")
private val THEME = stringPreferencesKey("theme")
private val LAST_BACKUP = longPreferencesKey("lastBackup")
private val BACKUP_SNOOZE = longPreferencesKey("backupSnoozedUntil")
private val UPDATE_CHECK = longPreferencesKey("lastUpdateCheck")

class Repository(private val context: Context) {
    val appContext: Context get() = context

    private val db = Room.databaseBuilder(context, WardrobeDatabase::class.java, "wardrobe.db").build()
    private val dao = db.dao()

    val imageDir = File(context.filesDir, "images").apply { mkdirs() }

    val items = dao.items()
    val outfits = dao.outfits()
    val pieces = dao.pieces()

    val themeMode = context.settings.data.map { prefs ->
        ThemeMode.entries.firstOrNull { it.name == prefs[THEME] } ?: ThemeMode.System
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settings.edit { it[THEME] = mode.name }
    }

    val backupTimes = context.settings.data.map { BackupTimes(it[LAST_BACKUP] ?: 0, it[BACKUP_SNOOZE] ?: 0) }

    private suspend fun setLastBackup(time: Long) {
        context.settings.edit { it[LAST_BACKUP] = time }
    }

    suspend fun snoozeBackupReminder(until: Long) {
        context.settings.edit { it[BACKUP_SNOOZE] = until }
    }

    suspend fun lastUpdateCheck(): Long = context.settings.data.first()[UPDATE_CHECK] ?: 0

    suspend fun setLastUpdateCheck(time: Long) {
        context.settings.edit { it[UPDATE_CHECK] = time }
    }

    fun file(name: String) = File(imageDir, name)

    suspend fun item(id: Long) = dao.item(id)
    suspend fun outfit(id: Long) = dao.outfit(id)
    suspend fun piecesOf(outfitId: Long) = dao.piecesOf(outfitId)
    suspend fun outfitsUsing(itemId: Long) = dao.outfitsUsing(itemId)

    /** Copies [picture] into storage, lets [record] save it in the database, and tidies up if that fails. */
    private suspend fun <T> store(picture: Picture, record: suspend (Item.() -> Item) -> T): T {
        val id = UUID.randomUUID().toString()
        val photoName = "$id.jpg"
        val cutoutName = "$id.png"
        try {
            picture.photo.copyTo(file(photoName))
            picture.cutout?.copyTo(file(cutoutName))
            return record {
                copy(
                    image = if (picture.cutout != null) cutoutName else photoName, isCutout = picture.cutout != null,
                    photo = photoName, cropLeft = picture.crop?.left, cropTop = picture.crop?.top,
                )
            }
        } catch (e: Exception) {
            file(photoName).delete()
            file(cutoutName).delete()
            throw e
        }
    }

    // Saves run to the end even if the screen closes, so files and database can't disagree.
    suspend fun addItem(
        picture: Picture, category: Category, color: GarmentColor?, seasons: Int, notes: String,
    ): Long = withContext(Dispatchers.IO + NonCancellable) {
        val item = Item(
            image = "", isCutout = false, photo = "", category = category, color = color, seasons = seasons,
            notes = notes.trim(), createdAt = System.currentTimeMillis(),
        )
        store(picture) { withPicture -> dao.insertItem(item.withPicture()) }
    }

    /** Saves changed details and, when [picture] is given, a changed picture. */
    suspend fun updateItem(item: Item, picture: Picture? = null) = withContext(Dispatchers.IO + NonCancellable) {
        val details = item.copy(notes = item.notes.trim())
        if (picture == null) {
            dao.updateItem(details)
            return@withContext
        }
        val before = picture.before
        val after = picture.crop ?: Images.bounds(picture.photo)
        store(picture) { withPicture ->
            db.withTransaction {
                dao.updateItem(details.withPicture())
                if (before != null && after != null) {
                    dao.updatePieces(dao.piecesUsing(item.id).map { it.refit(before, after) })
                }
            }
        }
        file(item.image).delete()
        file(item.photo).delete()
    }

    suspend fun deleteItem(item: Item) = withContext(Dispatchers.IO) {
        dao.deleteItem(item.id)
        file(item.image).delete()
        file(item.photo).delete()
    }

    /** Creates the outfit when [outfit] has id 0, otherwise replaces its pieces. */
    suspend fun saveOutfit(outfit: Outfit, pieces: List<Piece>): Long = db.withTransaction {
        val id = if (outfit.id == 0L) dao.insertOutfit(outfit)
        else outfit.id.also { dao.updateOutfit(outfit); dao.deletePieces(it) }
        dao.insertPieces(pieces.map { it.copy(id = 0, outfitId = id) })
        id
    }

    suspend fun duplicateOutfit(outfit: Outfit) {
        saveOutfit(
            outfit.copy(id = 0, name = "${outfit.name} copy", createdAt = System.currentTimeMillis()),
            dao.piecesOf(outfit.id),
        )
    }

    suspend fun deleteOutfit(id: Long) = dao.deleteOutfit(id)

    suspend fun snapshot() = db.withTransaction { Snapshot(dao.allItems(), dao.allOutfits(), dao.allPieces()) }

    suspend fun export(uri: Uri, progress: (Int, Int) -> Unit) = withContext(Dispatchers.IO) {
        // Noted before reading, so anything added while exporting still counts as not backed up.
        val started = System.currentTimeMillis()
        val snapshot = snapshot()
        val job = coroutineContext
        try {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("Can't open")
            BackupFormat.write(snapshot, imageDir, out) { done, total ->
                job.ensureActive()
                progress(done, total)
            }
        } catch (e: Exception) {
            // Don't leave half a backup behind.
            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
            throw e
        }
        setLastBackup(started)
    }

    private val stagingDir get() = File(context.cacheDir, "restore")

    /** First half of a restore: unpack and check, without changing anything. */
    suspend fun stageRestore(uri: Uri, progress: (Int) -> Unit): Snapshot = withContext(Dispatchers.IO) {
        stagingDir.deleteRecursively()
        stagingDir.mkdirs()
        val job = coroutineContext
        val input = context.contentResolver.openInputStream(uri) ?: throw BadBackupException("Can't open")
        input.use {
            BackupFormat.read(it, stagingDir) { count ->
                job.ensureActive()
                progress(count)
            }
        }
    }

    /**
     * Second half: swap in the staged wardrobe. New pictures are copied in first and old ones
     * removed only after the database has committed, so a failure leaves the old wardrobe whole.
     */
    suspend fun commitRestore(staged: Snapshot) = withContext(Dispatchers.IO) {
        val prefix = "r${System.currentTimeMillis()}_"
        val renamed = staged.items.map {
            it.copy(image = prefix + it.image, photo = prefix + it.photo)
        }
        try {
            staged.items.zip(renamed).forEach { (old, new) ->
                File(stagingDir, old.image).copyTo(file(new.image), overwrite = true)
                val photo = File(stagingDir, old.photo)
                if (photo.isFile) photo.copyTo(file(new.photo), overwrite = true)
            }
            db.withTransaction {
                dao.clearPieces()
                dao.clearOutfits()
                dao.clearItems()
                dao.insertItems(renamed)
                dao.insertOutfits(staged.outfits)
                dao.insertPieces(staged.pieces.map { it.copy(id = 0) })
            }
        } catch (e: Exception) {
            imageDir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
            throw e
        }
        val keep = renamed.flatMap { listOf(it.image, it.photo) }.toSet()
        imageDir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        discardRestore()
        // What is on the phone now is exactly what the backup holds.
        setLastBackup(System.currentTimeMillis())
    }

    fun discardRestore() {
        stagingDir.deleteRecursively()
    }
}
