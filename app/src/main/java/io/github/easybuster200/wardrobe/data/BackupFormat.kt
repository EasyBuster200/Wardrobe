package io.github.easybuster200.wardrobe.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class Snapshot(val items: List<Item>, val outfits: List<Outfit>, val pieces: List<Piece>, val categories: List<Category>)

class BadBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A backup is a zip holding wardrobe.json and an images/ folder. */
object BackupFormat {
    private const val MANIFEST = "wardrobe.json"
    private const val IMAGES = "images/"
    /** 2 added the categories, which were fixed before. */
    private const val VERSION = 2
    private val SAFE_NAME = Regex("[A-Za-z0-9_-]+\\.(png|jpg)")

    fun write(snapshot: Snapshot, imageDir: File, out: OutputStream, progress: (Int, Int) -> Unit) {
        val names = snapshot.items.flatMap { listOf(it.image, it.photo) }.distinct()
            .filter { File(imageDir, it).isFile }
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(toJson(snapshot).toString().toByteArray())
            zip.closeEntry()
            names.forEachIndexed { index, name ->
                zip.putNextEntry(ZipEntry(IMAGES + name))
                File(imageDir, name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                progress(index + 1, names.size)
            }
        }
    }

    /**
     * Unpacks into the empty directory [stagingDir] and returns the contents. Nothing else is
     * touched, so a damaged file leaves the wardrobe as it was.
     */
    fun read(input: InputStream, stagingDir: File, progress: (Int) -> Unit): Snapshot {
        var manifest: String? = null
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var count = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == MANIFEST) {
                        manifest = zip.readBytes().decodeToString()
                    } else if (entry.name.startsWith(IMAGES)) {
                        val name = entry.name.removePrefix(IMAGES)
                        // Only plain file names, so an entry can't be written outside the folder.
                        if (!SAFE_NAME.matches(name)) throw BadBackupException("Unexpected entry ${entry.name}")
                        File(stagingDir, name).outputStream().use { zip.copyTo(it) }
                        progress(++count)
                    }
                }
            }
            val snapshot = fromJson(JSONObject(manifest ?: throw BadBackupException("No $MANIFEST")))
            validate(snapshot, stagingDir)
            return snapshot
        } catch (e: BadBackupException) {
            throw e
        } catch (e: java.io.IOException) {
            // Includes a full disk, which the caller reports differently.
            if (e.message.orEmpty().contains("ENOSPC")) throw e
            throw BadBackupException("Unreadable file", e)
        } catch (e: Exception) {
            throw BadBackupException("Unreadable file", e)
        }
    }

    private fun validate(s: Snapshot, dir: File) {
        val itemIds = s.items.map { it.id }.toSet()
        val outfitIds = s.outfits.map { it.id }.toSet()
        val categories = Categories(s.categories)
        val categoriesFit = s.categories.map { it.id }.toSet().size == s.categories.size &&
            s.categories.all { it.parentId == null || categories[it.parentId]?.let { main -> main.parentId == null } == true } &&
            categories.mains.isNotEmpty() && s.items.all { categories[it.categoryId] != null }
        val ok = categoriesFit && itemIds.size == s.items.size && outfitIds.size == s.outfits.size &&
            s.pieces.all { it.itemId in itemIds && it.outfitId in outfitIds } &&
            s.items.all { File(dir, it.image).isFile }
        if (!ok) throw BadBackupException("Backup is incomplete")
    }

    private fun toJson(s: Snapshot) = JSONObject()
        .put("version", VERSION)
        .put("items", JSONArray(s.items.map {
            JSONObject().put("id", it.id).put("image", it.image).put("isCutout", it.isCutout)
                .put("photo", it.photo).put("categoryId", it.categoryId).put("color", it.color?.name)
                .put("seasons", it.seasons).put("notes", it.notes).put("createdAt", it.createdAt)
                .put("cropLeft", it.cropLeft).put("cropTop", it.cropTop)
        }))
        .put("categories", JSONArray(s.categories.map {
            JSONObject().put("id", it.id).put("name", it.name).put("position", it.position).put("parentId", it.parentId)
        }))
        .put("outfits", JSONArray(s.outfits.map {
            JSONObject().put("id", it.id).put("name", it.name).put("createdAt", it.createdAt)
                .put("occasions", it.occasions).put("seasons", it.seasons)
        }))
        .put("pieces", JSONArray(s.pieces.map {
            JSONObject().put("outfitId", it.outfitId).put("itemId", it.itemId)
                .put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("width", it.width.toDouble())
                .put("rotation", it.rotation.toDouble()).put("z", it.z)
        }))

    private fun fromJson(json: JSONObject): Snapshot {
        if (json.getInt("version") > VERSION) throw BadBackupException("Made by a newer version")
        fun objects(key: String) = json.getJSONArray(key).let { a -> List(a.length()) { a.getJSONObject(it) } }
        fun name(o: JSONObject, key: String) = o.getString(key).also {
            if (!SAFE_NAME.matches(it)) throw BadBackupException("Unexpected file name")
        }
        // Older backups name one of the main categories instead.
        val older = json.getInt("version") < 2
        val categories = if (older) STARTING_CATEGORIES else objects("categories").map {
            Category(it.getLong("id"), it.getString("name"), it.getInt("position"), if (it.has("parentId")) it.getLong("parentId") else null)
        }
        fun categoryOf(o: JSONObject) =
            if (older) categories.first { it.parentId == null && it.name == o.getString("category") }.id else o.getLong("categoryId")
        return Snapshot(
            categories = categories,
            items = objects("items").map {
                Item(
                    id = it.getLong("id"), image = name(it, "image"), isCutout = it.getBoolean("isCutout"),
                    photo = name(it, "photo"), categoryId = categoryOf(it),
                    color = if (it.has("color")) GarmentColor.valueOf(it.getString("color")) else null,
                    seasons = it.getInt("seasons"), notes = it.getString("notes"), createdAt = it.getLong("createdAt"),
                    // Missing from backups made before version 1.1.
                    cropLeft = if (it.has("cropLeft")) it.getInt("cropLeft") else null,
                    cropTop = if (it.has("cropTop")) it.getInt("cropTop") else null,
                )
            },
            outfits = objects("outfits").map {
                // Occasions and seasons are missing from backups made before version 1.3.
                Outfit(it.getLong("id"), it.getString("name"), it.getLong("createdAt"), it.optInt("occasions"), it.optInt("seasons"))
            },
            pieces = objects("pieces").map {
                Piece(
                    outfitId = it.getLong("outfitId"), itemId = it.getLong("itemId"),
                    x = it.getDouble("x").toFloat(), y = it.getDouble("y").toFloat(),
                    width = it.getDouble("width").toFloat(), rotation = it.getDouble("rotation").toFloat(),
                    z = it.getInt("z"),
                )
            },
        )
    }
}
