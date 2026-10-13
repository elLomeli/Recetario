package com.example.recetario.debug

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recetario.R
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.ui.CategoryArt
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.Ornament
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RuledLine
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.InfoBanner
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.feature.list.CategoryTabs
import com.example.recetario.feature.list.RecipeCard
import com.example.recetario.feature.list.RecipeCardItem
import com.example.recetario.core.ui.labelRes
import com.example.recetario.ui.theme.HandwrittenNumberTextStyle
import com.example.recetario.ui.theme.HandwrittenSignatureTextStyle
import com.example.recetario.ui.theme.HandwrittenTextStyle
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val CatalogColumnMinWidth = 360.dp
private val SwatchSize = 96.dp
private val ShapeSampleSize = 120.dp
private val IllustrationSampleSize = 120.dp
private val RailSampleHeight = 360.dp
private const val SAMPLE_MINUTES = 70
private const val SAMPLE_SERVINGS = 8
private const val UNCERTAIN_MARKER = "[?]"
private const val CARD_IMAGE_RATIO = 4f / 3f
private val SAMPLE_RESET_TIME: LocalTime = LocalTime.of(1, 0)

private val catalogIcons = listOf(
    R.drawable.ic_menu_book, R.drawable.ic_favorite, R.drawable.ic_favorite_filled, R.drawable.ic_inbox,
    R.drawable.ic_settings, R.drawable.ic_add, R.drawable.ic_search, R.drawable.ic_close, R.drawable.ic_arrow_back,
    R.drawable.ic_more_vert, R.drawable.ic_check, R.drawable.ic_remove, R.drawable.ic_edit, R.drawable.ic_delete,
    R.drawable.ic_share, R.drawable.ic_schedule, R.drawable.ic_restaurant, R.drawable.ic_skillet,
    R.drawable.ic_document_scanner, R.drawable.ic_edit_note, R.drawable.ic_photo_camera, R.drawable.ic_photo_library,
    R.drawable.ic_auto_awesome, R.drawable.ic_auto_fix_high, R.drawable.ic_crop, R.drawable.ic_rotate_right,
    R.drawable.ic_tune, R.drawable.ic_restore, R.drawable.ic_image, R.drawable.ic_backup, R.drawable.ic_cloud_off,
    R.drawable.ic_sync, R.drawable.ic_info, R.drawable.ic_check_circle, R.drawable.ic_error, R.drawable.ic_wifi_off,
    R.drawable.ic_drag_indicator, R.drawable.ic_filter_list, R.drawable.ic_sort, R.drawable.ic_chevron_left,
    R.drawable.ic_chevron_right, R.drawable.ic_expand_more, R.drawable.ic_content_copy, R.drawable.ic_open_in_new,
    R.drawable.ic_hourglass_top, R.drawable.ic_undo,
)

@Composable
fun DesignCatalogScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val systemDark = isSystemInDarkTheme()
    var darkTheme by rememberSaveable { mutableStateOf(systemDark) }
    var dynamicColor by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    RecetarioTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
        DesignCatalog(
            darkTheme = darkTheme,
            dynamicColor = dynamicColor,
            onDarkThemeChange = { darkTheme = it },
            onDynamicColorChange = { dynamicColor = it },
            onBack = onBack,
            modifier = modifier,
        )
    }
}

@Composable
private fun DesignCatalog(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperSurface(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(CatalogColumnMinWidth),
            contentPadding = PaddingValues(MaterialTheme.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
            verticalItemSpacing = MaterialTheme.spacing.md,
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                CatalogHeader(darkTheme, dynamicColor, onDarkThemeChange, onDynamicColorChange, onBack)
            }
            item { CatalogSection(R.string.catalog_section_colors) { ColorsSample() } }
            item { CatalogSection(R.string.catalog_section_typography) { TypographySample() } }
            item { CatalogSection(R.string.catalog_section_card) { RecipeCardSample() } }
            item { CatalogSection(R.string.catalog_section_recipe_book) { RecipeBookSample() } }
            item { CatalogSection(R.string.catalog_section_buttons) { ButtonsSample() } }
            item { CatalogSection(R.string.catalog_section_chips) { ChipsSample() } }
            item { CatalogSection(R.string.catalog_section_fields) { FieldsSample() } }
            item { CatalogSection(R.string.catalog_section_notices) { NoticesSample() } }
            item { CatalogSection(R.string.catalog_section_navigation) { NavigationSample() } }
            item { CatalogSection(R.string.catalog_section_controls) { ControlsSample() } }
            item { CatalogSection(R.string.catalog_section_shapes) { ShapesSample() } }
            item { CatalogSection(R.string.catalog_section_uncertain) { UncertainTextSample() } }
            item { CatalogSection(R.string.catalog_section_illustrations) { IllustrationsSample() } }
            item(span = StaggeredGridItemSpan.FullLine) {
                CatalogSection(R.string.catalog_section_icons) { IconsSample() }
            }
        }
    }
}

