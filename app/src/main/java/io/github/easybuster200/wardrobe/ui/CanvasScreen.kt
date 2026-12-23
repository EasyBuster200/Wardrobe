package io.github.easybuster200.wardrobe.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.WardrobeFilter
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.image.Garment
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val SIDE = 720

/** Height over width of each item's picture, learnt as the pictures decode. */
private typealias Aspects = MutableMap<Long, Float>

private fun boxOf(p: Placed, aspect: Float, w: Float, h: Float) =
    Box(p.x * w, p.y * h, p.width * w, p.width * w * aspect, p.rotation)

/** A read-only rendering of an outfit on its 3:4 mat. */
@Composable
fun OutfitPreview(pieces: List<Piece>, items: Map<Long, Item>, modifier: Modifier) {
    val aspects = remember { mutableStateMapOf<Long, Float>() }
    Mat(modifier.aspectRatio(0.75f)) {
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            pieces.forEach { p ->
                val item = items[p.itemId] ?: return@forEach
                key(p.id) { PieceImage(item, Placed(0, p.itemId, p.x, p.y, p.width, p.rotation), aspects, w, h, false, 480) }
            }
        }
    }
}

@Composable
private fun PieceImage(item: Item, p: Placed, aspects: Aspects, w: Float, h: Float, lifted: Boolean, side: Int) {
    val state = rememberGarment(repository().file(item.image), item.isCutout, side)
    val garment = state.garment ?: return
    val aspect = garment.bitmap.height.toFloat() / garment.bitmap.width
    LaunchedEffect(item.id, aspect) { aspects[item.id] = aspect }
    val lift by animateFloatAsState(if (lifted) 1f else 0f, tween(100), label = "lift")
    val colors = LocalGarmentColors.current
    Canvas(Modifier.fillMaxSize()) {
        drawPiece(garment, colors, p, w, h, lift)
    }
}

