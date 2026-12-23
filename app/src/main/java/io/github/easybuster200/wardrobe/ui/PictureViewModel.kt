package io.github.easybuster200.wardrobe.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Picture
import io.github.easybuster200.wardrobe.image.Images
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface Draft {
    data object Loading : Draft
    data class Processing(val photo: File) : Draft
    data class Ready(val picture: Picture) : Draft
    data class NoCutout(val photo: File) : Draft
    data class Failed(val message: String) : Draft
}

/** Prepares pictures, one draft per position in the list being added, so rotating the phone doesn't restart the work. */
class PictureViewModel(app: Application) : AndroidViewModel(app) {
    val drafts = mutableStateMapOf<Int, Draft>()
    private val jobs = HashMap<Int, Job>()
    private val sources = HashMap<Int, Pair<Uri, Int>>()
    // One at a time, so the next photos don't slow down or crowd out the one on screen.
    private val turn = Mutex()
    private val root = File(app.cacheDir, "draft/${UUID.randomUUID()}")

    private fun folder(index: Int) = File(root, "$index")

    fun newCutoutFile(index: Int) = File(folder(index).apply { mkdirs() }, "${UUID.randomUUID()}.png")

    /** [take] tells retakes apart, because the camera always writes to the same file. */
    fun start(index: Int, uri: Uri, take: Int) {
        if (uri to take == sources[index]) return
        sources[index] = uri to take
        jobs[index]?.cancel()
        drafts[index] = Draft.Loading
        val app = getApplication<WardrobeApp>()
        jobs[index] = viewModelScope.launch {
            val photo = File(folder(index), "${UUID.randomUUID()}.jpg")
            val bitmap = try {
                withContext(Dispatchers.IO) {
                    folder(index).mkdirs()
                    Images.decode(app, uri).also { Images.save(it, photo) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                drafts[index] = Draft.Failed(errorText(e, "Couldn't read that picture."))
                return@launch
            } catch (e: OutOfMemoryError) {
                drafts[index] = Draft.Failed("That picture is too large for this phone.")
                return@launch
            }
            drafts[index] = Draft.Processing(photo)
            val picture = turn.withLock {
                withContext(Dispatchers.Default) {
                    try {
                        app.segmenter.cutout(bitmap)?.let { result ->
                            ensureActive()
                            Picture(photo, newCutoutFile(index).also { Images.save(result.bitmap, it) }, result.crop)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        android.util.Log.w("Wardrobe", "Background removal failed", e)
                        null
                    }
                }
            }
            drafts[index] = if (picture != null) Draft.Ready(picture) else Draft.NoCutout(photo)
        }
    }

    fun keepOriginal(index: Int) {
        val picture = when (val d = drafts[index]) {
            is Draft.Processing -> Picture(d.photo, null, null)
            is Draft.NoCutout -> Picture(d.photo, null, null)
            is Draft.Ready -> d.picture.copy(cutout = null, crop = null)
            else -> return
        }
        use(index, picture)
    }

    fun use(index: Int, picture: Picture) {
        jobs[index]?.cancel()
        drafts[index] = Draft.Ready(picture)
    }

    /** Frees the files of a draft that has been saved or skipped. */
    fun discard(index: Int) {
        jobs.remove(index)?.cancel()
        drafts.remove(index)
        folder(index).deleteRecursively()
    }

    override fun onCleared() {
        root.deleteRecursively()
    }
}

fun errorText(e: Throwable, fallback: String): String =
    if (generateSequence(e) { it.cause }.any { it.message.orEmpty().contains("ENOSPC") || it is android.database.sqlite.SQLiteFullException }) {
        "Not enough space to save. Free some and try again."
    } else fallback