@Composable
private fun CatalogHeader(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.catalog_title), style = MaterialTheme.typography.headlineMedium)
        LabeledSwitch(R.string.catalog_dark_mode, darkTheme, onDarkThemeChange)
        LabeledSwitch(R.string.catalog_dynamic_color, dynamicColor, onDynamicColorChange)
        TextButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null)
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(R.string.catalog_back))
        }
    }
}

@Composable
private fun LabeledSwitch(@StringRes label: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CatalogSection(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(MaterialTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun ColorsSample() {
    val scheme = MaterialTheme.colorScheme
    val swatches = listOf(
        Triple("primary", scheme.primary, scheme.onPrimary),
        Triple("primaryContainer", scheme.primaryContainer, scheme.onPrimaryContainer),
        Triple("secondary", scheme.secondary, scheme.onSecondary),
        Triple("secondaryContainer", scheme.secondaryContainer, scheme.onSecondaryContainer),
        Triple("tertiary", scheme.tertiary, scheme.onTertiary),
        Triple("tertiaryContainer", scheme.tertiaryContainer, scheme.onTertiaryContainer),
        Triple("background", scheme.background, scheme.onBackground),
        Triple("surfaceContainer", scheme.surfaceContainer, scheme.onSurface),
        Triple("surfaceContainerHighest", scheme.surfaceContainerHighest, scheme.onSurfaceVariant),
        Triple("inverseSurface", scheme.inverseSurface, scheme.inverseOnSurface),
        Triple("error", scheme.error, scheme.onError),
        Triple("errorContainer", scheme.errorContainer, scheme.onErrorContainer),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        swatches.forEach { (name, color, onColor) -> Swatch(name, color, onColor) }
    }
}

@Composable
private fun Swatch(name: String, color: Color, onColor: Color) {
    Column(
        modifier = Modifier
            .widthIn(min = SwatchSize)
            .heightIn(min = SwatchSize)
            .clip(MaterialTheme.shapes.medium)
            .background(color)
            .padding(MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(name, color = onColor, style = MaterialTheme.typography.labelSmall, maxLines = 2)
        Text(color.hex(), color = onColor, style = MaterialTheme.typography.labelSmall)
    }
}

private fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

@Composable
private fun TypographySample() {
    val typography = MaterialTheme.typography
    val recipe = stringResource(R.string.catalog_sample_recipe)
    val body = stringResource(R.string.catalog_sample_text)
    val samples = listOf<Pair<String, TextStyle>>(
        "displaySmall" to typography.displaySmall,
        "headlineMedium" to typography.headlineMedium,
        "titleLarge" to typography.titleLarge,
        "titleMedium" to typography.titleMedium,
        "bodyLarge" to typography.bodyLarge,
        "bodyMedium" to typography.bodyMedium,
        "labelLarge" to typography.labelLarge,
    )
    samples.forEach { (name, style) ->
        Column {
            Text(name, style = typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (name.startsWith("body")) body else recipe, style = style)
        }
    }
}

@Composable
private fun RecipeCardSample() {
    RecipeCardItem(
        card = RecipeCard(
            id = 0,
            name = stringResource(R.string.catalog_sample_recipe),
            category = RecipeCategory.Dessert,
            totalMinutes = SAMPLE_MINUTES,
            servings = SAMPLE_SERVINGS,
            image = null,
            favorite = true,
        ),
        selected = false,
        onClick = {},
        onFavoriteToggled = {},
    )
}

@Composable
private fun RecipeBookSample() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
    ) {
        Text(
            stringResource(R.string.catalog_sample_recipe),
            style = MaterialTheme.typography.headlineMedium,
        )
        Ornament()
        PhotoPrint {
            CategoryArt(
                category = RecipeCategory.Dessert,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CARD_IMAGE_RATIO),
            )
        }
        IndexCard(title = stringResource(R.string.detail_ingredients), modifier = Modifier.fillMaxWidth()) {
            listOf(R.string.catalog_sample_ingredient_one, R.string.catalog_sample_ingredient_two).forEach {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = MaterialTheme.spacing.sm),
                )
                RuledLine()
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Text("1", style = HandwrittenNumberTextStyle, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.catalog_sample_text), style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            stringResource(R.string.catalog_sample_note),
            style = HandwrittenTextStyle,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.detail_signature, stringResource(R.string.catalog_sample_origin)),
            style = HandwrittenSignatureTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ButtonsSample() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        Button(onClick = {}) { IconAndText(R.drawable.ic_check, R.string.catalog_save) }
        FilledTonalButton(onClick = {}) { IconAndText(R.drawable.ic_edit_note, R.string.action_write) }
        FilledTonalButton(onClick = {}) { IconAndText(R.drawable.ic_document_scanner, R.string.action_scan) }
        OutlinedButton(onClick = {}) { IconAndText(R.drawable.ic_share, R.string.catalog_share) }
        TextButton(onClick = {}) { Text(stringResource(R.string.catalog_cancel)) }
        Button(onClick = {}, enabled = false) { Text(stringResource(R.string.catalog_disabled)) }
    }
    ExtendedFloatingActionButton(
        onClick = {},
        icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
        text = { Text(stringResource(R.string.action_new_recipe)) },
        shape = CircleShape,
    )
}

