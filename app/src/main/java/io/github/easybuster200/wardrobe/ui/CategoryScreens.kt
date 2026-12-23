package io.github.easybuster200.wardrobe.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.easybuster200.wardrobe.R
import io.github.easybuster200.wardrobe.data.Categories
import io.github.easybuster200.wardrobe.data.Category
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * One or two names to type, with Save and Cancel. [problem] says why the first name can't be used.
 * With [secondLabel] a second name is asked for too.
 */
@Composable
private fun NameFields(
    label: String, initial: String = "", secondLabel: String? = null, problem: (String) -> String?,
    onCancel: () -> Unit, onSave: (String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var second by rememberSaveable { mutableStateOf("") }
    // Nothing typed yet is not worth an error, only a disabled button.
    val wrong = problem(name)
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
            isError = wrong != null && name.isNotBlank(),
            supportingText = if (wrong != null && name.isNotBlank()) { { Text(wrong) } } else null,
        )
        if (secondLabel != null) {
            OutlinedTextField(second, { second = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(secondLabel) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onCancel) { Text("Cancel") }
            TextButton({ onSave(name, second) }, enabled = wrong == null && (secondLabel == null || second.isNotBlank())) {
                Text(if (initial.isEmpty()) "Add" else "Rename")
            }
        }
    }
}

/** What [CategoryChoice] is making. Anything but [NONE] means a name has been started but not added. */
const val NONE = 0
private const val NEW_MAIN = 1
private const val NEW_SUB = 2

/** Picks the category and sub-category of an item, or makes a new one on the spot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChoice(selected: Long?, onSelect: (Long) -> Unit, adding: Int, onAdding: (Int) -> Unit) {
    val categories = LocalCategories.current
    val repository = repository()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val main = categories.mainOf(selected)

    fun create(make: suspend () -> Long) {
        error = null
        scope.launch {
            try {
                onSelect(make())
                onAdding(NONE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorText(e, "Couldn't add that. Try again.")
            }
        }
    }

    @Composable
    fun newChip(label: String, what: Int) = AssistChip(
        onClick = { onAdding(what) }, label = { Text(label) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)) },
    )

    Text("Category", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.mains.forEach { CheckChip(it.name, main?.id == it.id) { if (main?.id != it.id) { onSelect(it.id); onAdding(NONE) } } }
        newChip("New category", NEW_MAIN)
    }
    if (adding == NEW_MAIN) {
        NameFields(
            "New category", secondLabel = "Its first sub-category", problem = { categories.problemWith(it, null) },
            onCancel = { onAdding(NONE) }, onSave = { name, sub -> create { repository.addCategory(name, sub) } },
        )
    }
    if (main != null) {
        Text("Sub-category", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.subsOf(main.id).forEach { CheckChip(it.name, selected == it.id) { onSelect(it.id) } }
            newChip("New sub-category", NEW_SUB)
        }
        if (adding == NEW_SUB) {
            NameFields(
                "New sub-category of ${main.name}", problem = { categories.problemWith(it, main.id) },
                onCancel = { onAdding(NONE) }, onSave = { name, _ -> create { repository.addSubcategory(name, main.id) } },
            )
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

/** Lists the categories, or the sub-categories of [parentId], to add, rename, reorder and delete. */
@Composable
fun CategoriesScreen(parentId: Long?, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val categories = LocalCategories.current
    val repository = repository()
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState(initial = null)
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val shown = categories.under(parentId)
    fun clothesIn(category: Category) = items.orEmpty().count {
        it.categoryId == category.id || categories.mainOf(it.categoryId)?.id == category.id
    }

    fun change(done: () -> Unit = {}, work: suspend () -> Unit) {
        error = null
        scope.launch {
            try {
                work()
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorText(e, "Couldn't change that. Try again.")
            }
        }
    }

    Screen(if (parentId == null) "Categories" else categories[parentId]?.name.orEmpty(), onBack) { modifier ->
        Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                if (parentId == null) "Tap a category to change its sub-categories." else "Sub-categories",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
            shown.forEachIndexed { index, category ->
                key(category.id) {
                    if (renaming == category.id) {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            NameFields(
                                "Name", category.name, problem = { categories.problemWith(it, parentId, except = category.id) },
                                onCancel = { renaming = null },
                                onSave = { name, _ -> change({ renaming = null }) { repository.renameCategory(category, name) } },
                            )
                        }
                    } else {
                        CategoryRow(
                            category.name,
                            listOfNotNull(
                                if (parentId == null) countOf(categories.subsOf(category.id).size, "sub-category", "sub-categories") else null,
                                countOf(clothesIn(category), "item", "items"),
                            ).joinToString(", "),
                            onOpen = if (parentId == null) { { onOpen(category.id) } } else null,
                            actions = listOfNotNull(
                                "Rename" to { renaming = category.id; adding = false },
                                if (index > 0) "Move up" to { change { repository.moveCategory(category, -1) } } else null,
                                if (index < shown.lastIndex) "Move down" to { change { repository.moveCategory(category, 1) } } else null,
                                "Delete" to { deleting = category.id },
                            ),
                        )
                    }
                }
            }
            Box(Modifier.padding(16.dp)) {
                if (!adding) {
                    OutlinedButton({ adding = true; renaming = null }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (parentId == null) "New category" else "New sub-category")
                    }
                } else {
                    NameFields(
                        if (parentId == null) "New category" else "New sub-category",
                        secondLabel = if (parentId == null) "Its first sub-category" else null,
                        problem = { categories.problemWith(it, parentId) }, onCancel = { adding = false },
                        onSave = { name, sub ->
                            change({ adding = false }) {
                                if (parentId == null) repository.addCategory(name, sub) else repository.addSubcategory(name, parentId)
                            }
                        },
                    )
                }
            }
        }
    }

    val going = categories[deleting]
    // Wait for the clothes to be counted, so none are overlooked.
    if (going != null && items != null) {
        if (shown.size == 1) {
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("${going.name} has to stay") },
                text = { Text(if (parentId == null) "You need at least one category." else "A category needs at least one sub-category. Add another one first.") },
                confirmButton = { TextButton({ deleting = null }) { Text("OK") } },
            )
        } else {
            DeleteDialog(going, clothesIn(going), categories, onDismiss = { deleting = null }) { moveTo ->
                deleting = null
                change { repository.deleteCategory(going, moveTo) }
            }
        }
    }
}

