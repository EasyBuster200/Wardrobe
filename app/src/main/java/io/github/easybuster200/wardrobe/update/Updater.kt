package io.github.easybuster200.wardrobe.update

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.easybuster200.wardrobe.BuildConfig
import io.github.easybuster200.wardrobe.data.Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val release: Release) : UpdateState
}

/**
 * Finds new versions on GitHub. Downloading and installing are left to the browser and Android,
 * because Play Protect blocks apps that can install packages.
 */
class Updater(
    private val repository: Repository,
    private val scope: CoroutineScope,
    private val latestUrl: String = "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases/latest",
    private val installed: String = BuildConfig.VERSION_NAME,
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        @VisibleForTesting internal set
    private var job: Job? = null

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

    /** Closes the question. An update that was put off is offered again tomorrow. */
    fun dismiss() {
        job?.cancel()
        state = UpdateState.Idle
        scope.launch { repository.setLastUpdateCheck(System.currentTimeMillis()) }
    }

    /** Forgets the answer to a check once its screen closes. */
    fun clearAnswer() {
        if (state == UpdateState.UpToDate || state == UpdateState.CheckFailed) state = UpdateState.Idle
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
