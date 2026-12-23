package io.github.easybuster200.wardrobe.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.update.Release
import io.github.easybuster200.wardrobe.update.UpdateState
import io.github.easybuster200.wardrobe.update.Updater
import java.io.File

@Composable
fun updater() = (LocalContext.current.applicationContext as WardrobeApp).updater

private fun Context.openPage(release: Release) = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.page)))
} catch (e: ActivityNotFoundException) {
    Toast.makeText(this, "No browser on this phone can open the page", Toast.LENGTH_LONG).show()
}

/** Android's own install screen, which asks before anything changes. False if it can't be opened. */
private fun Context.openInstaller(file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    )
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

/** Offers an update and follows it through. Shows nothing when there is none. */
@Composable
fun UpdateDialog(updater: Updater = updater()) {
    val context = LocalContext.current
    when (val state = updater.state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update available") },
            text = {
                Text(
                    "Version ${state.release.version} is ready to download (${Formatter.formatShortFileSize(context, state.release.size)}). " +
                        "Your clothes and outfits stay as they are."
                )
            },
            confirmButton = { TextButton({ updater.install(state.release) }) { Text("Update") } },
            dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
        )
        is UpdateState.NeedsPermission -> {
            // Carries on by itself when the user comes back having allowed it.
            LifecycleResumeEffect(state) {
                if (context.packageManager.canRequestPackageInstalls()) updater.install(state.release)
                onPauseOrDispose {}
            }
            AlertDialog(
                onDismissRequest = updater::dismiss,
                title = { Text("Allow updates") },
                text = { Text("Android needs your permission before Wardrobe can install its own updates. Turn it on in the next screen, then come back.") },
                confirmButton = {
                    TextButton({
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                            )
                        } catch (e: ActivityNotFoundException) {
                            context.openPage(state.release)
                        }
                    }) { Text("Open settings") }
                },
                dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
            )
        }
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading the update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
                    Text("Keep the app open. Android asks you to confirm when it's done.")
                }
            },
            confirmButton = { TextButton(updater::dismiss) { Text("Cancel") } },
        )
        is UpdateState.Ready -> {
            fun open() { if (!context.openInstaller(state.file)) updater.installerFailed(state.release) }
            // Opens by itself once, when the app is on screen. The button opens it again.
            var opened by rememberSaveable(state.file.path) { mutableStateOf(false) }
            LifecycleResumeEffect(state) {
                if (!opened) {
                    opened = true
                    open()
                }
                onPauseOrDispose {}
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Ready to install") },
                text = { Text("Android asks you to confirm. The app closes to finish updating, then you can open it again.") },
                confirmButton = { TextButton(::open) { Text("Install") } },
                dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
            )
        }
        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update not installed") },
            text = { Text("${state.message} You can try again, or download it from the release page.") },
            confirmButton = {
                TextButton({ updater.install(state.release) }) { Text("Try again") }
                TextButton({ context.openPage(state.release); updater.dismiss() }) { Text("Open release page") }
            },
            dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
        )
        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate, UpdateState.CheckFailed -> Unit
    }
}
