package io.github.easybuster200.wardrobe.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.Crop
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Picture
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.seasonsOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

private class Details(val categoryId: Long?, val color: GarmentColor?, val seasons: Int, val notes: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemForm(
    initial: Details, saveLabel: String, saving: Boolean, error: String?,
    onSave: (Details) -> Unit, modifier: Modifier, preview: @Composable () -> Unit,
) {
    var categoryId by rememberSaveable { mutableStateOf(initial.categoryId) }
    var addingCategory by rememberSaveable { mutableIntStateOf(NONE) }
    val categories = LocalCategories.current
    var color by rememberSaveable { mutableStateOf(initial.color) }
    var seasons by rememberSaveable { mutableIntStateOf(initial.seasons) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }

    Column(modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { preview() }
            CategoryChoice(categoryId, { categoryId = it }, addingCategory) { addingCategory = it }
            Group("Colour, optional") { ColorSwatches({ it == color }, Role.RadioButton) { color = if (color == it) null else it } }
            Group("Season, optional") { SeasonChips(seasons) { seasons = seasons xor it } }
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Notes, optional") })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Button(
            onClick = { onSave(Details(categoryId, color, seasons, notes)) },
            // A new category that is typed but not added yet would otherwise be lost without a word.
            enabled = categories.subOf(categoryId) != null && addingCategory == NONE && !saving,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 48.dp),
        ) { Text(saveLabel) }
    }
}

/** Adds the photos in [uris] one after another, preparing the next ones while the current one is described. */
@Composable
fun AddScreen(uris: List<Uri>, onBack: () -> Unit, model: PictureViewModel = viewModel()) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    // A retake replaces the source, so remember which one is current.
    var retaken by rememberSaveable { mutableStateOf<String?>(null) }
    var takes by rememberSaveable { mutableIntStateOf(0) }
    val picker = rememberPhotoPicker { retaken = it.first().toString(); takes++ }
    LaunchedEffect(index, retaken, takes) {
        model.start(index, retaken?.let(Uri::parse) ?: uris[index], takes)
        for (next in index + 1..minOf(index + 2, uris.lastIndex)) model.start(next, uris[next], 0)
    }
    val repository = repository()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stopping by rememberSaveable { mutableStateOf(false) }
    val last = index == uris.lastIndex
    val left = uris.size - index
    val leave = { if (uris.size > 1) stopping = true else onBack() }
    BackHandler(onBack = leave)

    fun next() {
        if (last) {
            onBack()
            return
        }
        model.discard(index)
        retaken = null
        takes = 0
        error = null
        saving = false
        index++
    }

    WithCutoutEditor(model, index) { editCutout ->
        Screen(
            if (uris.size > 1) "Item ${index + 1} of ${uris.size}" else "New item", leave, closeIcon = true,
            actions = { if (uris.size > 1) TextButton(::next, enabled = !saving) { Text("Skip") } },
        ) { modifier ->
            val draft = model.drafts[index] ?: Draft.Loading
            // Each photo starts with an empty form.
            key(index) {
                ItemForm(
                    initial = Details(null, null, 0, ""),
                    saveLabel = if (last) "Save item" else "Save and next",
                    saving = saving || draft !is Draft.Ready,
                    error = error,
                    modifier = modifier,
                    onSave = { details ->
                        val ready = model.drafts[index] as? Draft.Ready ?: return@ItemForm
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                repository.addItem(ready.picture, details.categoryId!!, details.color, details.seasons, details.notes)
                                next()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = errorText(e, "Couldn't save that. Try again.")
                                saving = false
                            }
                        }
                    },
                ) {
                    DraftPreview(draft, { model.keepOriginal(index) }, picker) { photo, picture ->
                        editCutout(CutoutSource(photo, picture?.cutout, picture?.crop)) {
                            model.use(index, Picture(photo, it.file, it.crop, picture?.before))
                        }
                    }
                }
            }
        }
    }

    if (stopping) {
        AlertDialog(
            onDismissRequest = { stopping = false },
            title = { Text("Stop adding?") },
            text = {
                Text(
                    (if (left == 1) "This photo won't be added." else "The $left photos left won't be added.") +
                        if (index > 0) " Items you've saved stay in your wardrobe." else ""
                )
            },
            confirmButton = { TextButton({ stopping = false; onBack() }) { Text("Stop") } },
            dismissButton = { TextButton({ stopping = false }) { Text("Keep going") } },
        )
    }
}

