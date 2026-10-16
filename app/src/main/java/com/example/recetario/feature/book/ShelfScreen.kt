package com.example.recetario.feature.book

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.ui.Ornament
import com.example.recetario.ui.theme.LoraFamily
import com.example.recetario.ui.theme.spacing

private const val COVER_RATIO = 0.72f
private const val SPINE_FRACTION = 0.08f
private const val NEW_BOOK_ALPHA = 0.6f
private const val SPINE_SHADE = 0.25f
private val ShelfCellWidth = 260.dp
private val PlankHeight = 14.dp
private val SwatchSize = 48.dp
private val SwatchBorder = 3.dp
private val Wood = Color(0xFF7A5232)
private val WoodDark = Color(0xFF4E3320)

@Composable
fun ShelfScreen(onOpen: (Long) -> Unit, modifier: Modifier = Modifier, headerAction: @Composable () -> Unit = {}) {
    val viewModel = hiltViewModel<ShelfViewModel>()
    val cookbooks by viewModel.cookbooks.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val books = cookbooks
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.shelf_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            headerAction()
        }
        if (books == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(ShelfCellWidth),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(books, key = { it.id }) { book ->
                    ShelfCell {
                        BookCover(
                            book = book,
                            onOpen = { onOpen(book.id) },
                            onEdit = { editing = book.id },
                            onDelete = { deleting = book.id },
                        )
                    }
                }
                item(key = "new") {
                    ShelfCell { NewBook(onClick = { editing = NEW_BOOK }) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.height(MaterialTheme.spacing.xl)) }
            }
        }
    }
    editing?.let { id ->
        val book = books?.firstOrNull { it.id == id }
        CookbookDialog(
            book = book,
            onDismiss = { editing = null },
            onSave = { name, color ->
                viewModel.onSave(book?.id ?: 0L, name, color)
                editing = null
            },
        )
    }
    deleting?.let { id ->
        val book = books?.firstOrNull { it.id == id } ?: return@let
        val first = books.firstOrNull { it.id != id }
        DeleteCookbookDialog(
            book = book,
            remaining = first?.name,
            onDismiss = { deleting = null },
            onConfirm = {
                viewModel.onDelete(id)
                deleting = null
            },
        )
    }
}

private const val NEW_BOOK = 0L

@Composable
private fun ShelfCell(content: @Composable () -> Unit) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = MaterialTheme.spacing.lg, end = MaterialTheme.spacing.lg, top = MaterialTheme.spacing.lg),
        ) {
            content()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PlankHeight)
                .background(Brush.verticalGradient(listOf(Wood, WoodDark))),
        )
    }
}

@Composable
private fun BookCover(book: Cookbook, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val leather = book.color.leather()
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(topEnd = MaterialTheme.spacing.xs, bottomEnd = MaterialTheme.spacing.xs),
        color = leather,
        shadowElevation = MaterialTheme.spacing.xs,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(COVER_RATIO),
    ) {
        Row {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(SPINE_FRACTION)
                    .background(Color.Black.copy(alpha = SPINE_SHADE)),
            )
            Box(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(MaterialTheme.spacing.sm)
                        .border(BorderStroke(1.dp, CoverGold), RoundedCornerShape(MaterialTheme.spacing.xxs))
                        .padding(MaterialTheme.spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm, Alignment.CenterVertically),
                ) {
                    Ornament(tint = CoverGold, modifier = Modifier.width(ShelfCellWidth / 2))
                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LoraFamily),
                        color = CoverGold,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.book_recipe_count, book.recipeCount, book.recipeCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = CoverGold,
                    )
                }
                Box(Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.shelf_options, book.name),
                            tint = CoverGold,
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shelf_edit)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewBook(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(MaterialTheme.spacing.xs),
        color = Color.Transparent,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline.copy(alpha = NEW_BOOK_ALPHA)),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(COVER_RATIO),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm, Alignment.CenterVertically),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.shelf_new), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CookbookDialog(book: Cookbook?, onDismiss: () -> Unit, onSave: (String, CookbookColor) -> Unit) {
    var name by rememberSaveable { mutableStateOf(book?.name.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(book?.color ?: CookbookColor.Burgundy) }
    var showError by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (book == null) R.string.shelf_dialog_new_title else R.string.shelf_dialog_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(Cookbook.MAX_NAME_LENGTH)
                        showError = false
                    },
                    label = { Text(stringResource(R.string.shelf_name_label)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.shelf_name_error, Cookbook.MAX_NAME_LENGTH)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.shelf_color_label), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    CookbookColor.entries.forEach { option ->
                        val label = stringResource(option.labelRes)
                        Box(
                            modifier = Modifier
                                .size(SwatchSize)
                                .clip(CircleShape)
                                .background(option.leather())
                                .border(
                                    width = SwatchBorder,
                                    color = if (option == color) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .selectable(selected = option == color, role = Role.RadioButton) { color = option }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (option == color) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = CoverGold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (isValidName(name)) onSave(name, color) else showError = true }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun DeleteCookbookDialog(book: Cookbook, remaining: String?, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(stringResource(R.string.shelf_delete_title, book.name)) },
        text = {
            Text(
                if (remaining == null) {
                    stringResource(R.string.shelf_delete_last)
                } else {
                    stringResource(R.string.shelf_delete_body, remaining)
                },
            )
        },
        confirmButton = {
            if (remaining != null) {
                TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (remaining == null) R.string.action_understood else R.string.action_cancel))
            }
        },
    )
}

private val CookbookColor.labelRes: Int
    get() = when (this) {
        CookbookColor.Burgundy -> R.string.color_burgundy
        CookbookColor.Forest -> R.string.color_forest
        CookbookColor.Navy -> R.string.color_navy
        CookbookColor.Mustard -> R.string.color_mustard
        CookbookColor.Terracotta -> R.string.color_terracotta
        CookbookColor.Chocolate -> R.string.color_chocolate
    }
