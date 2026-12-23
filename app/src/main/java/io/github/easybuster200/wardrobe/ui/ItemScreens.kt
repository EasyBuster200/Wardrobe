package io.github.easybuster200.wardrobe.ui

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.Category
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.seasonsOf
import io.github.easybuster200.wardrobe.data.toMask
import kotlinx.coroutines.launch

private class Details(val category: Category?, val color: GarmentColor?, val seasons: Int, val notes: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemForm(
    initial: Details, saveLabel: String, saving: Boolean, error: String?,
    onSave: (Details) -> Unit, modifier: Modifier, preview: @Composable () -> Unit,
) {
    var category by rememberSaveable { mutableStateOf(initial.category) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    var seasons by rememberSaveable { mutableIntStateOf(initial.seasons) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }

    Column(modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            preview()
            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { CheckChip(it.label, category == it) { category = it } }
            }
            Text("Colour, optional", style = MaterialTheme.typography.titleSmall)
            FlowRow {
                GarmentColor.entries.forEach { swatch ->
                    Box(
                        Modifier.size(48.dp)
                            .selectable(color == swatch, role = Role.RadioButton) { color = if (color == swatch) null else swatch }
                            .semantics { contentDescription = swatch.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (color == swatch) Box(Modifier.size(42.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
                        Box(
                            Modifier.size(32.dp).background(Color(swatch.argb), CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    }
                }
            }
            Text("Season, optional", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chosen = seasonsOf(seasons)
                Season.entries.forEach { season ->
                    CheckChip(season.label, season in chosen) {
                        seasons = (if (season in chosen) chosen - season else chosen + season).toMask()
                    }
                }
            }
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Notes, optional") })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Button(
            onClick = { onSave(Details(category, color, seasons, notes)) },
            enabled = category != null && !saving,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 48.dp),
        ) { Text(saveLabel) }
    }
}

@Composable
fun AddScreen(uri: Uri, onBack: () -> Unit, model: AddViewModel = viewModel()) {
    // A retake replaces the source, so remember which one is current.
    var source by rememberSaveable { mutableStateOf(uri.toString()) }
    var takes by rememberSaveable { mutableIntStateOf(0) }
    val picker = rememberPhotoPicker { source = it.toString(); takes++ }
    LaunchedEffect(source, takes) { model.start(Uri.parse(source), takes) }
    val repository = repository()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Screen("New item", onBack, closeIcon = true) { modifier ->
        val draft = model.draft
        ItemForm(
            initial = Details(null, null, 0, ""),
            saveLabel = "Save item",
            saving = saving || draft !is Draft.Ready,
            error = error,
            modifier = modifier,
            onSave = { details ->
                val ready = model.draft as? Draft.Ready ?: return@ItemForm
                saving = true
                error = null
                scope.launch {
                    try {
                        repository.addItem(ready.photo, ready.cutout, details.category!!, details.color, details.seasons, details.notes)
                        onBack()
                    } catch (e: Exception) {
                        error = errorText(e, "Couldn't save that. Try again.")
                        saving = false
                    }
                }
            },
        ) {
            DraftPreview(draft, onKeepOriginal = model::keepOriginal, onRetake = picker.camera, onGallery = picker.gallery)
        }
    }
}

@Composable
private fun DraftPreview(draft: Draft, onKeepOriginal: () -> Unit, onRetake: () -> Unit, onGallery: () -> Unit) {
    when (draft) {
        Draft.Loading -> Mat(Modifier.fillMaxWidth().height(240.dp)) {}
        is Draft.Processing -> {
            Mat(Modifier.fillMaxWidth().height(240.dp)) { GarmentImage(draft.photo, false, Modifier.fillMaxSize(), 960) }
            Text("Removing the background")
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onKeepOriginal) { Text("Keep original photo") }
        }
        is Draft.Ready -> {
            Mat(Modifier.fillMaxWidth().height(240.dp)) {
                if (draft.cutout == null) GarmentImage(draft.photo, false, Modifier.fillMaxSize(), 960)
                else Reveal(draft.photo, draft.cutout)
            }
            if (draft.cutout != null) TextButton(onKeepOriginal) { Text("Keep original photo") }
        }
        is Draft.NoCutout -> FailureCard(
            "Couldn't remove the background",
            "Try again against a plain surface, or use the photo as it is.",
            "Retake" to onRetake, "Use photo" to onKeepOriginal,
        )
        is Draft.Failed -> FailureCard(draft.message, "Try another picture.", "Take a photo" to onRetake, "Choose from gallery" to onGallery)
    }
}

/** The one showpiece animation: the background fades away and the garment settles. */
@Composable
private fun Reveal(photo: java.io.File, cutout: java.io.File) {
    var played by rememberSaveable(cutout.path) { mutableStateOf(false) }
    val background = remember(cutout.path) { Animatable(if (played) 0f else 1f) }
    val scale = remember(cutout.path) { Animatable(1f) }
    val ready = rememberGarment(cutout, true, 960).garment != null
    LaunchedEffect(cutout.path, ready) {
        if (!ready || played) return@LaunchedEffect
        launch { background.animateTo(0f, tween(400)) }
        scale.animateTo(1f, keyframes { durationMillis = 900; 1f at 0; 1.06f at 500; 1f at 900 })
        played = true
    }
    GarmentImage(cutout, true, Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value }, 960)
    if (background.value > 0f) {
        GarmentImage(photo, false, Modifier.fillMaxSize().graphicsLayer { alpha = background.value }, 960)
    }
}

@Composable
private fun FailureCard(title: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_error), null)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body)
            Button(primary.second, Modifier.fillMaxWidth()) { Text(primary.first) }
            OutlinedButton(secondary.second, Modifier.fillMaxWidth()) { Text(secondary.first) }
        }
    }
}

