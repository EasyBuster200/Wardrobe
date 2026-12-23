package io.github.easybuster200.wardrobe.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.WardrobeApp
import io.github.easybuster200.wardrobe.data.Categories
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Occasion
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.occasionsOf
import io.github.easybuster200.wardrobe.data.seasonsOf
import io.github.easybuster200.wardrobe.data.toMask
import io.github.easybuster200.wardrobe.data.toOccasionMask
import io.github.easybuster200.wardrobe.image.Garment
import io.github.easybuster200.wardrobe.image.GarmentCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

val LocalGarmentColors = staticCompositionLocalOf { LightGarment }

@Composable
fun WardrobeTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGarmentColors provides if (dark) DarkGarment else LightGarment) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = WardrobeType, shapes = WardrobeShapes, content = content,
        )
    }
}

@Composable
fun repository() = (LocalContext.current.applicationContext as WardrobeApp).repository

/** A decoded garment, or the reason there isn't one yet. */
data class GarmentState(val garment: Garment?, val failed: Boolean)

@Composable
fun rememberGarment(file: File, cutout: Boolean, side: Int): GarmentState {
    val density = LocalDensity.current.density
    val cached = GarmentCache.peek(file, side)
    val state by produceState(GarmentState(cached, false), file, side) {
        value = GarmentState(GarmentCache.peek(file, side), false)
        val loaded = withContext(Dispatchers.IO) { GarmentCache.load(file, side, cutout, density) }
        value = GarmentState(loaded, loaded == null)
    }
    return state
}

/** Draws the cutout with its halo and rim, filling a rectangle of the given size at the origin. */
fun DrawScope.drawGarment(garment: Garment, colors: GarmentColors, left: Float, top: Float, width: Float, height: Float, lift: Float = 1f) {
    val scale = width / garment.bitmap.width
    fun draw(bitmap: android.graphics.Bitmap, x: Float, y: Float, tint: androidx.compose.ui.graphics.Color?) {
        drawImage(
            image = bitmap.asImageBitmap(),
            dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
            dstSize = IntSize((bitmap.width * scale).roundToInt(), (bitmap.height * scale).roundToInt()),
            colorFilter = tint?.let { ColorFilter.tint(it) },
        )
    }
    garment.halo?.let {
        draw(it, left + garment.haloOffsetX * scale, top + garment.haloOffsetY * scale + 2.dp.toPx() * lift,
            colors.halo.copy(alpha = (colors.halo.alpha * lift).coerceAtMost(1f)))
    }
    garment.rim?.let { draw(it, left - garment.rimWidth * scale, top - garment.rimWidth * scale, colors.rim) }
    // Never tinted or filtered: the garment keeps its own colour.
    drawImage(
        image = garment.bitmap.asImageBitmap(),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
    )
}

/** A cutout is fitted inside the box; a photo kept with its background is cropped to fill it. */
@Composable
fun GarmentImage(file: File, cutout: Boolean, modifier: Modifier = Modifier, side: Int = 480) {
    val state = rememberGarment(file, cutout, side)
    val colors = LocalGarmentColors.current
    // A photo that keeps its background is clipped to the mat's rounded corners.
    val shaped = if (cutout) modifier else modifier.clip(LocalMatShape.current)
    Box(shaped, contentAlignment = Alignment.Center) {
        if (state.failed) {
            Icon(painterResource(R.drawable.ic_warning), "Picture can't be read", tint = MaterialTheme.colorScheme.onSurface)
        }
        val garment = state.garment ?: return@Box
        Canvas(Modifier.fillMaxSize()) {
            val bw = garment.bitmap.width.toFloat()
            val bh = garment.bitmap.height.toFloat()
            if (cutout) {
                val inset = 8.dp.toPx()
                val scale = minOf((size.width - 2 * inset) / bw, (size.height - 2 * inset) / bh)
                drawGarment(garment, colors, (size.width - bw * scale) / 2, (size.height - bh * scale) / 2, bw * scale, bh * scale)
            } else {
                val scale = maxOf(size.width / bw, size.height / bh)
                val srcW = (size.width / scale).roundToInt().coerceAtMost(garment.bitmap.width)
                val srcH = (size.height / scale).roundToInt().coerceAtMost(garment.bitmap.height)
                drawImage(
                    image = garment.bitmap.asImageBitmap(),
                    srcOffset = IntOffset((garment.bitmap.width - srcW) / 2, (garment.bitmap.height - srcH) / 2),
                    srcSize = IntSize(srcW, srcH),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                )
            }
        }
    }
}

@Composable
fun ItemImage(item: Item, modifier: Modifier = Modifier, side: Int = 480) =
    GarmentImage(repository().file(item.image), item.isCutout, modifier, side)

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavVisibility = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Lets a garment travel from its grid tile to the item screen. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedGarment(id: Long): Modifier {
    val transition = LocalSharedTransition.current ?: return this
    val visibility = LocalNavVisibility.current ?: return this
    return with(transition) {
        this@sharedGarment.sharedElement(rememberSharedContentState("item-$id"), visibility)
    }
}

/** The corners of the mat a garment lies on, so a photo that fills it is cut to match. */
private val LocalMatShape = staticCompositionLocalOf<Shape> { RectangleShape }

