package io.github.easybuster200.wardrobe.ui

import android.app.Application
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.bundleOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Piece
import kotlinx.coroutines.launch

/** A piece being edited. [key] stays the same while the piece is moved or restacked. */
data class Placed(val key: Int, val itemId: Long, val x: Float, val y: Float, val width: Float, val rotation: Float)

/**
 * The outfit being arranged. Unsaved work goes into [handle], so it is still there if Android
 * closes the app in the background.
 */
class CanvasViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = (app as WardrobeApp).repository

    /** Back to front. */
    val pieces = mutableStateListOf<Placed>()
    var selected by mutableStateOf<Int?>(null)
    var outfit by mutableStateOf<Outfit?>(null)
        private set
    var changed by mutableStateOf(false)
        private set
    var suggestedName by mutableStateOf("Outfit 1")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var nextKey = 0
    private var loaded = false

    init {
        handle.setSavedStateProvider(DRAFT) {
            bundleOf(
                "changed" to changed,
                "selected" to pieces.indexOfFirst { it.key == selected },
                "items" to pieces.map { it.itemId }.toLongArray(),
                "places" to pieces.flatMap { listOf(it.x, it.y, it.width, it.rotation) }.toFloatArray(),
            )
        }
    }

    /** Puts back unsaved work from before the app was closed. */
    private fun restoreDraft(): Boolean {
        val draft = handle.get<Bundle>(DRAFT)?.takeIf { it.getBoolean("changed") } ?: return false
        val places = draft.getFloatArray("places") ?: return false
        draft.getLongArray("items")?.forEachIndexed { i, itemId ->
            pieces.add(Placed(nextKey++, itemId, places[i * 4], places[i * 4 + 1], places[i * 4 + 2], places[i * 4 + 3]))
        }
        selected = pieces.getOrNull(draft.getInt("selected"))?.key
        changed = true
        return true
    }

    /** Opens outfit [id], or a new one when it is 0, starting with [firstItem] unless that is 0 too. */
    fun load(id: Long, firstItem: Long = 0) {
        if (loaded) return
        loaded = true
        val restored = restoreDraft()
        if (!restored && id == 0L && firstItem != 0L) {
            add(firstItem)
            changed = false // Nothing the user did yet, so nothing to warn about.
        }
        viewModelScope.launch {
            val existing = if (id != 0L) repository.outfit(id) else null
            if (existing != null) {
                if (!restored) pieces.addAll(repository.piecesOf(id).map { Placed(nextKey++, it.itemId, it.x, it.y, it.width, it.rotation) })
                outfit = existing
                suggestedName = existing.name
            } else {
                val names = repository.snapshot().outfits.map { it.name }.toSet()
                suggestedName = generateSequence(1) { it + 1 }.map { "Outfit $it" }.first { it !in names }
            }
        }
    }

    fun add(itemId: Long) {
        // Offset repeats slightly so a second piece doesn't hide the first.
        val shift = (pieces.size % 5) * 0.04f
        pieces.add(Placed(nextKey, itemId, 0.5f + shift, 0.5f + shift, 0.45f, 0f))
        selected = nextKey++
        changed = true
    }

    fun update(key: Int, change: (Placed) -> Placed) {
        val index = pieces.indexOfFirst { it.key == key }
        if (index < 0) return
        val p = change(pieces[index])
        pieces[index] = p.copy(
            x = CanvasMath.position(p.x), y = CanvasMath.position(p.y),
            width = CanvasMath.width(p.width), rotation = CanvasMath.degrees(p.rotation),
        )
        changed = true
    }

    /** Moves a piece one step towards the front (+1) or back (-1). */
    fun restack(key: Int, step: Int) {
        val from = pieces.indexOfFirst { it.key == key }
        val to = from + step
        if (from < 0 || to !in pieces.indices) return
        pieces.add(to, pieces.removeAt(from))
        changed = true
    }

    fun remove(key: Int) {
        pieces.removeAll { it.key == key }
        selected = null
        changed = true
    }

    fun save(name: String, occasions: Int, seasons: Int, onSaved: () -> Unit) {
        viewModelScope.launch {
            val target = (outfit ?: Outfit(name = name, createdAt = System.currentTimeMillis()))
                .copy(name = name, occasions = occasions, seasons = seasons)
            try {
                repository.saveOutfit(target, pieces.mapIndexed { z, p ->
                    Piece(outfitId = 0, itemId = p.itemId, x = p.x, y = p.y, width = p.width, rotation = p.rotation, z = z)
                })
                changed = false
                onSaved()
            } catch (e: Exception) {
                error = errorText(e, "Couldn't save the outfit. Try again.")
            }
        }
    }

    private companion object {
        const val DRAFT = "draft"
    }
}
