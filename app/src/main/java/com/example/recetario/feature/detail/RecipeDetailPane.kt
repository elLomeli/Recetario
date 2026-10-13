package com.example.recetario.feature.detail

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.recetario.R
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.RecipeImage
import com.example.recetario.core.ui.formatMinutes
import com.example.recetario.core.ui.labelRes
import com.example.recetario.feature.list.CenteredMessage
import com.example.recetario.feature.list.FavoriteToggle
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.persistentListOf

private const val HEADER_IMAGE_RATIO = 16f / 9f
private const val HEADER_MAX_HEIGHT_FRACTION = 0.4f
private const val SCAN_THUMBNAIL_RATIO = 3f / 4f
private const val STEPS_WEIGHT = 1.4f
private val TwoColumnMinWidth = 600.dp
private val ScanThumbnailHeight = 160.dp

@Composable
fun RecipeDetailPane(
    state: RecipeDetailUiState,
    showBack: Boolean,
    onBack: () -> Unit,
    onIncreaseServings: () -> Unit,
    onDecreaseServings: () -> Unit,
    onIngredientToggled: (Int) -> Unit,
    onFavoriteToggled: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    onCook: (RecipeDetail) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        RecipeDetailUiState.NoSelection -> CenteredMessage(modifier) {
            EmptyState(illustration = R.drawable.illustration_dinner, message = stringResource(R.string.detail_placeholder))
        }
        RecipeDetailUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        RecipeDetailUiState.NotFound -> CenteredMessage(modifier) {
            EmptyState(
                illustration = R.drawable.illustration_other,
                message = stringResource(R.string.detail_not_found),
                actionLabel = if (showBack) stringResource(R.string.action_back) else null,
                actionIcon = R.drawable.ic_arrow_back,
                onAction = onBack,
            )
        }
        is RecipeDetailUiState.Content -> RecipeDetailContent(
            recipe = state.recipe,
            showBack = showBack,
            onBack = onBack,
            onIncreaseServings = onIncreaseServings,
            onDecreaseServings = onDecreaseServings,
            onIngredientToggled = onIngredientToggled,
            onFavoriteToggled = onFavoriteToggled,
            onDeleteConfirmed = onDeleteConfirmed,
            onCook = onCook,
            modifier = modifier,
        )
    }
}

