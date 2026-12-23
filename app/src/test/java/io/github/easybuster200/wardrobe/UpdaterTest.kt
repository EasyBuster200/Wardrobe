package io.github.easybuster200.wardrobe

import java.security.MessageDigest
import java.io.File
import org.junit.Assert.assertArrayEquals
import okio.Buffer
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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

/** Runs the updater against a small web server standing in for GitHub. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34])
class UpdaterTest {
    private val app = ApplicationProvider.getApplicationContext<WardrobeApp>()
    private val apk = ByteArray(200_000) { it.toByte() }
    private var size = apk.size
    private var sum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var version = "1.2.0"
    /** What Android reads from the downloaded file. */
    private var contents: PackageInfo? = PackageInfo().apply { packageName = app.packageName; versionName = "1.2.0"; versionCode = 999_999 }
    private val downloads = File(app.cacheDir, "updates")
    private var checks = 0
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when (request.path) {
                "/latest" -> {
                    checks++
                    MockResponse().setBody(
                        """{"tag_name":"v$version","html_url":"https://example.com/page","assets":[{"name":"notes.txt"},{"name":"wardrobe.apk","size":$size,"digest":"sha256:$sum",
                            "browser_download_url":"${url("/download")}"}]}"""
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
        Updater(app, app.repository, CoroutineScope(Dispatchers.Main), server.url("/$path").toString(), "1.1.0") { contents }

    @After fun stop() = server.shutdown()

    private fun await(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            assertTrue("Timed out: $what, ${updater.state}", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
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
        fun newer(a: String, b: String) = Release(a, "", 1, null, "").isNewerThan(b)
        assertTrue(newer("1.10.0", "1.9.9"))
        assertTrue(newer("2.0", "1.99.99"))
        assertFalse(newer("1.2.0", "1.2.0"))
        assertFalse(newer("1.1.9", "1.2.0"))
        assertNull(Release.parse("""{"tag_name":"v1.3.0","html_url":"","assets":[]}"""))
        assertNull(Release.parse("""{"tag_name":"nightly","assets":[]}"""))
    }

    private fun update(allowed: Boolean = true) {
        shadowOf(app.packageManager).setCanRequestPackageInstalls(allowed)
        updater.checkNow()
        await("offer") { updater.state is UpdateState.Available }
        updater.install((updater.state as UpdateState.Available).release)
        await("result") { updater.state !is UpdateState.Downloading }
    }

    private fun assertRefused() {
        assertTrue("${updater.state}", updater.state is UpdateState.Failed)
        assertTrue(downloads.listFiles().isNullOrEmpty())
    }

    @Test fun downloadsIntoTheCacheAndClearsItOnTheNextStart() {
        update()
        val file = (updater.state as UpdateState.Ready).file
        assertEquals(downloads, file.parentFile)
        assertArrayEquals(apk, file.readBytes())
        updater("latest").removeOldDownloads()
        assertFalse(file.exists())
    }

    @Test fun puttingOffAFinishedDownloadDeletesIt() {
        update()
        updater.dismiss()
        assertTrue(downloads.listFiles().isNullOrEmpty())
    }

    @Test fun asksForPermissionBeforeDownloading() {
        update(allowed = false)
        assertTrue(updater.state is UpdateState.NeedsPermission)
        assertFalse(downloads.exists())
    }

    @Test fun refusesAFileThatDiffersFromGitHubs() { sum = "0".repeat(64); update(); assertRefused() }

    @Test fun refusesAFileThatIsCutShort() { size = apk.size + 1; update(); assertRefused() }

    @Test fun refusesAFileThatIsNoApp() { contents = null; update(); assertRefused() }

    @Test fun refusesAnotherApp() { contents!!.packageName = "com.example.other"; update(); assertRefused() }

    @Test fun refusesAnotherVersion() { contents!!.versionName = "1.2.1"; update(); assertRefused() }

    @Test fun refusesAnOlderVersionCode() {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).versionCode = 1_000_000
        update()
        assertRefused()
    }

    /** Play Protect blocked version 1.3.0, which asked to install without Android's confirmation. */
    @Test fun neverAsksToInstallWithoutConfirmation() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertEquals(listOf("android.permission.REQUEST_INSTALL_PACKAGES"), asked.filter { "PACKAGES" in it })
    }
}
