package com.example.recetario.feature.list

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recetario.R
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.RecipeImage
import com.example.recetario.core.ui.RedRule
import com.example.recetario.core.ui.RuledLine
import com.example.recetario.core.ui.SHORT_ANIMATION_MS
import com.example.recetario.core.ui.cardStock
import com.example.recetario.core.ui.containerColor
import com.example.recetario.core.ui.formatMinutes
import com.example.recetario.core.ui.labelRes
import com.example.recetario.core.ui.onContainerColor
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.persistentListOf

private const val CARD_IMAGE_RATIO = 4f / 3f
private const val RECIPE_CONTENT_TYPE = "recipe"
private const val KEEP_AT_TOP_ITEMS = 4
private val MinCardWidth = 200.dp
private val CardElevation = 2.dp
private val SelectedBorderWidth = 2.dp
private val PhotoShape = RoundedCornerShape(14.dp)
private val TabShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
private val TabRise = 6.dp
private val TabElevation = 3.dp
private val BoxEdgeThickness = 1.dp
private val FabClearance = 72.dp
private val RecipeGridCells: GridCells = ClampedGridCells(MinCardWidth, 2..4)

private class ClampedGridCells(private val minCellWidth: Dp, private val columns: IntRange) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = ((availableSize + spacing) / (minCellWidth.roundToPx() + spacing)).coerceIn(columns)
        val usable = availableSize - spacing * (count - 1)
        return List(count) { index -> usable / count + if (index < usable % count) 1 else 0 }
    }
}

@get:StringRes
val SourceType.filterLabelRes: Int
    get() = when (this) {
        SourceType.Manual -> R.string.source_manual
        SourceType.Digitized -> R.string.source_digitized
    }

@get:StringRes
private val RecipeSort.labelRes: Int
    get() = when (this) {
        RecipeSort.Recent -> R.string.sort_recent
        RecipeSort.Name -> R.string.sort_name
        RecipeSort.TotalTime -> R.string.sort_time
    }

@Composable
fun RecipeListPane(
    state: RecipeListUiState,
    selectedRecipeId: Long?,
    onQueryChange: (String) -> Unit,
    onCategorySelected: (RecipeCategory?) -> Unit,
    onSourceTypeSelected: (SourceType) -> Unit,
    onFavoritesOnlyToggled: () -> Unit,
    onSortSelected: (RecipeSort) -> Unit,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    onRecipeClick: (Long) -> Unit,
    onFavoriteToggled: (RecipeCard) -> Unit,
    modifier: Modifier = Modifier,
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    onNewRecipe: (() -> Unit)? = null,
    onScan: (() -> Unit)? = null,
    headerAction: @Composable () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(
                    start = MaterialTheme.spacing.md,
                    end = MaterialTheme.spacing.xs,
                    top = MaterialTheme.spacing.sm,
                    bottom = MaterialTheme.spacing.xs,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    focusRequester = searchFocusRequester,
                    modifier = Modifier.weight(1f),
                )
                headerAction()
            }
            FilterChips(
                state = state,
                onSourceTypeSelected = onSourceTypeSelected,
                onFavoritesOnlyToggled = onFavoritesOnlyToggled,
                onSortSelected = onSortSelected,
            )
            CategoryTabs(
                selected = state.filter.category,
                onSelect = onCategorySelected,
                modifier = Modifier.padding(top = MaterialTheme.spacing.sm),
            )
            when (val content = state.content) {
                RecipeListContent.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                RecipeListContent.Empty -> CenteredMessage {
                    EmptyState(
                        illustration = if (state.favoritesTab) R.drawable.illustration_dessert else R.drawable.illustration_lunch,
                        message = stringResource(
                            if (state.favoritesTab) R.string.empty_favorites_message else R.string.empty_recipes_message,
                        ),
                        actionLabel = if (onNewRecipe == null) null else stringResource(R.string.empty_recipes_write_action),
                        actionIcon = R.drawable.ic_edit_note,
                        onAction = { onNewRecipe?.invoke() },
                    )
                }
                RecipeListContent.NoResults -> CenteredMessage {
                    EmptyState(
                        illustration = R.drawable.illustration_other,
                        message = if (state.query.isBlank()) {
                            stringResource(R.string.no_results_message)
                        } else {
                            stringResource(R.string.no_results_query_message, state.query.trim())
                        },
                        actionLabel = stringResource(R.string.no_results_action),
                        actionIcon = R.drawable.ic_filter_list,
                        onAction = onClearFilters,
                    )
                }
                RecipeListContent.Error -> CenteredMessage {
                    EmptyState(
                        illustration = R.drawable.illustration_other,
                        message = stringResource(R.string.list_error_message),
                        actionLabel = stringResource(R.string.action_retry),
                        actionIcon = R.drawable.ic_sync,
                        onAction = onRetry,
                    )
                }
                is RecipeListContent.Recipes -> RecipeGrid(
                    recipes = content,
                    selectedRecipeId = selectedRecipeId,
                    onRecipeClick = onRecipeClick,
                    onFavoriteToggled = onFavoriteToggled,
                    bottomPadding = if (onNewRecipe == null) 0.dp else FabClearance,
                )
            }
        }
        if (onNewRecipe != null) {
            NewRecipeButton(
                onWrite = onNewRecipe,
                onScan = onScan,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(MaterialTheme.spacing.md),
            )
        }
    }
}