private fun countOf(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

@Composable
private fun CategoryRow(name: String, detail: String, onOpen: (() -> Unit)?, actions: List<Pair<String, () -> Unit>>) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more_vert), "Options for $name") }
            DropdownMenu(menu, { menu = false }) {
                actions.forEach { (label, action) -> DropdownMenuItem({ Text(label) }, { menu = false; action() }) }
            }
        }
    }
}

/** Confirms deleting, and asks where the clothes should go if there are any. */
@Composable
private fun DeleteDialog(category: Category, clothes: Int, categories: Categories, onDismiss: () -> Unit, onDelete: (Long?) -> Unit) {
    var moveTo by rememberSaveable { mutableStateOf<Long?>(null) }
    val subs = categories.subsOf(category.id).size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${category.name}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                if (subs > 0) Text("Its ${countOf(subs, "sub-category", "sub-categories")} will be deleted too.", Modifier.padding(bottom = 8.dp))
                if (clothes == 0) {
                    Text("There are no clothes in it.")
                } else {
                    Text("Where should its ${countOf(clothes, "item", "items")} go?")
                    categories.mains.filter { it.id != category.id }.forEach { main ->
                        val targets = categories.subsOf(main.id).filter { it.id != category.id }
                        if (targets.isNotEmpty()) Text(main.name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                        targets.forEach { target ->
                            Row(
                                Modifier.fillMaxWidth().selectable(moveTo == target.id, role = Role.RadioButton) { moveTo = target.id }.heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(moveTo == target.id, null)
                                Text(target.name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val ready = clothes == 0 || moveTo != null
            TextButton({ onDelete(moveTo) }, enabled = ready) {
                Text(if (clothes == 0) "Delete" else "Move and delete", color = if (ready) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
