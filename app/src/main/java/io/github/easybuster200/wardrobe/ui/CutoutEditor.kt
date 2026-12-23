package io.github.easybuster200.wardrobe.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Crop
import io.github.easybuster200.wardrobe.image.Images
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** A photo to cut from, and the cutout to start with. [crop] is null if its place in the photo isn't known. */
class CutoutSource(val photo: File, val cutout: File?, val crop: Crop?)

/** [startedFrom] is the crop the editor opened with, and [whole] the full photo. */
class EditedCutout(val file: File, val crop: Crop, val startedFrom: Crop?, val whole: Crop)

/** One brush movement, in photo pixels. */
private class BrushStroke(val erase: Boolean, val width: Float) {
    val points = mutableListOf<Offset>()
}

/** The photo and an editable mask of the same size: opaque where the garment is kept. */
class CutoutViewModel(app: Application) : AndroidViewModel(app) {
    class Request(val source: CutoutSource, val onDone: (EditedCutout) -> Unit)

    var request by mutableStateOf<Request?>(null)
        private set
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    var mask: Bitmap? = null
        private set
    /** Goes up whenever [mask] is painted on, so the screen knows to redraw. */
    var version by mutableIntStateOf(0)
        private set
    var strokeCount by mutableIntStateOf(0)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var start: Bitmap? = null
    private var startedFrom: Crop? = null
    private val strokes = mutableListOf<BrushStroke>()
    private var job: Job? = null

    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val erase = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    fun open(source: CutoutSource, onDone: (EditedCutout) -> Unit) {
        close()
        request = Request(source, onDone)
        val app = getApplication<WardrobeApp>()
        job = viewModelScope.launch {
            try {
                val (picture, first, crop) = withContext(Dispatchers.Default) {
                    val picture = BitmapFactory.decodeFile(source.photo.path) ?: throw IOException("Can't read photo")
                    val first = firstMask(app, picture, source)
                    Triple(picture, first, Images.cut(picture, first)?.crop)
                }
                start = first
                startedFrom = crop
                mask = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ALPHA_8)
                photo = picture
                repaint()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't read that picture."
            } catch (e: OutOfMemoryError) {
                error = "That picture is too large for this phone."
            }
        }
    }

    private fun firstMask(app: WardrobeApp, picture: Bitmap, source: CutoutSource): Bitmap {
        val cutout = source.cutout?.let { BitmapFactory.decodeFile(it.path) }
        if (cutout != null && source.crop != null) {
            val mask = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            Canvas(mask).drawBitmap(cutout, source.crop.left.toFloat(), source.crop.top.toFloat(), null)
            return mask
        }
        // No cutout yet, or one from version 1.0, which the same model finds again.
        val found = try {
            app.segmenter.mask(picture)
        } catch (e: Throwable) {
            android.util.Log.w("Wardrobe", "Background removal failed", e)
            null
        }
        return found ?: Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
        }
    }

    private fun repaint() {
        val target = mask ?: return
        target.eraseColor(0)
        start?.let { Canvas(target).drawBitmap(it, 0f, 0f, null) }
        strokes.forEach { stroke -> stroke.points.indices.forEach { paint(stroke, it) } }
        strokeCount = strokes.size
        version++
    }

    private fun paint(stroke: BrushStroke, index: Int) {
        val to = stroke.points[index]
        val from = stroke.points[maxOf(0, index - 1)]
        brush.strokeWidth = stroke.width
        brush.xfermode = if (stroke.erase) erase else null
        Canvas(mask ?: return).run {
            // A line without length draws nothing on some phones, so a tap paints a dot.
            if (from == to) drawPoint(to.x, to.y, brush) else drawLine(from.x, from.y, to.x, to.y, brush)
        }
    }

    fun beginStroke(erase: Boolean, width: Float, at: Offset) {
        strokes += BrushStroke(erase, width)
        strokeCount = strokes.size
        extendStroke(at)
    }

    fun extendStroke(to: Offset) {
        val stroke = strokes.lastOrNull() ?: return
        stroke.points += to
        paint(stroke, stroke.points.lastIndex)
        error = null
        version++
    }

    fun undo() {
        strokes.removeLastOrNull() ?: return
        repaint()
    }

    fun save(file: () -> File) {
        val request = request ?: return
        val picture = photo ?: return
        val painted = mask ?: return
        saving = true
        error = null
        job = viewModelScope.launch {
            try {
                val edited = withContext(Dispatchers.Default) {
                    val full = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
                    Canvas(full).drawBitmap(painted, 0f, 0f, Paint())
                    Images.cut(picture, full)?.let { result ->
                        EditedCutout(
                            file().also { Images.save(result.bitmap, it) }, result.crop,
                            startedFrom, Crop(0, 0, picture.width, picture.height),
                        )
                    }
                }
                if (edited == null) {
                    error = "Nothing is left. Restore part of the garment first."
                } else {
                    request.onDone(edited)
                    close()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorText(e, "Couldn't save that. Try again.")
            } finally {
                saving = false
            }
        }
    }

    fun close() {
        // Not the job that called this, which is about to end anyway.
        if (!saving) job?.cancel()
        request = null
        photo = null
        mask = null
        start = null
        startedFrom = null
        strokes.clear()
        strokeCount = 0
        error = null
    }
}

/** Where the photo is on screen: its top left corner, and screen pixels per photo pixel. */
data class View(val left: Float, val top: Float, val scale: Float) {
    fun toPhoto(x: Float, y: Float) = Offset((x - left) / scale, (y - top) / scale)

