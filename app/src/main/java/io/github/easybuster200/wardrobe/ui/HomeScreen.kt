package io.github.easybuster200.wardrobe.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.Category
import io.github.easybuster200.wardrobe.data.GarmentColor
import io.github.easybuster200.wardrobe.data.Item
import io.github.easybuster200.wardrobe.data.Outfit
import io.github.easybuster200.wardrobe.data.Piece
import io.github.easybuster200.wardrobe.data.Season
import io.github.easybuster200.wardrobe.data.WardrobeFilter
import io.github.easybuster200.wardrobe.data.seasonsOf
import io.github.easybuster200.wardrobe.data.toMask
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onAdd: (List<Uri>) -> Unit, onItem: (Long) -> Unit, onOutfit: (Long) -> Unit, onSettings: () -> Unit) {
    val repository = repository()
    // Null until the database has answered, so the empty state doesn't flash.
    val items by repository.items.collectAsState(initial = null)
    val outfits by repository.outfits.collectAsState(initial = null)
    val pieces by repository.pieces.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var colors by rememberSaveable { mutableStateOf(emptyList<GarmentColor>()) }
    var seasons by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val filter = remember(category, colors, seasons, query) {
        WardrobeFilter(category, colors.toSet(), seasonsOf(seasons), query)
    }
    val stopSearching = { searching = false; query = "" }
    BackHandler(enabled = searching && tab == 0, onBack = stopSearching)
    var adding by rememberSaveable { mutableStateOf(false) }
    val picker = rememberPhotoPicker(several = true, onPicked = onAdd)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val expanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == 0) "Wardrobe" else "Outfits", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (tab == 0 && !items.isNullOrEmpty()) {
                        IconButton({ if (searching) stopSearching() else searching = true }) {
                            Icon(painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search), if (searching) "Close search" else "Search")
                        }
                        IconButton({ filtering = true }) {
                            BadgedBox({ if (filter.sheetCount > 0) Badge { Text("${filter.sheetCount}") } }) {
                                Icon(
                                    painterResource(R.drawable.ic_tune),
                                    if (filter.sheetCount > 0) "Filter, ${filter.sheetCount} in use" else "Filter",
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
                        "Take a photo" to picker.camera, "Choose from gallery" to picker.gallery)
                } else {
                    if (searching) SearchField(query) { query = it }
                    CategoryFilter(category) { category = it }
                    val shown = remember(all, filter) { all.filter(filter::matches) }
                    if (shown.isEmpty() && filter.isNarrowed) {
                        EmptyState("Nothing matches", "No clothes fit this search and these filters.",
                            "Show all clothes" to { category = null; colors = emptyList(); seasons = 0; stopSearching() })
                    } else if (shown.isEmpty()) {
                        EmptyState("No ${category?.label?.lowercase()} yet", "Clothes you add to this category show up here.",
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
                    val byId = all.associateBy { it.id }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(saved, key = { it.id }) { outfit ->
                            val own = pieces.filter { it.outfitId == outfit.id }
                            OutfitCard(
                                outfit, own, byId,
                                onOpen = { onOutfit(outfit.id) },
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
        FilterSheet(
            filter, items.orEmpty().count(filter::matches),
            onColor = { colors = if (it in colors) colors - it else colors + it },
            onSeason = { seasons = seasons xor setOf(it).toMask() },
            onClear = { colors = emptyList(); seasons = 0 },
            onDismiss = { filtering = false },
        )
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    // Only when search opens, not each time the screen comes back.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focused) { focus.requestFocus(); focused = true } }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        query, onChange,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
        singleLine = true,
        label = { Text("Search your clothes") },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    filter: WardrobeFilter, matching: Int,
    onColor: (GarmentColor) -> Unit, onSeason: (Season) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClear, enabled = filter.sheetCount > 0) { Text("Clear") }
            }
            Text("Colour", style = MaterialTheme.typography.titleSmall)
            ColorSwatches({ it in filter.colors }, Role.Checkbox, onColor)
            Text("Season", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Season.entries.forEach { CheckChip(it.label, it in filter.seasons) { onSeason(it) } }
            }
            Button(onDismiss, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (matching == 1) "Show 1 item" else "Show $matching items")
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
    Mat(
        Modifier.aspectRatio(0.75f)
            .semantics { contentDescription = item.description }
            .clickable(onClickLabel = "Open", onClick = onClick)
    ) {
        ItemImage(item, Modifier.fillMaxSize().sharedGarment(item.id))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutfitCard(
    outfit: Outfit, pieces: List<Piece>, items: Map<Long, Item>,
    onOpen: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = "Options")) {
        OutfitPreview(pieces, items, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(outfit.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more_vert), "Options for ${outfit.name}") }
                DropdownMenu(menu, { menu = false }) {
                    listOf("Edit" to onOpen, "Duplicate" to onDuplicate, "Delete" to onDelete).forEach { (label, action) ->
                        DropdownMenuItem({ Text(label) }, { menu = false; action() })
                    }
                }
            }
        }
    }
}
