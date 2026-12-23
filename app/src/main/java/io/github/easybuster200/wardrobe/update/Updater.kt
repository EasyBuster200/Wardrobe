package io.github.easybuster200.wardrobe.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import io.github.easybuster200.wardrobe.BuildConfig
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Repository
import io.github.easybuster200.wardrobe.ui.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data object Installing : UpdateState
    /** Android wants the user's permission; [intent] opens its question. */
    data class Confirm(val release: Release, val intent: Intent) : UpdateState
    data class Failed(val release: Release, val message: String) : UpdateState
}

/**
 * Finds new versions on GitHub and hands them to Android's installer. The download goes straight
 * into the installer's own storage, which Android empties, so no APK is left on the phone.
 * Android only accepts an update signed with the same key as the installed app.
 */
class Updater(
    private val context: Context,
    private val repository: Repository,
    private val scope: CoroutineScope,
    private val latestUrl: String = "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases/latest",
    private val installed: String = BuildConfig.VERSION_NAME,
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        @VisibleForTesting internal set
    private var job: Job? = null
    private var installing: Release? = null
    private var installingSession: Int? = null
    private val installer get() = context.packageManager.packageInstaller

    /** Clears downloads that were cut short, for example because the phone switched off. */
    fun removeLeftovers() {
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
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

    /** Closes the question, or stops the download. An update that was put off is offered again tomorrow. */
    fun dismiss() {
        job?.cancel()
        installingSession?.let { runCatching { installer.abandonSession(it) } }
        installingSession = null
        state = UpdateState.Idle
        scope.launch { repository.setLastUpdateCheck(System.currentTimeMillis()) }
    }

    /** Forgets the answer to a check once its screen closes. */
    fun clearAnswer() {
        if (state == UpdateState.UpToDate || state == UpdateState.CheckFailed) state = UpdateState.Idle
    }

    fun install(release: Release) {
        job?.cancel()
        state = UpdateState.Downloading(release, 0f)
        job = scope.launch {
            try {
                val id = withContext(Dispatchers.IO) { download(release) }
                installing = release
                installingSession = id
                state = UpdateState.Installing
                withContext(Dispatchers.IO) { commit(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DamagedException) {
                state = UpdateState.Failed(release, "The download was damaged. Try again.")
            } catch (e: Exception) {
                state = UpdateState.Failed(release, errorText(e, "Couldn't download the update. Check your connection and try again."))
            }
        }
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

    private class DamagedException : Exception()

    /** Downloads into a new installer session and returns its id. Nothing is kept if this fails. */
    private suspend fun download(release: Release): Int {
        val job = kotlin.coroutines.coroutineContext
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(release.size)
            // Tapping Update was the permission; newer phones then needn't ask a second time.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            val connection = open(release.url)
            try {
                installer.openSession(id).use { session ->
                    session.openWrite("wardrobe.apk", 0, release.size).use { out ->
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(64 * 1024)
                            var shown = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                job.ensureActive()
                                done += count
                                if (done > release.size) throw DamagedException()
                                out.write(buffer, 0, count)
                                digest.update(buffer, 0, count)
                                val percent = (done * 100 / release.size).toInt()
                                if (percent != shown) {
                                    shown = percent
                                    withContext(Dispatchers.Main) { state = UpdateState.Downloading(release, percent / 100f) }
                                }
                            }
                        }
                        session.fsync(out)
                    }
                }
            } finally {
                connection.disconnect()
            }
            val sum = digest.digest().joinToString("") { "%02x".format(it) }
            if (done != release.size || (release.sha256 != null && !sum.equals(release.sha256, ignoreCase = true))) throw DamagedException()
            job.ensureActive()
            return id
        } catch (e: Throwable) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun commit(id: Int) {
        // Mutable because Android adds the outcome to it. It names our own receiver, so nothing else gets it.
        val result = PendingIntent.getBroadcast(
            context, id, Intent(context, InstallResultReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
        )
        installer.openSession(id).use { it.commit(result.intentSender) }
    }

    /** Android's answer. After a successful update there is none: the app is closed and replaced. */
    fun onInstallResult(intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != installingSession) return
        val release = installing ?: return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                state = UpdateState.Confirm(release, question)
                return
            }
            PackageInstaller.STATUS_SUCCESS -> state = UpdateState.Idle
            // The user said no to Android's question.
            PackageInstaller.STATUS_FAILURE_ABORTED -> dismiss()
            PackageInstaller.STATUS_FAILURE_STORAGE ->
                state = UpdateState.Failed(release, "Not enough space for the update. Free some and try again.")
            else -> state = UpdateState.Failed(release, "Android couldn't install the update. Your wardrobe hasn't changed.")
        }
        installingSession = null
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as WardrobeApp).updater.onInstallResult(intent)
    }
}
