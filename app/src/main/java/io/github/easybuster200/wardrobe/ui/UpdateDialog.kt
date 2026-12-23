package io.github.easybuster200.wardrobe.ui

import android.text.format.Formatter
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.update.UpdateState
import io.github.easybuster200.wardrobe.update.Updater

@Composable
fun updater() = (LocalContext.current.applicationContext as WardrobeApp).updater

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
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading the update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
                    Text("Keep the app open. It closes by itself to finish updating, then you can open it again.")
                }
            },
            confirmButton = { TextButton(updater::dismiss) { Text("Cancel") } },
        )
        UpdateState.Installing -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Installing the update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("The app closes by itself. Open it again in a moment.")
                }
            },
            confirmButton = {},
        )
        is UpdateState.Confirm -> {
            // Android only lets the app ask while it is on screen, so wait for that. Ask once; the button asks again.
            var asked by remember(state) { mutableStateOf(false) }
            LifecycleResumeEffect(state) {
                if (!asked) {
                    asked = true
                    context.startActivity(state.intent)
                }
                onPauseOrDispose {}
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Ready to install") },
                text = { Text("Android asks you to confirm. The app then closes by itself, and you can open it again in a moment.") },
                confirmButton = { TextButton({ context.startActivity(state.intent) }) { Text("Install") } },
                dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
            )
        }
        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update not installed") },
            text = { Text(state.message) },
            confirmButton = { TextButton({ updater.install(state.release) }) { Text("Try again") } },
            dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
        )
        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate, UpdateState.CheckFailed -> Unit
    }
}