@Composable
private fun RecipeDetailContent(
    recipe: RecipeDetail,
    showBack: Boolean,
    onBack: () -> Unit,
    onIncreaseServings: () -> Unit,
    onDecreaseServings: () -> Unit,
    onIngredientToggled: (Int) -> Unit,
    onFavoriteToggled: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    onCook: (RecipeDetail) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var openScanPage by rememberSaveable(recipe.id) { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val resources = LocalResources.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= TwoColumnMinWidth
        val headerHeight = minOf(maxWidth / HEADER_IMAGE_RATIO, maxHeight * HEADER_MAX_HEIGHT_FRACTION)
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Box {
                RecipeImage(
                    image = recipe.image,
                    category = recipe.category,
                    recipeId = recipe.id,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight),
                )
                if (showBack) {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(MaterialTheme.spacing.xs),
                    ) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                }
                FavoriteToggle(
                    favorite = recipe.favorite,
                    onToggle = onFavoriteToggled,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(MaterialTheme.spacing.xs),
                )
            }
            Column(
                modifier = Modifier.padding(MaterialTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                Summary(recipe = recipe)
                Actions(
                    onCook = { onCook(recipe) },
                    onShare = { shareRecipe(context, resources, recipe) },
                    onDelete = { confirmingDelete = true },
                )
                if (recipe.servings != null) {
                    ServingsSelector(
                        servings = recipe.servings,
                        scaled = recipe.servings != recipe.originalServings,
                        onIncrease = onIncreaseServings,
                        onDecrease = onDecreaseServings,
                    )
                }
                if (twoColumns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg)) {
                        Ingredients(recipe, onIngredientToggled, Modifier.weight(1f))
                        Steps(recipe, Modifier.weight(STEPS_WEIGHT))
                    }
                } else {
                    Ingredients(recipe, onIngredientToggled)
                    Steps(recipe)
                }
                if (recipe.notes.isNotBlank()) {
                    Section(R.string.detail_notes) {
                        Text(recipe.notes, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (recipe.origin.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.detail_origin, recipe.origin),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (recipe.scanPages.isNotEmpty()) {
                    ScanThumbnails(recipe = recipe, onOpen = { openScanPage = it })
                }
            }
        }
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
            title = { Text(stringResource(R.string.delete_title, recipe.name)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        onDeleteConfirmed()
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    openScanPage?.let { page ->
        ScanViewer(pages = recipe.scanPages, initialPage = page, onDismiss = { openScanPage = null })
    }
}

@Composable
private fun Summary(recipe: RecipeDetail) {
    val resources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        Text(
            text = recipe.name,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        ) {
            recipe.totalMinutes?.let { InfoChip(R.drawable.ic_schedule, formatMinutes(resources, it)) }
            recipe.originalServings?.let {
                InfoChip(R.drawable.ic_restaurant, pluralStringResource(R.plurals.servings_count, it, it))
            }
            InfoChip(R.drawable.ic_menu_book, stringResource(recipe.category.labelRes))
            if (recipe.sourceType == SourceType.Digitized) {
                InfoChip(R.drawable.ic_document_scanner, stringResource(R.string.detail_digitized))
            }
        }
        val times = listOfNotNull(
            recipe.prepMinutes?.let { stringResource(R.string.detail_prep_time, formatMinutes(resources, it)) },
            recipe.cookMinutes?.let { stringResource(R.string.detail_cook_time, formatMinutes(resources, it)) },
        )
        if (times.isNotEmpty()) {
            Text(
                text = times.joinToString(TIME_SEPARATOR),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val TIME_SEPARATOR = " · "

@Composable
private fun InfoChip(@DrawableRes icon: Int, text: String) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Actions(onCook: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        Button(onClick = onCook) { IconAndText(R.drawable.ic_skillet, R.string.action_cook) }
        OutlinedButton(onClick = onShare) { IconAndText(R.drawable.ic_share, R.string.action_share) }
        OutlinedButton(onClick = onDelete) { IconAndText(R.drawable.ic_delete, R.string.action_delete) }
    }
}

@Composable
private fun IconAndText(@DrawableRes icon: Int, @StringRes text: Int) {
    Icon(painterResource(icon), contentDescription = null)
    Spacer(Modifier.width(MaterialTheme.spacing.xs))
    Text(stringResource(text))
}

@Composable
private fun ServingsSelector(servings: Int, scaled: Boolean, onIncrease: () -> Unit, onDecrease: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Text(stringResource(R.string.detail_servings), style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onClick = onDecrease, enabled = servings > RecipeValidator.servingsRange.first) {
                Icon(painterResource(R.drawable.ic_remove), contentDescription = stringResource(R.string.detail_servings_decrease))
            }
            Text(
                text = servings.toString(),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = MaterialTheme.spacing.xl)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            FilledTonalIconButton(onClick = onIncrease, enabled = servings < RecipeValidator.servingsRange.last) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.detail_servings_increase))
            }
        }
        if (scaled) {
            Text(
                text = pluralStringResource(R.plurals.detail_servings_scaled, servings, servings),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(@StringRes title: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun Ingredients(recipe: RecipeDetail, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (recipe.ingredients.isEmpty()) return
    Section(R.string.detail_ingredients, modifier) {
        Column {
            recipe.ingredients.forEachIndexed { index, line ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MaterialTheme.spacing.xxl)
                        .clip(MaterialTheme.shapes.medium)
                        .toggleable(value = line.checked, role = Role.Checkbox, onValueChange = { onToggle(index) })
                        .padding(horizontal = MaterialTheme.spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                ) {
                    Checkbox(checked = line.checked, onCheckedChange = null)
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (line.checked) TextDecoration.LineThrough else null,
                        color = if (line.checked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Steps(recipe: RecipeDetail, modifier: Modifier = Modifier) {
    if (recipe.steps.isEmpty()) return
    Section(R.string.detail_steps, modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
            recipe.steps.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = MaterialTheme.spacing.xl, minHeight = MaterialTheme.spacing.xl)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ScanThumbnails(recipe: RecipeDetail, onOpen: (Int) -> Unit) {
    Section(R.string.detail_scan) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            recipe.scanPages.forEachIndexed { index, page ->
                AsyncImage(
                    model = page,
                    contentDescription = stringResource(R.string.detail_scan_page, index + 1, recipe.scanPages.size),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .height(ScanThumbnailHeight)
                        .aspectRatio(SCAN_THUMBNAIL_RATIO)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onOpen(index) },
                )
            }
        }
    }
}

private fun shareRecipe(context: Context, resources: Resources, recipe: RecipeDetail) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, recipe.name)
        putExtra(Intent.EXTRA_TEXT, shareText(resources, recipe))
    }
    context.startActivity(Intent.createChooser(send, resources.getString(R.string.share_chooser)))
}

private fun shareText(resources: Resources, recipe: RecipeDetail): String = buildString {
    appendLine(recipe.name)
    recipe.servings?.let { appendLine(resources.getString(R.string.share_servings, it)) }
    val times = listOfNotNull(
        recipe.prepMinutes?.let { resources.getString(R.string.detail_prep_time, formatMinutes(resources, it)) },
        recipe.cookMinutes?.let { resources.getString(R.string.detail_cook_time, formatMinutes(resources, it)) },
    )
    if (times.isNotEmpty()) appendLine(times.joinToString(TIME_SEPARATOR))
    if (recipe.ingredients.isNotEmpty()) {
        appendLine()
        appendLine(resources.getString(R.string.detail_ingredients))
        recipe.ingredients.forEach { appendLine("• ${it.text}") }
    }
    if (recipe.steps.isNotEmpty()) {
        appendLine()
        appendLine(resources.getString(R.string.detail_steps))
        recipe.steps.forEachIndexed { index, step -> appendLine("${index + 1}. $step") }
    }
    if (recipe.notes.isNotBlank()) {
        appendLine()
        appendLine(resources.getString(R.string.detail_notes))
        appendLine(recipe.notes)
    }
    if (recipe.origin.isNotBlank()) {
        appendLine()
        appendLine(resources.getString(R.string.detail_origin, recipe.origin))
    }
}.trimEnd()

private val previewRecipe = RecipeDetail(
    id = 1,
    name = "Pastel de elote de la abuela Rosa",
    category = RecipeCategory.Dessert,
    sourceType = SourceType.Digitized,
    favorite = true,
    image = null,
    prepMinutes = 20,
    cookMinutes = 50,
    originalServings = 8,
    servings = 12,
    ingredients = persistentListOf(
        IngredientLine("8 elotes desgranados", false),
        IngredientLine("1 1/2 latas de leche condensada", true),
        IngredientLine("3/4 taza de aceite", false),
        IngredientLine("una pizca de sal", false),
    ),
    steps = persistentListOf(
        "Licuar los elotes con la leche y el aceite.",
        "Agregar los huevos, el polvo para hornear y la sal.",
        "Vaciar en un molde engrasado y hornear a 180 °C por 50 minutos.",
    ),
    notes = "Queda más rico con elote tierno.",
    origin = "la abuela Rosa",
    scanPages = persistentListOf(),
)

@RecetarioPreviews
@Composable
private fun RecipeDetailPanePreview() {
    RecetarioTheme {
        Surface {
            RecipeDetailPane(
                state = RecipeDetailUiState.Content(previewRecipe),
                showBack = true,
                onBack = {},
                onIncreaseServings = {},
                onDecreaseServings = {},
                onIngredientToggled = {},
                onFavoriteToggled = {},
                onDeleteConfirmed = {},
                onCook = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun RecipeDetailPlaceholderPreview() {
    RecetarioTheme {
        Surface {
            RecipeDetailPane(
                state = RecipeDetailUiState.NoSelection,
                showBack = false,
                onBack = {},
                onIncreaseServings = {},
                onDecreaseServings = {},
                onIngredientToggled = {},
                onFavoriteToggled = {},
                onDeleteConfirmed = {},
                onCook = {},
            )
        }
    }
}