/** Draws one piece on a canvas of [w] by [h]. [lift] goes to 1 while it is dragged. */
fun DrawScope.drawPiece(garment: Garment, colors: GarmentColors, p: Placed, w: Float, h: Float, lift: Float = 0f) {
    val width = p.width * w * (1f + 0.04f * lift)
    val height = width * garment.bitmap.height / garment.bitmap.width
    val center = Offset(p.x * w, p.y * h)
    rotate(p.rotation, center) {
        drawGarment(garment, colors, center.x - width / 2, center.y - height / 2, width, height, 1f + lift)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasScreen(id: Long, firstItem: Long, onBack: () -> Unit, model: CanvasViewModel = viewModel()) {
    LaunchedEffect(id) { model.load(id, firstItem) }
    val items by repository().items.collectAsState(initial = emptyList())
    val byId = items.associateBy { it.id }
    var naming by rememberSaveable { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    val leave = { if (model.changed) discarding = true else onBack() }
    BackHandler(onBack = leave)

    Screen(
        model.outfit?.name ?: "New outfit", leave, closeIcon = true,
        actions = { TextButton({ naming = true }, enabled = model.pieces.isNotEmpty()) { Text("Save") } },
    ) { modifier ->
        Column(modifier.fillMaxSize().navigationBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                EditableCanvas(model, byId)
            }
            model.error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
            ToolBar(model)
            LazyRow(
                Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.surfaceContainer),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Box(
                        Modifier.size(60.dp, 80.dp).clickable { browsing = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ic_add), "All clothes") }
                }
                items(items, key = { it.id }) { item -> StripTile(item, Modifier.size(60.dp, 80.dp)) { model.add(item.id) } }
            }
        }
    }

    if (browsing) {
        var filter by rememberSaveable { mutableStateOf<Long?>(null) }
        ModalBottomSheet({ browsing = false }) {
            val categories = LocalCategories.current
            val shown = items.filter { WardrobeFilter(categoryId = filter).matches(it, categories) }
            CategoryFilter(filter) { filter = it }
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp),
                Modifier.fillMaxWidth().height(400.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.id }) { item ->
                    StripTile(item, Modifier.aspectRatio(0.75f)) { model.add(item.id); browsing = false }
                }
            }
        }
    }

    if (naming) {
        var name by rememberSaveable { mutableStateOf(model.suggestedName) }
        var occasions by rememberSaveable { mutableIntStateOf(model.outfit?.occasions ?: 0) }
        var seasons by rememberSaveable { mutableIntStateOf(model.outfit?.seasons ?: 0) }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save outfit") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") })
                    Text("Occasion, optional", style = MaterialTheme.typography.titleSmall)
                    OccasionChips(occasions) { occasions = occasions xor it }
                    Text("Season, optional", style = MaterialTheme.typography.titleSmall)
                    SeasonChips(seasons) { seasons = seasons xor it }
                }
            },
            confirmButton = {
                TextButton({ naming = false; model.save(name.trim(), occasions, seasons, onBack) }, enabled = name.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton({ naming = false }) { Text("Cancel") } },
        )
    }

    if (discarding) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text("Discard changes?") },
            text = { Text("This outfit has changes that aren't saved.") },
            confirmButton = {
                TextButton({ discarding = false; onBack() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ discarding = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun StripTile(item: Item, modifier: Modifier, onClick: () -> Unit) {
    val description = LocalCategories.current.describe(item)
    Mat(modifier.semantics { contentDescription = description }.clickable(onClickLabel = "Add to outfit", onClick = onClick)) {
        ItemImage(item, Modifier.fillMaxSize(), 240)
    }
}

@Composable
private fun EditableCanvas(model: CanvasViewModel, items: Map<Long, Item>) {
    val aspects = remember { mutableStateMapOf<Long, Float>() }
    val categories = LocalCategories.current
    var dragging by remember { mutableStateOf<Int?>(null) }
    val currentItems by rememberUpdatedState(items)
    val reach = with(LocalDensity.current) { 24.dp.toPx() }
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface

    Mat(Modifier.aspectRatio(0.75f)) {
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()

            fun box(p: Placed) = boxOf(p, aspects[p.itemId] ?: 1.33f, w, h)

            // One gesture handler for the whole canvas, so all coordinates share a frame.
            val gestures = Modifier.pointerInput(w, h) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val at = down.position
                    val current = model.pieces.firstOrNull { it.key == model.selected }
                    val resizing = current != null && CanvasMath.onCorner(box(current), at.x, at.y, reach)
                    if (!resizing) {
                        val hit = model.pieces.lastOrNull { it.itemId in currentItems && CanvasMath.contains(box(it), at.x, at.y) }
                        model.selected = hit?.key
                    }
                    val key = model.selected ?: return@awaitEachGesture
                    val start = model.pieces.first { it.key == key }
                    val startDistance = hypot(at.x - start.x * w, at.y - start.y * h).coerceAtLeast(1f)
                    var moved = Offset.Zero
                    var past = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        val pan = event.calculatePan()
                        moved += pan
                        // Ignore the small wobble of a tap.
                        past = past || moved.getDistance() > viewConfiguration.touchSlop ||
                            (fingers > 1 && event.calculateCentroidSize() > 0f)
                        if (past) {
                            dragging = key
                            if (resizing && fingers == 1) {
                                val pointer = event.changes.first().position
                                model.update(key) {
                                    val distance = hypot(pointer.x - it.x * w, pointer.y - it.y * h)
                                    it.copy(width = start.width * distance / startDistance)
                                }
                            } else {
                                val zoom = event.calculateZoom()
                                val turn = event.calculateRotation()
                                model.update(key) {
                                    it.copy(x = it.x + pan.x / w, y = it.y + pan.y / h, width = it.width * zoom, rotation = it.rotation + turn)
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    dragging = null
                }
            }

            Box(Modifier.fillMaxSize().then(gestures)) {
                if (model.pieces.isEmpty()) {
                    Text(
                        "Tap clothes below to add them",
                        Modifier.align(Alignment.Center).padding(24.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                model.pieces.forEach { p ->
                    val item = items[p.itemId] ?: return@forEach
                    key(p.key) { PieceImage(item, p, aspects, w, h, dragging == p.key, SIDE) }
                }
                // Selection frame and corner handles, above every piece.
                val selected = model.pieces.firstOrNull { it.key == model.selected }
                if (selected != null) {
                    Canvas(Modifier.fillMaxSize()) {
                        val corners = CanvasMath.corners(box(selected)).map { Offset(it.first, it.second) }
                        corners.indices.forEach { drawLine(primary, corners[it], corners[(it + 1) % 4], 2.dp.toPx()) }
                        corners.forEach {
                            drawCircle(surface, 8.dp.toPx(), it)
                            drawCircle(primary, 8.dp.toPx(), it, style = Stroke(2.dp.toPx()))
                        }
                    }
                }
                // Invisible nodes so TalkBack can reach and change each piece.
                model.pieces.forEach { p ->
                    val item = items[p.itemId] ?: return@forEach
                    fun action(label: String, run: () -> Unit) = CustomAccessibilityAction(label) { model.selected = p.key; run(); true }
                    fun change(label: String, edit: (Placed) -> Placed) = action(label) { model.update(p.key, edit) }
                    key(p.key) {
                        Box(
                            Modifier.offset { IntOffset((p.x * w - 24.dp.toPx()).roundToInt(), (p.y * h - 24.dp.toPx()).roundToInt()) }
                                .size(48.dp)
                                .semantics {
                                    contentDescription = categories.describe(item)
                                    this.selected = model.selected == p.key
                                    onClick("Select") { model.selected = p.key; true }
                                    customActions = listOf(
                                        change("Move left") { it.copy(x = it.x - 0.05f) },
                                        change("Move right") { it.copy(x = it.x + 0.05f) },
                                        change("Move up") { it.copy(y = it.y - 0.05f) },
                                        change("Move down") { it.copy(y = it.y + 0.05f) },
                                        action("Bring forward") { model.restack(p.key, 1) },
                                        action("Send back") { model.restack(p.key, -1) },
                                        change("Smaller") { it.copy(width = it.width / 1.1f) },
                                        change("Larger") { it.copy(width = it.width * 1.1f) },
                                        change("Rotate 15 degrees") { it.copy(rotation = it.rotation + 15f) },
                                        action("Remove") { model.remove(p.key) },
                                    )
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolBar(model: CanvasViewModel) {
    val key = model.selected
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        @Composable
        fun tool(icon: Int, label: String, run: (Int) -> Unit) {
            IconButton({ key?.let(run) }, enabled = key != null) { Icon(painterResource(icon), label) }
        }
        tool(R.drawable.ic_flip_to_front, "Bring forward") { model.restack(it, 1) }
        tool(R.drawable.ic_flip_to_back, "Send back") { model.restack(it, -1) }
        tool(R.drawable.ic_zoom_out, "Smaller") { k -> model.update(k) { it.copy(width = it.width / 1.1f) } }
        tool(R.drawable.ic_zoom_in, "Larger") { k -> model.update(k) { it.copy(width = it.width * 1.1f) } }
        tool(R.drawable.ic_rotate_right, "Rotate 15 degrees") { k -> model.update(k) { it.copy(rotation = it.rotation + 15f) } }
        tool(R.drawable.ic_delete, "Remove from outfit") { model.remove(it) }
    }
}