@Composable
private fun NewRecipeButton(onWrite: () -> Unit, onScan: (() -> Unit)?, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        ExtendedFloatingActionButton(
            onClick = { if (onScan == null) onWrite() else expanded = true },
            icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
            text = { Text(stringResource(R.string.action_new_recipe)) },
            shape = CircleShape,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_write)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_edit_note), contentDescription = null) },
                onClick = {
                    expanded = false
                    onWrite()
                },
            )
            if (onScan != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_scan)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null) },
                    onClick = {
                        expanded = false
                        onScan()
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
    )
}

@Composable
private fun FilterChips(
    state: RecipeListUiState,
    onSourceTypeSelected: (SourceType) -> Unit,
    onFavoritesOnlyToggled: () -> Unit,
    onSortSelected: (RecipeSort) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = MaterialTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SortChip(sort = state.sort, onSortSelected = onSortSelected)
        if (!state.favoritesTab) {
            FilterChip(
                selected = state.filter.favoritesOnly,
                onClick = onFavoritesOnlyToggled,
                label = { Text(stringResource(R.string.filter_favorites)) },
                leadingIcon = {
                    Icon(
                        painterResource(
                            if (state.filter.favoritesOnly) R.drawable.ic_favorite_filled else R.drawable.ic_favorite,
                        ),
                        contentDescription = null,
                    )
                },
            )
        }
        SourceType.entries.forEach { sourceType ->
            FilterChip(
                selected = state.filter.sourceType == sourceType,
                onClick = { onSourceTypeSelected(sourceType) },
                label = { Text(stringResource(sourceType.filterLabelRes)) },
            )
        }
    }
}

@Composable
private fun SortChip(sort: RecipeSort, onSortSelected: (RecipeSort) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val changeSortLabel = stringResource(R.string.sort_change)
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(stringResource(sort.labelRes)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_sort), contentDescription = null) },
            trailingIcon = { Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null) },
            modifier = Modifier.semantics { onClick(label = changeSortLabel, action = null) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RecipeSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes)) },
                    onClick = {
                        expanded = false
                        onSortSelected(option)
                    },
                    leadingIcon = {
                        if (option == sort) Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                    },
                )
            }
        }
    }
}

@Composable
private fun RecipeGrid(
    recipes: RecipeListContent.Recipes,
    selectedRecipeId: Long?,
    onRecipeClick: (Long) -> Unit,
    onFavoriteToggled: (RecipeCard) -> Unit,
    bottomPadding: Dp,
) {
    val gridState = rememberLazyGridState()
    val firstRecipeId = recipes.cards.first().id
    var shownFirstRecipeId by rememberSaveable { mutableLongStateOf(firstRecipeId) }
    LaunchedEffect(firstRecipeId) {
        if (firstRecipeId != shownFirstRecipeId && gridState.firstVisibleItemIndex < KEEP_AT_TOP_ITEMS) {
            gridState.scrollToItem(0)
        }
        shownFirstRecipeId = firstRecipeId
    }
    LazyVerticalGrid(
        columns = RecipeGridCells,
        state = gridState,
        contentPadding = PaddingValues(
            start = MaterialTheme.spacing.md,
            end = MaterialTheme.spacing.md,
            top = MaterialTheme.spacing.md,
            bottom = MaterialTheme.spacing.md + bottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(recipes.cards, key = { it.id }, contentType = { RECIPE_CONTENT_TYPE }) { card ->
            RecipeCardItem(
                card = card,
                selected = card.id == selectedRecipeId,
                onClick = { onRecipeClick(card.id) },
                onFavoriteToggled = { onFavoriteToggled(card) },
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(SHORT_ANIMATION_MS),
                    placementSpec = tween(SHORT_ANIMATION_MS),
                    fadeOutSpec = tween(SHORT_ANIMATION_MS),
                ),
            )
        }
    }
}

