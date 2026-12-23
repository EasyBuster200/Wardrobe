package io.github.easybuster200.wardrobe.ui

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.OutfitFilter
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.WardrobeFilter
import io.github.easybuster200.wardrobe.data.isBackupDue
import io.github.easybuster200.wardrobe.data.occasionsOf
import io.github.easybuster200.wardrobe.data.seasonsOf
import io.github.easybuster200.wardrobe.data.snoozeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onAdd: (List<Uri>) -> Unit, onItem: (Long) -> Unit, onOutfit: (Long) -> Unit, onSettings: () -> Unit, onBackup: () -> Unit) {
    val repository = repository()
    // Null until the database has answered, so the empty state doesn't flash.
    val items by repository.items.collectAsState(initial = null)
    val outfits by repository.outfits.collectAsState(initial = null)
    val pieces by repository.pieces.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val categories = LocalCategories.current
    var chosenCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    val category = chosenCategory?.takeIf { categories[it] != null } // It may have been deleted since.
    var colors by rememberSaveable { mutableStateOf(emptyList<GarmentColor>()) }
    var seasons by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val filter = remember(category, colors, seasons, query) {
        WardrobeFilter(category, colors.toSet(), seasonsOf(seasons), query)
    }
    var outfitOccasions by rememberSaveable { mutableIntStateOf(0) }
    var outfitSeasons by rememberSaveable { mutableIntStateOf(0) }
    val outfitFilter = remember(outfitOccasions, outfitSeasons, query) {
        OutfitFilter(occasionsOf(outfitOccasions), seasonsOf(outfitSeasons), query)
    }
    // The search words stay when switching tabs, so "jumper" finds the jumper and then its outfits.
    val stopSearching = { searching = false; query = "" }
    BackHandler(enabled = tab == 0 && category != null) { chosenCategory = null }
    BackHandler(enabled = searching, onBack = stopSearching)
    val byId = remember(items) { items.orEmpty().associateBy { it.id } }
    val piecesOf = remember(pieces) { pieces.groupBy { it.outfitId } }
    val shownOutfits = remember(outfits, piecesOf, byId, outfitFilter, categories) {
        outfits.orEmpty().filter { outfit ->
            outfitFilter.matches(outfit, piecesOf[outfit.id].orEmpty().mapNotNull { byId[it.itemId] }, categories)
        }
    }
    val backupTimes by repository.backupTimes.collectAsState(initial = null)
    var adding by rememberSaveable { mutableStateOf(false) }
    val picker = rememberPhotoPicker(several = true, onPicked = onAdd)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    val expanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == 0) "Wardrobe" else "Outfits", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    val inUse = if (tab == 0) filter.sheetCount else outfitFilter.sheetCount
                    if (if (tab == 0) !items.isNullOrEmpty() else !outfits.isNullOrEmpty()) {
                        IconButton({ if (searching) stopSearching() else searching = true }) {
                            Icon(painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search), if (searching) "Close search" else "Search")
                        }
                        IconButton({ filtering = true }) {
                            BadgedBox({ if (inUse > 0) Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Text("$inUse") } }) {
                                Icon(
                                    painterResource(R.drawable.ic_tune),
                                    if (inUse > 0) "Filter, $inUse in use" else "Filter",
                                )
                            }
                        }
                    }
                    IconButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                listOf(
                    Triple("Wardrobe", R.drawable.ic_checkroom, R.drawable.ic_checkroom_fill),
                    Triple("Outfits", R.drawable.ic_style, R.drawable.ic_style_fill),
                ).forEachIndexed { index, (label, icon, filled) ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(painterResource(if (tab == index) filled else icon), null) },
                        label = { Text(label) },
                    )
                }
            }
        },
        floatingActionButton = {
            val all = items
            val show = if (tab == 0) !all.isNullOrEmpty() else !outfits.isNullOrEmpty()
            if (show) {
                ExtendedFloatingActionButton(
                    onClick = { if (tab == 0) adding = true else onOutfit(0) },
                    expanded = tab == 1 || expanded,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(painterResource(R.drawable.ic_add), if (tab == 0) "Add clothes" else "New outfit") },
                    text = { Text(if (tab == 0) "Add clothes" else "New outfit") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val all = items ?: return@Column
            if (tab == 0) {
                if (all.isEmpty()) {
                    EmptyState("No clothes yet", "Photograph a piece of clothing to start your wardrobe.",
                        "Take a photo" to picker.camera, "Choose from gallery" to picker.gallery, logo = true)
                } else {
                    if (searching) SearchField("Search your clothes", query) { query = it }
                    else if (backupTimes?.isBackupDue(all, outfits.orEmpty(), System.currentTimeMillis()) == true) {
                        BackupReminder(onBackup) { scope.launch { repository.snoozeBackupReminder(snoozeFrom(System.currentTimeMillis())) } }
                    }
                    CategoryFilter(category) { chosenCategory = it }
                    val shown = remember(all, filter, categories) { all.filter { filter.matches(it, categories) } }
                    if (shown.isEmpty() && filter.isNarrowed) {
                        EmptyState("Nothing matches", nothingFits(categories[category]?.name?.lowercase() ?: "clothes", query, filter.sheetCount),
                            "Show all clothes" to { chosenCategory = null; colors = emptyList(); seasons = 0; stopSearching() })
                    } else if (shown.isEmpty()) {
                        EmptyState("No ${categories[category]?.name?.lowercase()} yet", "Clothes you add to this category show up here.",
                            "Add clothes" to { adding = true })
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(104.dp),
                            state = gridState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(shown, key = { it.id }) { item -> GarmentTile(item) { onItem(item.id) } }
                        }
                    }
                }
            } else {
                val saved = outfits ?: return@Column
                if (saved.isEmpty()) {
                    if (all.isEmpty()) {
                        EmptyState("No outfits yet", "Add some clothes first, then combine them here.",
                            "Add clothes" to { adding = true })
                    } else {
                        EmptyState("No outfits yet", "Arrange your clothes on a canvas and save the result.",
                            "New outfit" to { onOutfit(0) })
                    }
                } else {
                    if (searching) SearchField("Search your outfits", query) { query = it }
                    if (shownOutfits.isEmpty()) {
                        EmptyState("Nothing matches", nothingFits("outfits", query, outfitFilter.sheetCount),
                            "Show all outfits" to { outfitOccasions = 0; outfitSeasons = 0; stopSearching() })
                    } else LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(shownOutfits, key = { it.id }) { outfit ->
                            OutfitCard(
                                outfit, piecesOf[outfit.id].orEmpty(), byId,
                                onOpen = { onOutfit(outfit.id) },
                                onShare = {
                                    scope.launch {
                                        try {
                                            context.startActivity(OutfitPicture.share(repository, outfit))
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            snackbar.showSnackbar(errorText(e, "Couldn't make the picture. Try again."))
                                        }
                                    }
                                },
                                onSavePicture = {
                                    scope.launch {
                                        val message = try {
                                            if (Build.VERSION.SDK_INT >= 29) OutfitPicture.save(repository, outfit)
                                            "Saved to your gallery, in Pictures/Wardrobe"
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            errorText(e, "Couldn't save the picture. Try again.")
                                        }
                                        snackbar.showSnackbar(message)
                                    }
                                },
                                onDuplicate = { scope.launch { repository.duplicateOutfit(outfit) } },
                                onDelete = {
                                    scope.launch {
                                        val removed = repository.piecesOf(outfit.id)
                                        repository.deleteOutfit(outfit.id)
                                        val result = snackbar.showSnackbar("Outfit deleted", "Undo", duration = SnackbarDuration.Long)
                                        if (result == SnackbarResult.ActionPerformed) {
                                            repository.saveOutfit(outfit.copy(id = 0), removed)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        AddSheet(onDismiss = { adding = false }, picker = picker)
    }
    if (filtering) {
        if (tab == 0) {
            FilterSheet(filter.sheetCount, items.orEmpty().count { filter.matches(it, categories) }, "item",
                onClear = { colors = emptyList(); seasons = 0 }, onDismiss = { filtering = false }) {
                Group("Colour") {
                    ColorSwatches({ it in colors }, Role.Checkbox) { colors = if (it in colors) colors - it else colors + it }
                }
                Group("Season") { SeasonChips(seasons) { seasons = seasons xor it } }
            }
        } else {
            FilterSheet(outfitFilter.sheetCount, shownOutfits.size, "outfit",
                onClear = { outfitOccasions = 0; outfitSeasons = 0 }, onDismiss = { filtering = false }) {
                Group("Occasion") { OccasionChips(outfitOccasions) { outfitOccasions = outfitOccasions xor it } }
                Group("Season") { SeasonChips(outfitSeasons) { outfitSeasons = outfitSeasons xor it } }
            }
        }
    }
}

/** Names only what is really in the way: the search, the filters or both. */
internal fun nothingFits(what: String, query: String, filters: Int): String {
    val reasons = listOfNotNull(
        "this search".takeIf { query.isNotBlank() },
        when (filters) { 0 -> null; 1 -> "this filter"; else -> "these filters" },
    )
    return "No $what fit ${reasons.joinToString(" and ")}."
}

@Composable
private fun BackupReminder(onBackup: () -> Unit, onLater: () -> Unit) {
    AppCard(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Text("Time for a backup", style = MaterialTheme.typography.titleMedium)
            Text(
                "You've added things that exist only on this phone. Save a copy somewhere else.",
                Modifier.padding(top = 4.dp, end = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onLater) { Text("Later") }
                TextButton(onBackup) { Text("Back up") }
            }
        }
    }
}

@Composable
private fun SearchField(label: String, query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    // Only when search opens, not each time the screen comes back.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focused) { focus.requestFocus(); focused = true } }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        query, onChange,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
        singleLine = true,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    inUse: Int, matching: Int, noun: String, onClear: () -> Unit, onDismiss: () -> Unit, choices: @Composable () -> Unit,
) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClear, enabled = inUse > 0) { Text("Clear") }
            }
            choices()
            Button(onDismiss, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Show $matching $noun${if (matching == 1) "" else "s"}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(picker: PhotoPicker, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            listOf(
                Triple("Take a photo", R.drawable.ic_photo_camera, picker.camera),
                Triple("Choose from gallery", R.drawable.ic_photo_library, picker.gallery),
            ).forEach { (label, icon, action) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onDismiss(); action() }.heightIn(min = 56.dp).padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(icon), null)
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun GarmentTile(item: Item, onClick: () -> Unit) {
    val description = LocalCategories.current.describe(item)
    Mat(
        Modifier.aspectRatio(0.75f)
            .semantics { contentDescription = description }
            .clickable(onClickLabel = "Open", onClick = onClick),
        MaterialTheme.shapes.medium,
    ) {
        ItemImage(item, Modifier.fillMaxSize().sharedGarment(item.id))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutfitCard(
    outfit: Outfit, pieces: List<Piece>, items: Map<Long, Item>,
    onOpen: () -> Unit, onShare: () -> Unit, onSavePicture: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = "Options")) {
        OutfitPreview(pieces, items, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(outfit.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (outfit.labels.isNotEmpty()) {
                    Text(
                        outfit.labels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more_vert), "Options for ${outfit.name}") }
                DropdownMenu(menu, { menu = false }) {
                    listOfNotNull(
                        "Edit" to onOpen, "Share picture" to onShare,
                        ("Save picture" to onSavePicture).takeIf { OutfitPicture.canSave },
                        "Duplicate" to onDuplicate, "Delete" to onDelete,
                    ).forEach { (label, action) ->
                        DropdownMenuItem({ Text(label) }, { menu = false; action() })
                    }
                }
            }
        }
    }
}
