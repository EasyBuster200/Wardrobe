package io.github.easybuster200.wardrobe.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.easybuster200.wardrobe.BuildConfig
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.ThemeMode
import kotlinx.coroutines.launch
import io.github.easybuster200.wardrobe.update.UpdateState
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit, onCategories: () -> Unit, onBackup: () -> Unit) {
    val repository = repository()
    val updater = updater()
    val scope = rememberCoroutineScope()
    val mode by repository.themeMode.collectAsState(initial = ThemeMode.System)
    Screen("Settings", onBack) { modifier ->
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text("Theme", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { choice ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(mode == choice, role = Role.RadioButton) { scope.launch { repository.setThemeMode(choice) } }
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(mode == choice, null)
                        Text(choice.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onCategories).heightIn(min = 56.dp).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_checkroom), null)
                Text("Categories", style = MaterialTheme.typography.bodyLarge)
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onBackup).heightIn(min = 56.dp).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_download), null)
                Text("Backup and restore", style = MaterialTheme.typography.bodyLarge)
            }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = updater.state != UpdateState.Checking, onClick = updater::checkNow)
                    .heightIn(min = 56.dp).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_refresh), null)
                Column {
                    Text("Check for updates", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (updater.state) {
                            UpdateState.Checking -> "Checking"
                            UpdateState.UpToDate -> "You have the latest version, ${BuildConfig.VERSION_NAME}"
                            UpdateState.CheckFailed -> "Couldn't check. Try again when you're online."
                            else -> "Version ${BuildConfig.VERSION_NAME}"
                        },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    DisposableEffect(updater) { onDispose(updater::clearAnswer) }
    UpdateDialog(updater)
}

@Composable
fun BackupScreen(onBack: () -> Unit, model: BackupViewModel = viewModel()) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) model.export(it)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.read(it)
    }
    fun chooseExport() = export.launch("wardrobe-${LocalDate.now()}.zip")
    // Some file managers label zips as plain binary files.
    fun chooseRestore() = open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))

    val state = model.state
    val busy = state is BackupState.Exporting || state is BackupState.Reading || state is BackupState.Restoring
    var asking by remember { mutableStateOf(false) }
    val leave = {
        when {
            busy -> asking = true
            else -> { model.cancel(); onBack() }
        }
    }
    BackHandler(onBack = leave)

    Screen("Backup", leave) { modifier ->
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val failure = when (state) {
                is BackupState.ExportFailed -> Triple("Backup not saved", state.message, ::chooseExport)
                is BackupState.RestoreFailed -> Triple("Couldn't restore that file", state.message, ::chooseRestore)
                else -> null
            }
            if (failure != null) {
                AppCard(color = MaterialTheme.colorScheme.errorContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(failure.first, style = MaterialTheme.typography.titleMedium)
                        Text(failure.second)
                        Button({ failure.third() }, Modifier.heightIn(min = 48.dp)) { Text("Try again") }
                    }
                }
            }
            if (state is BackupState.Exported) Text("Backup saved", style = MaterialTheme.typography.titleMedium)
            if (state is BackupState.Restored) Text("Wardrobe restored", style = MaterialTheme.typography.titleMedium)

            Section("Export everything", "Your clothes and outfits exist only on this phone. Save a copy somewhere else now and then.") {
                if (state is BackupState.Exporting) {
                    if (state.total > 0) {
                        LinearProgressIndicator({ state.done.toFloat() / state.total }, Modifier.fillMaxWidth())
                        Text("Saving ${state.done} of ${state.total} photos")
                    } else LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Button({ chooseExport() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) { Text("Export backup") }
                }
            }
            Section("Restore from a backup", "Replaces everything in the app with the contents of a backup file.") {
                when (state) {
                    is BackupState.Reading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Read ${state.count} photos")
                    }
                    BackupState.Restoring -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Restoring")
                    }
                    else -> OutlinedButton({ chooseRestore() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) { Text("Choose backup file") }
                }
            }
        }
    }

    if (state is BackupState.Confirm) {
        AlertDialog(
            onDismissRequest = model::cancel,
            title = { Text("Replace your wardrobe?") },
            text = {
                Text(
                    "The ${count(state.items, "item")} and ${count(state.outfits, "outfit")} on this phone will be replaced by " +
                        "${count(state.staged.items.size, "item")} and ${count(state.staged.outfits.size, "outfit")} from the backup."
                )
            },
            confirmButton = { TextButton({ model.restore(state.staged) }) { Text("Replace", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(model::cancel) { Text("Cancel") } },
        )
    }

    if (asking && busy) {
        val restoring = state == BackupState.Restoring
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(if (restoring) "Almost done" else "Stop now?") },
            text = { Text(if (restoring) "Your wardrobe is being replaced. Wait for it to finish." else "It hasn't finished yet.") },
            confirmButton = {
                if (!restoring) TextButton({ asking = false; model.cancel(); onBack() }) { Text("Stop") }
            },
            dismissButton = { TextButton({ asking = false }) { Text("Keep going") } },
        )
    }
}

private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

@Composable
private fun Section(title: String, body: String, content: @Composable () -> Unit) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}