/**
 * Shows [form], or the cutout editor in its place once the form asks for it. What was typed in
 * the form is kept meanwhile.
 */
@Composable
private fun WithCutoutEditor(
    model: PictureViewModel, index: Int,
    form: @Composable (edit: (CutoutSource, (EditedCutout) -> Unit) -> Unit) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    val editor: CutoutViewModel = viewModel()
    val request = editor.request
    if (request == null) {
        holder.SaveableStateProvider("form") { form { source, onDone -> editor.open(source, onDone) } }
    } else {
        CutoutEditor(editor) { model.newCutoutFile(index) }
    }
}

@Composable
private fun DraftPreview(
    draft: Draft, onKeepOriginal: () -> Unit, picker: PhotoPicker, onFix: (photo: File, picture: Picture?) -> Unit,
) {
    when (draft) {
        Draft.Loading -> Mat(Modifier.fillMaxWidth().height(240.dp)) {}
        is Draft.Processing -> {
            Mat(Modifier.fillMaxWidth().height(240.dp)) { GarmentImage(draft.photo, false, Modifier.fillMaxSize(), 960) }
            Text("Removing the background")
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onKeepOriginal) { Text("Keep original photo") }
        }
        is Draft.Ready -> {
            val picture = draft.picture
            Mat(Modifier.fillMaxWidth().height(240.dp)) {
                if (picture.cutout == null) GarmentImage(picture.photo, false, Modifier.fillMaxSize(), 960)
                else Reveal(picture.photo, picture.cutout)
            }
            PictureActions(
                onFix = { onFix(picture.photo, picture) }, picker = picker,
                onKeepOriginal = if (picture.cutout != null) onKeepOriginal else null,
            )
        }
        is Draft.NoCutout -> FailureCard(
            "Couldn't remove the background",
            "Try again against a plain surface, cut it out by hand, or use the photo as it is.",
            "Retake" to picker.camera, "Use photo" to onKeepOriginal, "Cut out by hand" to { onFix(draft.photo, null) },
        )
        is Draft.Failed -> FailureCard(
            draft.message, "Try another picture.", "Take a photo" to picker.camera, "Choose from gallery" to picker.gallery,
        )
    }
}

/** What can be done with a picture that is ready. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PictureActions(onFix: (() -> Unit)?, picker: PhotoPicker, onKeepOriginal: (() -> Unit)? = null) {
    var changing by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        onFix?.let { TextButton(it) { Text("Fix cutout") } }
        TextButton({ changing = true }) { Text("Change photo") }
        onKeepOriginal?.let { TextButton(it) { Text("Keep original photo") } }
    }
    if (changing) AddSheet(picker) { changing = false }
}

/** The one showpiece animation: the background fades away and the garment settles. */
@Composable
private fun Reveal(photo: File, cutout: File) {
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
private fun FailureCard(
    title: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>,
    tertiary: Pair<String, () -> Unit>? = null,
) {
    AppCard(color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_error), null)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, Modifier.padding(bottom = 8.dp))
            val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            Button(primary.second, wide) { Text(primary.first) }
            // The usual grey outline disappears on the red card, above all in the dark theme.
            val ink = MaterialTheme.colorScheme.onErrorContainer
            listOfNotNull(secondary, tertiary).forEach { (label, action) ->
                OutlinedButton(
                    action, wide, colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
                    border = BorderStroke(1.dp, ink.copy(alpha = 0.6f)),
                ) { Text(label) }
            }
        }
    }
}