@Composable
private fun IconAndText(@DrawableRes icon: Int, @StringRes text: Int) {
    Icon(painterResource(icon), contentDescription = null)
    Spacer(Modifier.width(MaterialTheme.spacing.xs))
    Text(stringResource(text))
}

@Composable
private fun ChipsSample() {
    var selected by rememberSaveable { mutableStateOf<RecipeCategory?>(RecipeCategory.Dessert) }
    var favorites by rememberSaveable { mutableStateOf(true) }
    FilterChip(
        selected = favorites,
        onClick = { favorites = !favorites },
        label = { Text(stringResource(R.string.catalog_favorites)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_favorite), contentDescription = null) },
    )
    CategoryTabs(selected = selected, onSelect = { selected = it })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
        AssistChip(
            onClick = {},
            label = { Text(stringResource(R.string.minutes_short, SAMPLE_MINUTES)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_schedule), contentDescription = null) },
        )
        AssistChip(
            onClick = {},
            label = { Text(pluralStringResource(R.plurals.servings_count, SAMPLE_SERVINGS, SAMPLE_SERVINGS)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_restaurant), contentDescription = null) },
        )
    }
}

@Composable
private fun FieldsSample() {
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text(stringResource(R.string.catalog_search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(stringResource(R.string.catalog_name_label)) },
        isError = name.isBlank(),
        supportingText = { if (name.isBlank()) Text(stringResource(R.string.catalog_name_error)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NoticesSample() {
    InfoBanner(
        title = stringResource(R.string.quota_gemini_daily_title),
        message = stringResource(
            R.string.quota_gemini_daily_body,
            stringResource(
                R.string.quota_reset_tomorrow,
                SAMPLE_RESET_TIME.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
            ),
        ),
        icon = R.drawable.ic_hourglass_top,
    )
    InfoBanner(
        title = stringResource(R.string.offline_title),
        message = stringResource(R.string.offline_body),
        icon = R.drawable.ic_cloud_off,
    )
    EmptyState(
        illustration = R.drawable.illustration_other,
        message = stringResource(R.string.empty_recipes_message),
        actionLabel = stringResource(R.string.empty_recipes_action),
        actionIcon = R.drawable.ic_document_scanner,
        onAction = {},
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NavigationSample() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val destinations = listOf(
        R.drawable.ic_menu_book to R.string.nav_recipes,
        R.drawable.ic_favorite to R.string.nav_favorites,
        R.drawable.ic_inbox to R.string.nav_review,
        R.drawable.ic_settings to R.string.nav_settings,
    )
    NavigationBar {
        destinations.forEachIndexed { index, (icon, label) ->
            NavigationBarItem(
                selected = index == selected,
                onClick = { selected = index },
                icon = { DestinationIcon(icon, showBadge = label == R.string.nav_review) },
                label = { Text(stringResource(label)) },
            )
        }
    }
    Row(modifier = Modifier.height(RailSampleHeight)) {
        NavigationRail {
            destinations.forEachIndexed { index, (icon, label) ->
                NavigationRailItem(
                    selected = index == selected,
                    onClick = { selected = index },
                    icon = { DestinationIcon(icon, showBadge = label == R.string.nav_review) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
}

@Composable
private fun DestinationIcon(@DrawableRes icon: Int, showBadge: Boolean) {
    if (showBadge) {
        BadgedBox(badge = { Badge { Text(stringResource(R.string.catalog_review_badge)) } }) {
            Icon(painterResource(icon), contentDescription = null)
        }
    } else {
        Icon(painterResource(icon), contentDescription = null)
    }
}

@Composable
private fun ControlsSample() {
    var dynamic by rememberSaveable { mutableStateOf(false) }
    var brightness by rememberSaveable { mutableFloatStateOf(0.5f) }
    LabeledSwitch(R.string.catalog_dynamic_color, dynamic) { dynamic = it }
    Text(stringResource(R.string.catalog_brightness), style = MaterialTheme.typography.labelLarge)
    Slider(value = brightness, onValueChange = { brightness = it })
    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    CircularProgressIndicator()
    Snackbar(action = { TextButton(onClick = {}) { Text(stringResource(R.string.catalog_undo)) } }) {
        Text(stringResource(R.string.catalog_snackbar))
    }
}

@Composable
private fun ShapesSample() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        ShapeSample(R.string.catalog_card_radius, MaterialTheme.shapes.medium)
        ShapeSample(R.string.catalog_sheet_radius, MaterialTheme.shapes.extraLarge)
        ShapeSample(R.string.catalog_pill, CircleShape)
    }
    val spacing = MaterialTheme.spacing
    listOf(
        "xxs" to spacing.xxs, "xs" to spacing.xs, "sm" to spacing.sm, "md" to spacing.md,
        "lg" to spacing.lg, "xl" to spacing.xl, "xxl" to spacing.xxl,
    ).forEach { (name, size) -> SpacingBar(name, size) }
}

@Composable
private fun ShapeSample(@StringRes label: Int, shape: Shape) {
    Box(
        modifier = Modifier
            .widthIn(min = ShapeSampleSize)
            .heightIn(min = ShapeSampleSize)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(MaterialTheme.spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun SpacingBar(name: String, size: Dp) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        Text("$name · ${size.value.toInt()} dp", style = MaterialTheme.typography.labelMedium)
        Box(
            Modifier
                .width(size)
                .height(MaterialTheme.spacing.xs)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun UncertainTextSample() {
    val text = stringResource(R.string.catalog_uncertain_sample)
    val highlight = SpanStyle(
        background = MaterialTheme.colorScheme.tertiaryFixedDim,
        color = MaterialTheme.colorScheme.onTertiaryFixed,
    )
    Text(
        buildAnnotatedString {
            append(text)
            val start = text.indexOf(UNCERTAIN_MARKER)
            if (start >= 0) addStyle(highlight, start, start + UNCERTAIN_MARKER.length)
        },
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun IllustrationsSample() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        RecipeCategory.entries.forEach { category ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CategoryArt(
                    category = category,
                    modifier = Modifier
                        .size(IllustrationSampleSize)
                        .clip(MaterialTheme.shapes.medium),
                )
                Text(stringResource(category.labelRes), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun IconsSample() {
    val resources = LocalResources.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        catalogIcons.forEach { icon ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(icon), contentDescription = null)
                Text(
                    resources.getResourceEntryName(icon).removePrefix("ic_"),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@RecetarioPreviews
@Composable
private fun DesignCatalogPreview() {
    val dark = isSystemInDarkTheme()
    RecetarioTheme(darkTheme = dark) {
        DesignCatalog(
            darkTheme = dark,
            dynamicColor = false,
            onDarkThemeChange = {},
            onDynamicColorChange = {},
            onBack = {},
        )
    }
}
