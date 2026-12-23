package io.github.easybuster200.wardrobe.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.image.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface Draft {
    data object Loading : Draft
    data class Processing(val photo: File) : Draft
    /** [cutout] is null when the original photo is being kept. */
    data class Ready(val photo: File, val cutout: File?) : Draft
    data class NoCutout(val photo: File) : Draft
    data class Failed(val message: String) : Draft
}

/** Holds the picture being prepared, so rotating the phone doesn't restart the work. */
class AddViewModel(app: Application) : AndroidViewModel(app) {
    var draft by mutableStateOf<Draft>(Draft.Loading)
        private set
    private var job: Job? = null
    private var source: Pair<Uri, Int>? = null
    private val folder = File(app.cacheDir, "draft/${UUID.randomUUID()}")

    /** [take] tells retakes apart, because the camera always writes to the same file. */
    fun start(uri: Uri, take: Int) {
        if (uri to take == source) return
        source = uri to take
        job?.cancel()
        draft = Draft.Loading
        val app = getApplication<WardrobeApp>()
        job = viewModelScope.launch {
            val photo = File(folder, "${UUID.randomUUID()}.jpg")
            val bitmap = try {
                withContext(Dispatchers.IO) {
                    folder.mkdirs()
                    Images.decode(app, uri).also { Images.save(it, photo) }
                }
            } catch (e: Exception) {
                draft = Draft.Failed(errorText(e, "Couldn't read that picture."))
                return@launch
            } catch (e: OutOfMemoryError) {
                draft = Draft.Failed("That picture is too large for this phone.")
                return@launch
            }
            draft = Draft.Processing(photo)
            val cutout = withContext(Dispatchers.Default) {
                try {
                    app.segmenter.cutout(bitmap)?.let { result ->
                        ensureActive()
                        File(folder, "${photo.nameWithoutExtension}.png").also { Images.save(result, it) }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    android.util.Log.w("Wardrobe", "Background removal failed", e)
                    null
                }
            }
            draft = if (cutout != null) Draft.Ready(photo, cutout) else Draft.NoCutout(photo)
        }
    }

    fun keepOriginal() {
        val photo = when (val d = draft) {
            is Draft.Processing -> d.photo
            is Draft.NoCutout -> d.photo
            is Draft.Ready -> d.photo
            else -> return
        }
        job?.cancel()
        draft = Draft.Ready(photo, null)
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }
}

fun errorText(e: Throwable, fallback: String): String =
    if (generateSequence(e) { it.cause }.any { it.message.orEmpty().contains("ENOSPC") || it is android.database.sqlite.SQLiteFullException }) {
        "Not enough space to save. Free some and try again."
    } else fallback
