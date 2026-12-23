package io.github.easybuster200.wardrobe

import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.easybuster200.wardrobe.update.Release
import io.github.easybuster200.wardrobe.update.UpdateState
import io.github.easybuster200.wardrobe.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.security.MessageDigest

/** Runs the updater against a small web server standing in for GitHub. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34])
class UpdaterTest {
    private val app = ApplicationProvider.getApplicationContext<WardrobeApp>()
    private val installer = app.packageManager.packageInstaller
    private val apk = ByteArray(200_000) { it.toByte() }
    private var sum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var version = "1.2.0"
    private var checks = 0
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when (request.path) {
                "/latest" -> {
                    checks++
                    MockResponse().setBody(
                        """{"tag_name":"v$version","assets":[{"name":"notes.txt"},{"name":"wardrobe.apk","size":${apk.size},
                            "digest":"sha256:$sum","browser_download_url":"${url("/download")}"}]}"""
                    )
                }
                // GitHub sends downloads on to another address.
                "/download" -> MockResponse().setResponseCode(302).setHeader("Location", url("/apk"))
                "/apk" -> MockResponse().setBody(Buffer().write(apk))
                else -> MockResponse().setResponseCode(404)
            }
        }
        start()
    }
    private val updater = updater("latest")

    private fun updater(path: String) =
        Updater(app, app.repository, CoroutineScope(Dispatchers.Main), server.url("/$path").toString(), "1.1.0")

    @After fun stop() = server.shutdown()

    private fun await(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            assertTrue("Timed out: $what, ${updater.state}", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun result(status: Int, extra: Intent.() -> Unit = {}) = updater.onInstallResult(
        Intent().putExtra(PackageInstaller.EXTRA_STATUS, status)
            .putExtra(PackageInstaller.EXTRA_SESSION_ID, installer.mySessions.single().sessionId).apply(extra)
    )

    private fun downloadUpdate() {
        updater.checkNow()
        await("offer") { updater.state is UpdateState.Available }
        updater.install((updater.state as UpdateState.Available).release)
        await("install") { updater.state !is UpdateState.Downloading }
    }

    @Test fun handsTheDownloadToAndroidAndAsksWhenAndroidDoes() {
        downloadUpdate()
        assertEquals(UpdateState.Installing, updater.state)
        assertEquals(app.packageName, installer.mySessions.single().appPackageName)
        val question = Intent("confirm")
        result(PackageInstaller.STATUS_PENDING_USER_ACTION) { putExtra(Intent.EXTRA_INTENT, question) }
        assertEquals("confirm", (updater.state as UpdateState.Confirm).intent.action)
        // The download was never written among the app's own files.
        assertFalse(app.dataDir.walk().any { it.extension == "apk" })
    }

    @Test fun aDamagedDownloadIsThrownAway() {
        sum = "0".repeat(64)
        downloadUpdate()
        assertEquals("The download was damaged. Try again.", (updater.state as UpdateState.Failed).message)
        assertTrue(installer.mySessions.isEmpty())
    }

    @Test fun leftoversAreRemovedWhenTheAppStarts() {
        installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        updater.removeLeftovers()
        assertTrue(installer.mySessions.isEmpty())
    }

    @Test fun sayingLaterWaitsADay() {
        updater.checkDaily()
        await("offer") { updater.state is UpdateState.Available }
        updater.dismiss()
        await("saved") { runBlocking { app.repository.lastUpdateCheck() } > 0 }
        updater.checkDaily()
        repeat(40) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        assertEquals(UpdateState.Idle, updater.state)
        assertEquals(1, checks)
        runBlocking { app.repository.setLastUpdateCheck(System.currentTimeMillis() - 25 * 60 * 60 * 1000L) }
        updater.checkDaily()
        await("offer again") { updater.state is UpdateState.Available }
    }

    @Test fun saysWhenThereIsNothingNewOrNoAnswer() {
        version = "1.1.0"
        updater.checkNow()
        await("up to date") { updater.state == UpdateState.UpToDate }
        val broken = updater("missing")
        broken.checkNow()
        await("failure") { broken.state == UpdateState.CheckFailed }
    }

    @Test fun comparesVersionsAsNumbers() {
        fun newer(a: String, b: String) = Release(a, "", 1, null).isNewerThan(b)
        assertTrue(newer("1.10.0", "1.9.9"))
        assertTrue(newer("2.0", "1.99.99"))
        assertFalse(newer("1.2.0", "1.2.0"))
        assertFalse(newer("1.1.9", "1.2.0"))
        assertNull(Release.parse("""{"tag_name":"v1.3.0","assets":[]}"""))
        assertNull(Release.parse("""{"tag_name":"nightly","assets":[]}"""))
    }
}