    /** Zooms around a point and pans, keeping the photo over the middle of the screen. */
    fun moved(cx: Float, cy: Float, zoom: Float, panX: Float, panY: Float, fit: Float, w: Float, h: Float, pw: Float, ph: Float): View {
        val next = (scale * zoom).coerceIn(fit, fit * MAX_ZOOM)
        val ratio = next / scale
        return View(
            (cx - (cx - left) * ratio + panX).coerceIn(w / 2 - pw * next, w / 2),
            (cy - (cy - top) * ratio + panY).coerceIn(h / 2 - ph * next, h / 2),
            next,
        )
    }

    companion object {
        const val MAX_ZOOM = 8f

        fun fitting(w: Float, h: Float, pw: Float, ph: Float): View {
            val scale = minOf(w / pw, h / ph)
            return View((w - pw * scale) / 2, (h - ph * scale) / 2, scale)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutoutEditor(model: CutoutViewModel, newFile: () -> File) {
    var erasing by rememberSaveable { mutableStateOf(true) }
    var size by rememberSaveable { mutableFloatStateOf(32f) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    val leave = {
        when {
            model.saving -> Unit
            model.strokeCount > 0 -> discarding = true
            else -> model.close()
        }
    }
    BackHandler(onBack = leave)
    val ready = model.photo != null && !model.saving

    Screen(
        "Fix cutout", leave, closeIcon = true,
        actions = {
            IconButton(model::undo, enabled = ready && model.strokeCount > 0) { Icon(painterResource(R.drawable.ic_undo), "Undo") }
            TextButton({ model.save(newFile) }, enabled = ready && model.strokeCount > 0) { Text("Done") }
        },
    ) { modifier ->
        Column(modifier.fillMaxSize().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Mat(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                val photo = model.photo
                if (photo != null) BrushArea(model, photo, erasing, size)
                else if (model.error == null) CircularProgressIndicator()
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    if (erasing) "Paint over anything that isn't the garment. Use two fingers to zoom."
                    else "Paint over the parts of the garment that are missing. Use two fingers to zoom.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    listOf(Triple(true, "Erase", R.drawable.ic_ink_eraser), Triple(false, "Restore", R.drawable.ic_brush))
                        .forEachIndexed { index, (value, label, icon) ->
                            SegmentedButton(
                                erasing == value, { erasing = value }, SegmentedButtonDefaults.itemShape(index, 2),
                                icon = { SegmentedButtonDefaults.Icon(erasing == value) { Icon(painterResource(icon), null) } },
                            ) { Text(label) }
                        }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Brush size", style = MaterialTheme.typography.labelLarge)
                    Slider(size, { size = it }, Modifier.weight(1f).semantics { contentDescription = "Brush size" }, valueRange = 8f..80f)
                }
            }
        }
    }

    if (discarding) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text("Discard changes?") },
            text = { Text("What you painted hasn't been saved.") },
            confirmButton = {
                TextButton({ discarding = false; model.close() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ discarding = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun BrushArea(model: CutoutViewModel, photo: Bitmap, erasing: Boolean, size: Float) {
    BoxWithConstraints(Modifier.fillMaxSize().clip(MaterialTheme.shapes.large)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val pw = photo.width.toFloat()
        val ph = photo.height.toFloat()
        val fit = remember(w, h, photo) { View.fitting(w, h, pw, ph) }
        var view by remember(fit) { mutableStateOf(fit) }
        var finger by remember { mutableStateOf<Offset?>(null) }
        val brush = with(LocalDensity.current) { size.dp.toPx() }
        val currentErasing by rememberUpdatedState(erasing)
        val currentBrush by rememberUpdatedState(brush)
        val outline = MaterialTheme.colorScheme.primary

        val gestures = Modifier.pointerInput(photo, fit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                if (model.saving) return@awaitEachGesture
                model.beginStroke(currentErasing, currentBrush / view.scale, view.toPhoto(down.position.x, down.position.y))
                finger = down.position
                var travelled = 0f
                var painting = true
                do {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size > 1) {
                        // The first finger of a pinch lands a moment early; take back the dot it made.
                        if (painting && travelled < 24.dp.toPx()) model.undo()
                        painting = false
                        finger = null
                        val at = event.calculateCentroid()
                        val pan = event.calculatePan()
                        if (at != Offset.Unspecified) {
                            view = view.moved(at.x, at.y, event.calculateZoom(), pan.x, pan.y, fit.scale, w, h, pw, ph)
                        }
                    } else if (painting && pressed.size == 1) {
                        val change = pressed.first()
                        travelled += (change.position - change.previousPosition).getDistance()
                        // Include the points between frames, so fast strokes stay smooth.
                        change.historical.forEach { model.extendStroke(view.toPhoto(it.position.x, it.position.y)) }
                        if (change.position != change.previousPosition) {
                            model.extendStroke(view.toPhoto(change.position.x, change.position.y))
                        }
                        finger = change.position
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                finger = null
            }
        }

        val picture = remember(photo) { photo.asImageBitmap() }
        val label = "Photo to paint on"
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = label }.then(gestures)) {
            model.version // Read here so painting redraws the canvas.
            val mask = model.mask?.asImageBitmap() ?: return@Canvas
            withTransform({
                translate(view.left, view.top)
                scale(view.scale, view.scale, Offset.Zero)
            }) {
                // A ghost of the whole photo shows what can be brought back.
                drawImage(picture, alpha = 0.25f)
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(
                        androidx.compose.ui.geometry.Rect(0f, 0f, pw, ph), androidx.compose.ui.graphics.Paint(),
                    )
                    // Mask first: an alpha-only bitmap can't erase what is already drawn (its gaps count as "leave alone").
                    drawImage(mask)
                    drawImage(picture, blendMode = BlendMode.SrcIn)
                    canvas.restore()
                }
            }
            finger?.let { drawCircle(outline, brush / 2, it, style = Stroke(2.dp.toPx())) }
        }
    }
}
