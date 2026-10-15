package com.example.recetario.feature.detail

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.Ornament
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.RecipeImage
import com.example.recetario.core.ui.RuledLine
import com.example.recetario.core.ui.formatMinutes
import com.example.recetario.core.ui.labelRes
import com.example.recetario.core.ui.CenteredMessage
import com.example.recetario.core.ui.FavoriteToggle
import com.example.recetario.ui.theme.HandwrittenNumberTextStyle
import com.example.recetario.ui.theme.HandwrittenSignatureTextStyle
import com.example.recetario.ui.theme.HandwrittenTextStyle
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.persistentListOf

private const val PHOTO_RATIO = 4f / 3f
private const val SCAN_THUMBNAIL_RATIO = 3f / 4f
private const val STEPS_WEIGHT = 1.4f
private const val TIME_SEPARATOR = " · "
private val TwoColumnMinWidth = 600.dp
private val PageMaxWidth = 880.dp
private val ScanThumbnailHeight = 160.dp
private val LabelBorderWidth = 1.dp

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
    onEdit: (RecipeDetail) -> Unit,
    modifier: Modifier = Modifier,
    onImageClick: (RecipeDetail) -> Unit = {},
    onCookbooks: (() -> Unit)? = null,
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
            onEdit = onEdit,
            onImageClick = onImageClick,
            onCookbooks = onCookbooks,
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
    onEdit: (RecipeDetail) -> Unit,
    onImageClick: (RecipeDetail) -> Unit,
    onCookbooks: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var openScanPage by rememberSaveable(recipe.id) { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val resources = LocalResources.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= TwoColumnMinWidth
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.xs, vertical = MaterialTheme.spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBack) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                }
                Spacer(Modifier.weight(1f))
                FavoriteToggle(favorite = recipe.favorite, onToggle = onFavoriteToggled)
            }
            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = PageMaxWidth)
                    .padding(start = MaterialTheme.spacing.lg, end = MaterialTheme.spacing.lg, bottom = MaterialTheme.spacing.xl),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                PageHeader(recipe = recipe)
                val photo = @Composable { photoModifier: Modifier -> RecipePhoto(recipe, { onImageClick(recipe) }, photoModifier) }
                val controls = @Composable {
                    if (recipe.servings != null) {
                        ServingsSelector(
                            servings = recipe.servings,
                            scaled = recipe.servings != recipe.originalServings,
                            onIncrease = onIncreaseServings,
                            onDecrease = onDecreaseServings,
                        )
                    }
                    Actions(
                        onCook = { onCook(recipe) },
                        onEdit = { onEdit(recipe) },
                        onShare = { shareRecipe(context, resources, recipe) },
                        onDelete = { confirmingDelete = true },
                        onCookbooks = onCookbooks,
                    )
                }
                if (twoColumns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg)) {
                        photo(Modifier.weight(1f))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
                        ) {
                            controls()
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg)) {
                        Ingredients(recipe, onIngredientToggled, Modifier.weight(1f))
                        Steps(recipe, Modifier.weight(STEPS_WEIGHT))
                    }
                } else {
                    photo(Modifier.fillMaxWidth())
                    controls()
                    Ingredients(recipe, onIngredientToggled)
                    Steps(recipe)
                }
                if (recipe.notes.isNotBlank()) {
                    Section(R.string.detail_notes) {
                        Text(recipe.notes, style = HandwrittenTextStyle)
                    }
                }
                if (recipe.origin.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.detail_signature, recipe.origin),
                        style = HandwrittenSignatureTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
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
private fun PageHeader(recipe: RecipeDetail) {
    val resources = LocalResources.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        Text(
            text = recipe.name,
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Ornament()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            modifier = Modifier.fillMaxWidth(),
        ) {
            InfoLabel(R.drawable.ic_menu_book, stringResource(recipe.category.labelRes))
            recipe.totalMinutes?.let { InfoLabel(R.drawable.ic_schedule, formatMinutes(resources, it)) }
            recipe.originalServings?.let {
                InfoLabel(R.drawable.ic_restaurant, pluralStringResource(R.plurals.servings_count, it, it))
            }
            if (recipe.sourceType == SourceType.Digitized) {
                InfoLabel(R.drawable.ic_document_scanner, stringResource(R.string.detail_digitized))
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
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun InfoLabel(@DrawableRes icon: Int, text: String) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(LabelBorderWidth, MaterialTheme.colorScheme.outlineVariant),
    ) {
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
private fun RecipePhoto(recipe: RecipeDetail, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PhotoPrint(
        modifier = modifier.clickable(
            onClickLabel = stringResource(if (recipe.image == null) R.string.photo_add else R.string.photo_change),
            onClick = onClick,
        ),
    ) {
        RecipeImage(
            image = recipe.image,
            category = recipe.category,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PHOTO_RATIO),
        )
    }
}

@Composable
private fun Actions(
    onCook: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onCookbooks: (() -> Unit)?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        Button(onClick = onCook) { IconAndText(R.drawable.ic_skillet, R.string.action_cook) }
        OutlinedButton(onClick = onEdit) { IconAndText(R.drawable.ic_edit, R.string.action_edit) }
        if (onCookbooks != null) {
            OutlinedButton(onClick = onCookbooks) { IconAndText(R.drawable.ic_menu_book, R.string.action_cookbooks) }
        }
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
    IndexCard(title = stringResource(R.string.detail_ingredients), modifier = modifier) {
        recipe.ingredients.forEachIndexed { index, line ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MaterialTheme.spacing.xxl)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .toggleable(value = line.checked, role = Role.Checkbox, onValueChange = { onToggle(index) }),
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
            RuledLine()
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
                    Text(
                        text = (index + 1).toString(),
                        style = HandwrittenNumberTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .alignByBaseline()
                            .widthIn(min = MaterialTheme.spacing.xl),
                    )
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .alignByBaseline()
                            .weight(1f),
                    )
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
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        ) {
            recipe.scanPages.forEachIndexed { index, page ->
                PhotoPrint(modifier = Modifier.clickable { onOpen(index) }) {
                    AsyncImage(
                        model = page,
                        contentDescription = stringResource(R.string.detail_scan_page, index + 1, recipe.scanPages.size),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .height(ScanThumbnailHeight)
                            .aspectRatio(SCAN_THUMBNAIL_RATIO),
                    )
                }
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
        PaperSurface {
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
                onEdit = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun RecipeDetailPlaceholderPreview() {
    RecetarioTheme {
        PaperSurface {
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
                onEdit = {},
            )
        }
    }
}