/** The grey a garment lies on. Tiles use the medium corners, the canvas and large previews the large ones. */
@Composable
fun Mat(modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMatShape provides shape) {
        Box(modifier.background(LocalGarmentColors.current.mat, shape), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit,
) = Card(modifier.fillMaxWidth(), MaterialTheme.shapes.large, CardDefaults.cardColors(containerColor = color), content = content)

/**
 * A titled group of choices. Chips and swatches bring 8dp of their own above and below, as part of
 * their touch target. Put 16dp between groups, so each title sits closer to its own choices.
 */
@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

/** A pushed screen: title and a back (or close) button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: () -> Unit,
    closeIcon: Boolean = false,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onBack) {
                        Icon(painterResource(if (closeIcon) R.drawable.ic_close else R.drawable.ic_arrow_back), if (closeIcon) "Close" else "Back")
                    }
                },
                actions = { actions() },
            )
        },
        bottomBar = bottomBar,
    ) { padding -> content(Modifier.padding(padding)) }
}

/** [logo] shows the app's logo instead of a hanger, to greet someone whose wardrobe is still empty. */
@Composable
fun EmptyState(title: String, body: String, primary: Pair<String, () -> Unit>?, secondary: Pair<String, () -> Unit>? = null, logo: Boolean = false) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (logo) {
            // Two drawings rather than a tint: the white one is thinner, because white on dark looks heavier.
            val dark = LocalGarmentColors.current == DarkGarment
            Image(painterResource(if (dark) R.drawable.logo_symbol_white else R.drawable.logo_symbol_denim), null, Modifier.size(96.dp))
        } else {
            Icon(painterResource(R.drawable.ic_checkroom), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        primary?.let { (label, action) -> Button(action, Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text(label) } }
        secondary?.let { (label, action) -> OutlinedButton(action, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) } }
    }
}

/** A filter chip that shows a check when selected, so the choice doesn't rely on colour. */
@Composable
fun CheckChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) }
        } else null,
    )
}

/** The categories in use, for every screen. */
val LocalCategories = staticCompositionLocalOf { Categories(emptyList()) }

/**
 * Chooses which clothes to show. The row starts with the categories; choosing one replaces them by
 * its sub-categories, after an arrow that leads back. [selected] is either kind, or null for all.
 */
@Composable
fun CategoryFilter(selected: Long?, onSelect: (Long?) -> Unit) {
    val categories = LocalCategories.current
    val main = categories.mainOf(selected)
    key(main?.id) { // Each row starts scrolled to its beginning.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (main == null) {
                item { CheckChip("All", true) { onSelect(null) } }
                items(categories.mains, key = { it.id }) { CheckChip(it.name, false) { onSelect(it.id) } }
            } else {
                item {
                    AssistChip(
                        onClick = { onSelect(null) },
                        label = { Text(main.name) },
                        modifier = Modifier.semantics { contentDescription = "${main.name}, back to all categories" },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(18.dp)) },
                    )
                }
                item { CheckChip("All", selected == main.id) { onSelect(main.id) } }
                items(categories.subsOf(main.id), key = { it.id }) { CheckChip(it.name, selected == it.id) { onSelect(it.id) } }
            }
        }
    }
}

/** A row of colours to choose from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatches(isSelected: (GarmentColor) -> Boolean, role: Role, onClick: (GarmentColor) -> Unit) {
    // The circles are smaller than their touch targets; this lines them up with the text above.
    FlowRow(Modifier.offset(x = (-8).dp)) {
        GarmentColor.entries.forEach { swatch ->
            val selected = isSelected(swatch)
            Box(
                Modifier.size(48.dp)
                    .selectable(selected, role = role) { onClick(swatch) }
                    .semantics { contentDescription = swatch.label },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Box(Modifier.size(42.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
                Box(
                    Modifier.size(32.dp).background(Color(swatch.argb), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
            }
        }
    }
}

/** [mask] holds a bit per season; a tap reports the bit to flip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeasonChips(mask: Int, onFlip: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Season.entries.forEach { CheckChip(it.label, it in seasonsOf(mask)) { onFlip(setOf(it).toMask()) } }
    }
}

/** [mask] holds a bit per occasion; a tap reports the bit to flip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OccasionChips(mask: Int, onFlip: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Occasion.entries.forEach { CheckChip(it.label, it in occasionsOf(mask)) { onFlip(setOf(it).toOccasionMask()) } }
    }
}

class PhotoPicker(val camera: () -> Unit, val gallery: () -> Unit)

/** The most photos that can be added in one go. */
const val MAX_PICKED = 50

/**
 * The phone's own camera app and photo picker, so the app needs no permissions.
 * With [several], the gallery lets you choose more than one photo.
 */
@Composable
fun rememberPhotoPicker(several: Boolean = false, onPicked: (List<Uri>) -> Unit): PhotoPicker {
    val context = LocalContext.current
    // A fixed path, so the result still arrives if Android closed the app while the camera was open.
    fun captureUri(): Uri {
        val file = File(context.cacheDir, "camera/capture.jpg").apply { parentFile?.mkdirs() }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) onPicked(listOf(captureUri()))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(listOf(uri))
    }
    val gallerySeveral = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED)) { uris ->
        // Phones without the system photo picker don't enforce the limit.
        if (uris.size > MAX_PICKED) Toast.makeText(context, "Only the first $MAX_PICKED photos will be added", Toast.LENGTH_LONG).show()
        if (uris.isNotEmpty()) onPicked(uris.take(MAX_PICKED))
    }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    fun launch(what: () -> Unit) = try {
        what()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can do that", Toast.LENGTH_LONG).show()
    }
    return PhotoPicker(
        camera = { launch { camera.launch(captureUri()) } },
        gallery = { launch { if (several) gallerySeveral.launch(images) else gallery.launch(images) } },
    )
}