@Composable
fun CategoryTabs(selected: RecipeCategory?, onSelect: (RecipeCategory?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MaterialTheme.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs),
            verticalAlignment = Alignment.Bottom,
        ) {
            CategoryTab(
                label = stringResource(R.string.filter_all),
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                content = MaterialTheme.colorScheme.onSurface,
                selected = selected == null,
                onClick = { onSelect(null) },
            )
            RecipeCategory.entries.forEach { category ->
                CategoryTab(
                    label = stringResource(category.labelRes),
                    container = category.containerColor,
                    content = category.onContainerColor,
                    selected = selected == category,
                    onClick = { onSelect(category) },
                )
            }
        }
        HorizontalDivider(thickness = BoxEdgeThickness, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun CategoryTab(label: String, container: Color, content: Color, selected: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = TabShape,
        color = container,
        contentColor = content,
        shadowElevation = if (selected) TabElevation else 0.dp,
        modifier = Modifier.semantics { role = Role.Tab },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else null,
            modifier = Modifier
                .padding(bottom = if (selected) TabRise else 0.dp)
                .heightIn(min = MaterialTheme.spacing.xxl)
                .padding(horizontal = MaterialTheme.spacing.md)
                .wrapContentHeight(),
        )
    }
}

@Composable
fun RecipeCardItem(
    card: RecipeCard,
    selected: Boolean,
    onClick: () -> Unit,
    onFavoriteToggled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.cardStock),
        elevation = CardDefaults.cardElevation(defaultElevation = CardElevation),
        border = if (selected) BorderStroke(SelectedBorderWidth, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Box(
            modifier = Modifier.padding(
                start = MaterialTheme.spacing.xs,
                end = MaterialTheme.spacing.xs,
                top = MaterialTheme.spacing.xs,
            ),
        ) {
            RecipeImage(
                image = card.image,
                category = card.category,
                recipeId = card.id,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CARD_IMAGE_RATIO)
                    .clip(PhotoShape),
            )
            FavoriteToggle(
                favorite = card.favorite,
                onToggle = onFavoriteToggled,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(MaterialTheme.spacing.xxs),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        ) {
            Text(
                text = card.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            RedRule()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs),
            ) {
                card.totalMinutes?.let { Metadata(R.drawable.ic_schedule, formatMinutes(resources, it)) }
                card.servings?.let {
                    Metadata(R.drawable.ic_restaurant, pluralStringResource(R.plurals.servings_count, it, it))
                }
                Metadata(R.drawable.ic_menu_book, stringResource(card.category.labelRes))
            }
            RuledLine()
        }
    }
}

@Composable
fun FavoriteToggle(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(
        checked = favorite,
        onCheckedChange = { onToggle() },
        colors = IconButtonDefaults.iconToggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.primary,
            checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            checkedContentColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(if (favorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite),
            contentDescription = stringResource(R.string.favorite_label),
        )
    }
}

@Composable
fun Metadata(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CenteredMessage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .heightIn(min = maxHeight),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

private val previewCards = persistentListOf(
    RecipeCard(1, "Pastel de elote de la abuela Rosa", RecipeCategory.Dessert, 70, 8, null, true),
    RecipeCard(2, "Chilaquiles verdes", RecipeCategory.Breakfast, 35, 4, null, false),
    RecipeCard(3, "Sopa de fideo", RecipeCategory.Lunch, 30, 6, null, false),
    RecipeCard(4, "Agua de jamaica", RecipeCategory.Drink, 15, 8, null, true),
)

@RecetarioPreviews
@Composable
private fun RecipeListPanePreview() {
    RecetarioTheme {
        PaperSurface {
            RecipeListPane(
                state = RecipeListUiState(
                    query = "elote",
                    content = RecipeListContent.Recipes(previewCards),
                ),
                selectedRecipeId = 1,
                onQueryChange = {},
                onCategorySelected = {},
                onSourceTypeSelected = {},
                onFavoritesOnlyToggled = {},
                onSortSelected = {},
                onClearFilters = {},
                onRetry = {},
                onRecipeClick = {},
                onFavoriteToggled = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun RecipeListPaneEmptyPreview() {
    RecetarioTheme {
        PaperSurface {
            RecipeListPane(
                state = RecipeListUiState(favoritesTab = true, content = RecipeListContent.Empty),
                selectedRecipeId = null,
                onQueryChange = {},
                onCategorySelected = {},
                onSourceTypeSelected = {},
                onFavoritesOnlyToggled = {},
                onSortSelected = {},
                onClearFilters = {},
                onRetry = {},
                onRecipeClick = {},
                onFavoriteToggled = {},
            )
        }
    }
}
