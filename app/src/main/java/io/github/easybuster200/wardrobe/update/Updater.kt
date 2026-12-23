package io.github.easybuster200.wardrobe.update

import android.content.Context
import android.content.pm.PackageInfo
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import io.github.easybuster200.wardrobe.BuildConfig
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.ui.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val release: Release) : UpdateState
    /** The phone doesn't let this app install apps yet. */
    data class NeedsPermission(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** Downloaded and checked. [file] can be opened with Android's installer. */
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val release: Release, val message: String) : UpdateState
}

/**
 * Finds new versions on GitHub, downloads them into the app's own cache and checks them. Android's
 * installer then asks the user, and only accepts a file signed with the same key as this app.
 */
class Updater(
    private val context: Context,
    private val repository: Repository,
    private val scope: CoroutineScope,
    private val latestUrl: String = "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases/latest",
    private val installed: String = BuildConfig.VERSION_NAME,
    private val readApk: (File) -> PackageInfo? = { context.packageManager.getPackageArchiveInfo(it.path, 0) },
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        @VisibleForTesting internal set
    private var job: Job? = null
    private var tidied = false
    private val folder = File(context.cacheDir, "updates")

    /**
     * Deletes what earlier updates left behind, once each time the app starts. Called by the screen
     * rather than the application, which Android may also start just to let the installer read the file.
     */
    fun removeOldDownloads() {
        if (tidied) return
        tidied = true
        folder.deleteRecursively()
    }

    /** The quiet check when the app opens: at most once a day, and silent unless there is an update. */
    fun checkDaily() {
        if (job?.isActive == true || state != UpdateState.Idle) return
        job = scope.launch {
            if (System.currentTimeMillis() - repository.lastUpdateCheck() in 0 until DAY) return@launch
            // Without a connection, try again the next time the app opens.
            val release = try { newerRelease() } catch (e: CancellationException) { throw e } catch (e: Exception) { return@launch }
            if (release == null) repository.setLastUpdateCheck(System.currentTimeMillis())
            else state = UpdateState.Available(release)
        }
    }

    /** The check asked for in Settings, which always answers. */
    fun checkNow() {
        job?.cancel()
        state = UpdateState.Checking
        job = scope.launch {
            state = try {
                newerRelease()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.CheckFailed
            }
        }
    }

    /** Closes the question or stops the download. An update that was put off is offered again tomorrow. */
    fun dismiss() {
        job?.cancel()
        folder.deleteRecursively()
        state = UpdateState.Idle
        scope.launch { repository.setLastUpdateCheck(System.currentTimeMillis()) }
    }

    /** Forgets the answer to a check once its screen closes. */
    fun clearAnswer() {
        if (state == UpdateState.UpToDate || state == UpdateState.CheckFailed) state = UpdateState.Idle
    }

    /** Downloads [release], once the phone lets this app install apps. */
    fun install(release: Release) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(release)
            return
        }
        job?.cancel()
        state = UpdateState.Downloading(release, 0f)
        job = scope.launch {
            state = try {
                UpdateState.Ready(release, withContext(Dispatchers.IO) { download(release) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: RejectedException) {
                UpdateState.Failed(release, "The download isn't the version it should be, so it was deleted.")
            } catch (e: Exception) {
                UpdateState.Failed(release, errorText(e, "Couldn't download the update. Check your connection."))
            }
        }
    }

    fun installerFailed(release: Release) {
        state = UpdateState.Failed(release, "Couldn't open Android's installer.")
    }

    private class RejectedException : Exception()

    private suspend fun download(release: Release): File {
        val job = currentCoroutineContext()
        folder.mkdirs()
        // A name of its own, so a cancelled download can't touch the one that follows it.
        val file = File(folder, "${UUID.randomUUID()}.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            val connection = open(release.url)
            try {
                file.outputStream().use { out ->
                    val input = connection.inputStream
                    val buffer = ByteArray(64 * 1024)
                    var shown = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        job.ensureActive()
                        done += count
                        if (done > release.size) throw RejectedException()
                        out.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val percent = (done * 100 / release.size).toInt()
                        if (percent != shown) {
                            shown = percent
                            withContext(Dispatchers.Main) { state = UpdateState.Downloading(release, percent / 100f) }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (done < release.size) throw IOException("Connection lost")
            check(release, file, digest.digest().joinToString("") { "%02x".format(it) })
            job.ensureActive()
            return file
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }

    /** The file must be what GitHub lists, and a version of this app no older than the installed one. */
    private fun check(release: Release, file: File, sum: String) {
        if (!sum.equals(release.sha256, ignoreCase = true)) throw RejectedException()
        val apk = readApk(file) ?: throw RejectedException()
        val current = context.packageManager.getPackageInfo(context.packageName, 0)
        val fits = apk.packageName == context.packageName && apk.versionName == release.version &&
            PackageInfoCompat.getLongVersionCode(apk) >= PackageInfoCompat.getLongVersionCode(current)
        if (!fits) throw RejectedException()
    }

    private suspend fun newerRelease(): Release? = withContext(Dispatchers.IO) {
        val text = open(latestUrl).run { try { inputStream.bufferedReader().readText() } finally { disconnect() } }
        Release.parse(text)?.takeIf { it.isNewerThan(installed) }
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Wardrobe")
        if (connection.responseCode != 200) {
            connection.disconnect()
            throw IOException("Server answered ${connection.responseCode}")
        }
        return connection
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