@Composable
fun EditScreen(id: Long, onBack: () -> Unit) {
    val repository = repository()
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState(initial = null)
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    Screen("Edit item", onBack, closeIcon = true) { modifier ->
        val item = items?.firstOrNull { it.id == id } ?: return@Screen
        ItemForm(
            initial = Details(item.category, item.color, item.seasons, item.notes),
            saveLabel = "Save changes", saving = saving, error = error, modifier = modifier,
            onSave = {
                saving = true
                scope.launch {
                    try {
                        repository.updateItem(item.copy(category = it.category!!, color = it.color, seasons = it.seasons, notes = it.notes))
                        onBack()
                    } catch (e: Exception) {
                        error = errorText(e, "Couldn't save that. Try again.")
                        saving = false
                    }
                }
            },
        ) {
            Mat(Modifier.fillMaxWidth().height(240.dp)) { ItemImage(item, Modifier.fillMaxSize(), 960) }
        }
    }
}

@Composable
fun ItemScreen(id: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val repository = repository()
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState(initial = null)
    var confirm by remember { mutableStateOf<List<String>?>(null) }
    val item = items?.firstOrNull { it.id == id }
    var error by remember { mutableStateOf<String?>(null) }

    Screen(
        item?.category?.label.orEmpty(), onBack,
        actions = {
            if (item != null) {
                IconButton(onEdit) { Icon(painterResource(R.drawable.ic_edit), "Edit") }
                IconButton({ scope.launch { confirm = repository.outfitsUsing(id).map { it.name } } }) {
                    Icon(painterResource(R.drawable.ic_delete), "Delete")
                }
            }
        },
    ) { modifier ->
        if (item == null) return@Screen
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Mat(Modifier.fillMaxWidth().height(400.dp).semantics { contentDescription = item.description }) {
                ItemImage(item, Modifier.fillMaxSize().sharedGarment(item.id), 1200)
            }
            if (rememberGarment(repository.file(item.image), item.isCutout, 1200).failed) {
                val picker = rememberPhotoPicker { uri -> scope.launch { error = replace(repository, item, uri) } }
                Text("This picture can't be read. Replace it or delete the item.")
                Button(picker.camera, Modifier.fillMaxWidth()) { Text("Take a new photo") }
                OutlinedButton(picker.gallery, Modifier.fillMaxWidth()) { Text("Choose from gallery") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            item.color?.let { Fact("Colour", it.label) }
            seasonsOf(item.seasons).takeIf { it.isNotEmpty() }?.let { s -> Fact("Season", s.joinToString { it.label }) }
            if (item.notes.isNotBlank()) Fact("Notes", item.notes)
        }
    }

    val outfits = confirm
    if (outfits != null && item != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete this item?") },
            text = {
                Text(
                    if (outfits.isEmpty()) "It will be removed from your wardrobe."
                    else "It will also be removed from these outfits: ${outfits.joinToString()}."
                )
            },
            confirmButton = {
                TextButton({
                    confirm = null
                    scope.launch {
                        repository.deleteItem(item)
                        onBack()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Returns an error message, or null when the new picture was stored. */
private suspend fun replace(repository: io.github.easybuster200.wardrobe.data.Repository, item: Item, uri: Uri): String? {
    val app = repository.appContext
    return try {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val folder = java.io.File(app.cacheDir, "replace").apply { mkdirs() }
            val bitmap = io.github.easybuster200.wardrobe.image.Images.decode(app, uri)
            val photo = java.io.File(folder, "photo.jpg")
            io.github.easybuster200.wardrobe.image.Images.save(bitmap, photo)
            val cutout = (app as io.github.easybuster200.wardrobe.WardrobeApp).segmenter.cutout(bitmap)?.let {
                java.io.File(folder, "cutout.png").also { file -> io.github.easybuster200.wardrobe.image.Images.save(it, file) }
            }
            repository.replacePicture(item, photo, cutout)
            folder.deleteRecursively()
        }
        null
    } catch (e: Exception) {
        errorText(e, "Couldn't read that picture.")
    }
}