@Composable
fun EditScreen(id: Long, onBack: () -> Unit, model: PictureViewModel = viewModel()) {
    val repository = repository()
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState(initial = null)
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var replacement by rememberSaveable { mutableStateOf<String?>(null) }
    var takes by rememberSaveable { mutableIntStateOf(0) }
    val picker = rememberPhotoPicker { replacement = it.first().toString(); takes++ }
    LaunchedEffect(replacement, takes) { replacement?.let { model.start(0, Uri.parse(it), takes) } }

    WithCutoutEditor(model, 0) { editCutout ->
        Screen("Edit item", onBack, closeIcon = true) { modifier ->
            val item = items?.firstOrNull { it.id == id } ?: return@Screen
            // Null while the item keeps the picture it has.
            val draft = model.drafts[0]
            ItemForm(
                initial = Details(item.categoryId, item.color, item.seasons, item.notes),
                saveLabel = "Save changes", saving = saving || (draft != null && draft !is Draft.Ready), error = error, modifier = modifier,
                onSave = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            repository.updateItem(
                                item.copy(categoryId = it.categoryId!!, color = it.color, seasons = it.seasons, notes = it.notes),
                                (model.drafts[0] as? Draft.Ready)?.picture,
                            )
                            onBack()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = errorText(e, "Couldn't save that. Try again.")
                            saving = false
                        }
                    }
                },
            ) {
                if (draft != null) {
                    DraftPreview(draft, { model.keepOriginal(0) }, picker) { photo, picture ->
                        editCutout(CutoutSource(photo, picture?.cutout, picture?.crop)) {
                            model.use(0, Picture(photo, it.file, it.crop, picture?.before))
                        }
                    }
                } else {
                    Mat(Modifier.fillMaxWidth().height(240.dp)) { ItemImage(item, Modifier.fillMaxSize(), 960) }
                    val photo = repository.file(item.photo)
                    val source = CutoutSource(
                        photo, repository.file(item.image).takeIf { item.isCutout },
                        item.cropLeft?.let { left -> item.cropTop?.let { top -> Crop(left, top, 0, 0) } },
                    )
                    PictureActions(
                        // Backups may lack the original photo, and there is nothing to cut from without it.
                        onFix = if (remember(photo) { photo.isFile }) {
                            {
                                editCutout(source) {
                                    model.use(0, Picture(photo, it.file, it.crop, if (item.isCutout) it.startedFrom else it.whole))
                                }
                            }
                        } else null,
                        picker = picker,
                    )
                }
            }
        }
    }
}

@Composable
fun ItemScreen(id: Long, onBack: () -> Unit, onEdit: () -> Unit, onOutfit: (Long) -> Unit, onNewOutfit: () -> Unit) {
    val categories = LocalCategories.current
    val repository = repository()
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState(initial = null)
    val outfits by repository.outfits.collectAsState(initial = emptyList())
    val pieces by repository.pieces.collectAsState(initial = emptyList())
    var confirm by remember { mutableStateOf<List<String>?>(null) }
    val item = items?.firstOrNull { it.id == id }

    Screen(
        categories.mainOf(item?.categoryId)?.name.orEmpty(), onBack,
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
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Mat(Modifier.fillMaxWidth().height(400.dp).semantics { contentDescription = categories.describe(item) }) {
                ItemImage(item, Modifier.fillMaxSize().sharedGarment(item.id), 1200)
            }
            if (rememberGarment(repository.file(item.image), item.isCutout, 1200).failed) {
                Text("This picture can't be read. Change it or delete the item.")
                Button(onEdit, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Change photo") }
            }
            val facts = listOfNotNull(
                categories.subOf(item.categoryId)?.let { "Sub-category" to it.name },
                item.color?.let { "Colour" to it.label },
                seasonsOf(item.seasons).takeIf { it.isNotEmpty() }?.let { s -> "Season" to s.joinToString { it.label } },
                item.notes.takeIf { it.isNotBlank() }?.let { "Notes" to it },
            )
            if (facts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { facts.forEach { (label, value) -> Fact(label, value) } }
            }
            val byId = remember(items) { items.orEmpty().associateBy { it.id } }
            val piecesOf = remember(pieces) { pieces.groupBy { it.outfitId } }
            val using = outfits.filter { outfit -> piecesOf[outfit.id].orEmpty().any { it.itemId == id } }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (using.isNotEmpty()) {
                    Text("Outfits with this", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(using, key = { it.id }) { outfit ->
                            Column(Modifier.width(132.dp).clickable(onClickLabel = "Open") { onOutfit(outfit.id) }) {
                                OutfitPreview(piecesOf[outfit.id].orEmpty(), byId, Modifier.fillMaxWidth())
                                Text(outfit.name, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                OutlinedButton(onNewOutfit, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("New outfit with this") }
            }
        }
    }

    val affected = confirm
    if (affected != null && item != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete this item?") },
            text = {
                Text(
                    if (affected.isEmpty()) "It will be removed from your wardrobe."
                    else "It will also be removed from these outfits: ${affected.joinToString()}."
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
