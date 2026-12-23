package io.github.easybuster200.wardrobe.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.update.UpdateState
import io.github.easybuster200.wardrobe.update.Updater

@Composable
fun updater() = (LocalContext.current.applicationContext as WardrobeApp).updater

/** Offers a new version and opens its download in the browser. Shows nothing when there is none. */
@Composable
fun UpdateDialog(updater: Updater = updater()) {
    val context = LocalContext.current
    val release = (updater.state as? UpdateState.Available)?.release ?: return
    AlertDialog(
        onDismissRequest = updater::dismiss,
        title = { Text("Update available") },
        text = {
            Text(
                "Version ${release.version} (${Formatter.formatShortFileSize(context, release.size)}) downloads in your browser. " +
                    "Open the file when it's done to install it over this version. Your clothes and outfits stay as they are."
            )
        },
        confirmButton = {
            TextButton({
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url)))
                    updater.dismiss()
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, "No browser on this phone can open the download", Toast.LENGTH_LONG).show()
                }
            }) { Text("Download") }
        },
        dismissButton = { TextButton(updater::dismiss) { Text("Later") } },
    )
}
