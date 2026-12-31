package app.homebanking.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.data.CategoryEntity

/** Cosa si sta modificando: una categoria esistente, oppure una nuova nella macroarea indicata. */
private data class CategoryEdit(val categoryId: String? = null, val parentId: String? = null)

/** Conserva la finestra aperta quando si ruota il telefono. */
private val categoryEditSaver = listSaver<CategoryEdit?, String?>(
    save = { edit -> if (edit == null) emptyList() else listOf(edit.categoryId, edit.parentId) },
    restore = { (categoryId, parentId) -> CategoryEdit(categoryId, parentId) },
)

@Composable
fun CategoriesScreen(
    tree: CategoryTree,
    version: String,
    onSave: (id: String?, name: String, parentId: String?, color: Int) -> Unit,
    onDelete: (String) -> Unit,
) {
    var edit by rememberSaveable(stateSaver = categoryEditSaver) { mutableStateOf<CategoryEdit?>(null) }

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                stringResource(R.string.categories),
                Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
            Button(onClick = { edit = CategoryEdit() }) { Text(stringResource(R.string.new_area)) }
        }
        items(tree.areas, key = { it.id }) { area ->
            // "Da classificare" serve all'app, quindi non si modifica.
            val editable = area.id != DefaultCategories.OTHER
            Panel {
                CategoryLine(
                    name = area.name,
                    onClick = { edit = CategoryEdit(area.id) }.takeIf { editable },
                ) { CategoryBadge(area.name, tree.displayColor(area.id)) }
                if (editable) {
                    Column {
                        tree.childrenOf(area.id).forEach { child ->
                            CategoryLine(child.name, onClick = { edit = CategoryEdit(child.id, area.id) }) {
                                Box(
                                    Modifier.padding(horizontal = 14.dp).size(12.dp)
                                        .background(tree.displayColor(child.id), CircleShape),
                                )
                            }
                        }
                        TextButton(onClick = { edit = CategoryEdit(parentId = area.id) }) {
                            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                            Text(stringResource(R.string.new_subcategory), Modifier.padding(start = 8.dp))
                        }
                    }
                } else {
                    Text(
                        stringResource(R.string.other_help),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item {
            Text(
                stringResource(R.string.version, version),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    edit?.let { current ->
        CategoryDialog(
            tree = tree,
            category = current.categoryId?.let(tree::find),
            initialParentId = current.parentId,
            onDismiss = { edit = null },
            onSave = { name, parentId, color ->
                onSave(current.categoryId, name, parentId, color)
                edit = null
            },
            onDelete = {
                current.categoryId?.let(onDelete)
                edit = null
            },
        )
    }
}

@Composable
private fun CategoryLine(name: String, onClick: (() -> Unit)?, leading: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (onClick != null) {
            Text(
                stringResource(R.string.edit),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Crea, rinomina, sposta o elimina una categoria. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    tree: CategoryTree,
    category: CategoryEntity?,
    initialParentId: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, parentId: String?, color: Int) -> Unit,
    onDelete: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    var parentId by rememberSaveable { mutableStateOf(initialParentId) }
    var color by rememberSaveable { mutableIntStateOf(category?.color ?: firstFreeColor(tree)) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val isArea = initialParentId == null
    val isTaken = tree.isNameTaken(name, parentId, category?.id)

    if (confirmingDelete && category != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.delete_category_title, category.name)) },
            text = {
                val destination = category.parentId?.let(tree::nameOf) ?: tree.nameOf(DefaultCategories.OTHER)
                Text(
                    stringResource(
                        if (isArea) R.string.delete_area_body else R.string.delete_subcategory_body,
                        destination,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        category != null -> R.string.edit_category
                        isArea -> R.string.new_area
                        else -> R.string.new_subcategory
                    },
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= MAX_NAME_LENGTH) name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    isError = isTaken,
                    supportingText = { if (isTaken) Text(stringResource(R.string.name_taken)) },
                )
                if (isArea) {
                    Text(stringResource(R.string.color), style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        categoryPalette.forEachIndexed { index, option ->
                            ColorOption(option, selected = index == color, onClick = { color = index })
                        }
                    }
                } else {
                    Text(stringResource(R.string.inside_area), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tree.areas.filter { it.id != DefaultCategories.OTHER }.forEach { area ->
                            FilterChip(
                                selected = area.id == parentId,
                                onClick = { parentId = area.id },
                                label = { Text(area.name) },
                            )
                        }
                    }
                }
                if (category != null) {
                    TextButton(onClick = { confirmingDelete = true }) {
                        Text(stringResource(R.string.delete_category), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, parentId, color) }, enabled = name.isNotBlank() && !isTaken) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ColorOption(option: CategoryColor, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = option.name }
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .padding(6.dp)
            .background(option.color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.background)
    }
}

/** Il colore meno usato, così le macroaree nuove si distinguono dalle altre. */
private fun firstFreeColor(tree: CategoryTree): Int =
    categoryPalette.indices.minBy { index -> tree.areas.count { it.color == index } }

private const val MAX_NAME_LENGTH = 30
