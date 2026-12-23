package io.github.easybuster200.wardrobe.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupState {
    data object Idle : BackupState
    data class Exporting(val done: Int, val total: Int) : BackupState
    data class Reading(val count: Int) : BackupState
    data class Confirm(val staged: Snapshot, val items: Int, val outfits: Int) : BackupState
    data object Restoring : BackupState
    data object Exported : BackupState
    data object Restored : BackupState
    data class ExportFailed(val message: String) : BackupState
    data class RestoreFailed(val message: String) : BackupState
}

class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as WardrobeApp).repository
    var state by mutableStateOf<BackupState>(BackupState.Idle)
        private set
    private var job: Job? = null

    fun export(uri: Uri) {
        state = BackupState.Exporting(0, 0)
        job = viewModelScope.launch {
            state = try {
                repository.export(uri) { done, total -> state = BackupState.Exporting(done, total) }
                BackupState.Exported
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackupState.ExportFailed("Couldn't save the backup. Choose another location.")
            }
        }
    }

    fun read(uri: Uri) {
        state = BackupState.Reading(0)
        job = viewModelScope.launch {
            state = try {
                val staged = repository.stageRestore(uri) { state = BackupState.Reading(it) }
                val current = repository.snapshot()
                BackupState.Confirm(staged, current.items.size, current.outfits.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restoreError(e)
            }
        }
    }

    fun restore(staged: Snapshot) {
        state = BackupState.Restoring
        viewModelScope.launch {
            // Once the swap starts it runs to the end.
            state = withContext(NonCancellable) {
                try {
                    repository.commitRestore(staged)
                    BackupState.Restored
                } catch (e: Exception) {
                    restoreError(e)
                }
            }
        }
    }

    private fun restoreError(e: Exception) = BackupState.RestoreFailed(
        errorText(e, "It is damaged or is not a wardrobe backup.").let {
            if (it.startsWith("Not enough")) "There isn't enough free space." else it
        } + " Nothing on this phone has changed."
    )

    fun cancel() {
        job?.cancel()
        repository.discardRestore()
        state = BackupState.Idle
    }
}
