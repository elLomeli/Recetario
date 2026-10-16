package com.example.recetario.feature.book

import android.content.res.Resources
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recetario.R
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.ui.Ornament
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RecipeImage
import com.example.recetario.core.ui.RedRule
import com.example.recetario.core.ui.formatMinutes
import com.example.recetario.core.ui.isDark
import com.example.recetario.core.ui.labelRes
import com.example.recetario.feature.book.domain.BookPage
import com.example.recetario.feature.book.domain.HeadingKind
import com.example.recetario.feature.book.domain.IndexRow
import com.example.recetario.feature.book.domain.MeasuredBlock
import com.example.recetario.feature.book.domain.PageBlock
import com.example.recetario.feature.book.domain.RecipeBlocks
import com.example.recetario.ui.theme.HandwrittenNumberTextStyle
import com.example.recetario.ui.theme.HandwrittenSignatureTextStyle
import com.example.recetario.ui.theme.HandwrittenTextStyle
import com.example.recetario.ui.theme.LoraFamily

enum class PageSide { Left, Right, Single }

const val PAGE_CONTENT_TAG = "book_page_content"

private const val INFO_SEPARATOR = " · "
private const val STEP_NUMBER_SCALE = 1.15f
private const val PHOTO_RATIO = 4f / 3f
private const val PHOTO_WIDTH_FRACTION = 0.55f
private const val PHOTO_HEIGHT_FRACTION = 0.32f
private const val SPINE_SHADOW_ALPHA = 0.18f
private const val COVER_BORDER_ALPHA = 0.8f

private val PagePaddingHorizontal = 40.dp
private val PagePaddingTop = 36.dp
private val PageFooterHeight = 40.dp
private val BulletWidth = 20.dp
private val StepNumberWidth = 36.dp
private val StepNumberGap = 8.dp
private val OrnamentHeight = 20.dp
private val HeadingRuleSpace = 6.dp
private val BlockGap = 20.dp
private val LineGap = 6.dp
private val RunningHeaderGap = 16.dp
private val IndexRowHeight = 40.dp
private val SpineShadowWidth = 28.dp
private val PageCorner = 6.dp
private val CoverInset = 20.dp
private val CoverBorderWidth = 2.dp
private val ExpandButtonSize = 40.dp
private val TitleSideSpace = 44.dp
private val PageNumberPadding = 12.dp
private val IndexIndent = 16.dp

val CoverGold = Color(0xFFD9B66A)

fun CookbookColor.leather(): Color = when (this) {
    CookbookColor.Burgundy -> Color(0xFF6D1F2A)
    CookbookColor.Forest -> Color(0xFF2F4A35)
    CookbookColor.Navy -> Color(0xFF22314F)
    CookbookColor.Mustard -> Color(0xFF8C6114)
    CookbookColor.Terracotta -> Color(0xFF9C4A2C)
    CookbookColor.Chocolate -> Color(0xFF4A3125)
}

@Immutable
class PageStyles(
    val title: TextStyle,
    val info: TextStyle,
    val heading: TextStyle,
    val body: TextStyle,
    val notes: TextStyle,
    val signature: TextStyle,
    val number: TextStyle,
    val running: TextStyle,
    val indexTitle: TextStyle,
)

@Composable
fun rememberPageStyles(): PageStyles {
    val typography = MaterialTheme.typography
    return PageStyles(
        title = typography.headlineMedium.copy(textAlign = TextAlign.Center),
        info = typography.bodyMedium.copy(textAlign = TextAlign.Center),
        heading = typography.titleLarge,
        body = typography.bodyLarge,
        notes = HandwrittenTextStyle,
        signature = HandwrittenSignatureTextStyle.copy(textAlign = TextAlign.End),
        number = HandwrittenNumberTextStyle.copy(
            textAlign = TextAlign.Center,
            fontSize = typography.bodyLarge.lineHeight * STEP_NUMBER_SCALE,
            lineHeight = typography.bodyLarge.lineHeight,
        ),
        running = typography.labelLarge,
        indexTitle = typography.headlineMedium.copy(textAlign = TextAlign.Center),
    )
}

class PageGeometry(val contentWidth: Float, val contentHeight: Float, val photoHeight: Float)

fun pageGeometry(pageWidth: Float, pageHeight: Float, density: Density): PageGeometry = with(density) {
    val width = pageWidth - 2 * PagePaddingHorizontal.toPx()
    val height = pageHeight - PagePaddingTop.toPx() - PageFooterHeight.toPx()
    PageGeometry(width, height, minOf(width * PHOTO_WIDTH_FRACTION, height * PHOTO_HEIGHT_FRACTION))
}

class PageMeasurer(
    private val measurer: TextMeasurer,
    private val styles: PageStyles,
    private val density: Density,
    private val resources: Resources,
    private val geometry: PageGeometry,
) {
    private val width = geometry.contentWidth.toInt().coerceAtLeast(1)

    private fun height(text: String, style: TextStyle, available: Int = width): Float =
        measurer.measure(text, style, constraints = Constraints(maxWidth = available.coerceAtLeast(1))).size.height.toFloat()

    private fun Dp.px(): Float = with(density) { toPx() }

    val runningHeaderHeight: Float = height("A", styles.running) + RunningHeaderGap.px()

    val indexHeaderHeight: Float = height("A", styles.indexTitle) + LineGap.px() + OrnamentHeight.px() + BlockGap.px()

    val indexRowHeight: Float = IndexRowHeight.px()

    fun measure(recipe: BookRecipe): RecipeBlocks {
        val blocks = buildList {
            val titleWidth = width - 2 * TitleSideSpace.px().toInt()
            add(MeasuredBlock(PageBlock.Title(recipe.name), height(recipe.name, styles.title, titleWidth), 0f))
            info(recipe).takeIf { it.isNotEmpty() }?.let { add(MeasuredBlock(PageBlock.Info(it), height(it, styles.info), LineGap.px())) }
            add(MeasuredBlock(PageBlock.Ornament, OrnamentHeight.px(), LineGap.px()))
            if (recipe.image != null) add(MeasuredBlock(PageBlock.Photo, geometry.photoHeight, BlockGap.px()))
            if (recipe.ingredients.isNotEmpty()) {
                add(heading(HeadingKind.Ingredients))
                val textWidth = width - BulletWidth.px().toInt()
                recipe.ingredients.forEach {
                    add(MeasuredBlock(PageBlock.Ingredient(it), height(it, styles.body, textWidth), LineGap.px()))
                }
            }
            if (recipe.steps.isNotEmpty()) {
                add(heading(HeadingKind.Steps))
                val textWidth = width - (StepNumberWidth + StepNumberGap).px().toInt()
                val numberHeight = height("1", styles.number, StepNumberWidth.px().toInt())
                recipe.steps.forEachIndexed { index, step ->
                    val stepHeight = maxOf(height(step, styles.body, textWidth), numberHeight)
                    add(MeasuredBlock(PageBlock.Step(index + 1, step), stepHeight, LineGap.px()))
                }
            }
            if (recipe.notes.isNotBlank()) {
                add(heading(HeadingKind.Notes))
                add(MeasuredBlock(PageBlock.Notes(recipe.notes), height(recipe.notes, styles.notes), LineGap.px()))
            }
            if (recipe.origin.isNotBlank()) {
                val signature = resources.getString(R.string.detail_signature, recipe.origin)
                add(MeasuredBlock(PageBlock.Signature(signature), height(signature, styles.signature), BlockGap.px()))
            }
        }
        return RecipeBlocks(recipe.id, recipe.name, recipe.category, blocks)
    }

    private fun heading(kind: HeadingKind) = MeasuredBlock(
        PageBlock.Heading(kind),
        height(resources.getString(kind.label), styles.heading) + HeadingRuleSpace.px(),
        BlockGap.px(),
    )

    private fun info(recipe: BookRecipe): String = listOfNotNull(
        resources.getString(recipe.category.labelRes),
        recipe.totalMinutes?.let { formatMinutes(resources, it) },
        recipe.servings?.let { resources.getQuantityString(R.plurals.servings_count, it, it) },
        resources.getString(R.string.detail_digitized).takeIf { recipe.digitized },
    ).joinToString(INFO_SEPARATOR)
}

private val HeadingKind.label: Int
    get() = when (this) {
        HeadingKind.Ingredients -> R.string.detail_ingredients
        HeadingKind.Steps -> R.string.detail_steps
        HeadingKind.Notes -> R.string.detail_notes
    }

private fun PageSide.shape(): Shape = when (this) {
    PageSide.Left -> RoundedCornerShape(topStart = PageCorner, bottomStart = PageCorner)
    PageSide.Right -> RoundedCornerShape(topEnd = PageCorner, bottomEnd = PageCorner)
    PageSide.Single -> RoundedCornerShape(PageCorner)
}

@Composable
fun BookPageView(
    page: BookPage,
    number: Int,
    side: PageSide,
    title: String,
    color: CookbookColor,
    recipeCount: Int,
    emptyMessage: String,
    recipes: Map<Long, BookRecipe>,
    styles: PageStyles,
    geometry: PageGeometry,
    onOpenRecipe: (Long) -> Unit,
    onGoToPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (page) {
        BookPage.Cover -> Cover(title, color, recipeCount, side, modifier)
        else -> Paper(
            side = side,
            number = number.takeIf { page !is BookPage.Endpaper && page !is BookPage.Blank },
            tint = color.leather().copy(alpha = ENDPAPER_ALPHA).takeIf { page == BookPage.Endpaper },
            modifier = modifier,
        ) {
            when (page) {
                BookPage.Endpaper -> Endpaper()
                is BookPage.Index -> IndexContent(page, styles, emptyMessage, onGoToPage)
                is BookPage.Recipe -> RecipeContent(page, recipes[page.recipeId], styles, geometry, onOpenRecipe)
                else -> Unit
            }
        }
    }
}

@Composable
private fun Paper(side: PageSide, number: Int?, tint: Color?, modifier: Modifier, content: @Composable () -> Unit) {
    val shadow = Color.Black.copy(alpha = if (MaterialTheme.colorScheme.isDark) SPINE_SHADOW_ALPHA * 2 else SPINE_SHADOW_ALPHA)
    PaperSurface(
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = modifier
            .fillMaxSize()
            .clip(side.shape())
            .drawWithContent {
                drawContent()
                if (tint != null) drawRect(tint)
                val width = SpineShadowWidth.toPx()
                when (side) {
                    PageSide.Left -> drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, shadow), startX = size.width - width, endX = size.width),
                    )
                    PageSide.Right -> drawRect(Brush.horizontalGradient(listOf(shadow, Color.Transparent), startX = 0f, endX = width))
                    PageSide.Single -> Unit
                }
            },
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = PagePaddingHorizontal, end = PagePaddingHorizontal, top = PagePaddingTop, bottom = PageFooterHeight)
                    .clipToBounds()
                    .testTag(PAGE_CONTENT_TAG),
            ) {
                content()
            }
            if (number != null) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(if (side == PageSide.Left) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(horizontal = PagePaddingHorizontal, vertical = PageNumberPadding),
                )
            }
        }
    }
}

@Composable
private fun Cover(title: String, color: CookbookColor, recipeCount: Int, side: PageSide, modifier: Modifier) {
    val leather = color.leather()
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(side.shape())
            .background(
                Brush.horizontalGradient(
                    listOf(leather.copy(alpha = 1f).darker(), leather, leather, leather.darker()),
                ),
            )
            .padding(CoverInset)
            .border(BorderStroke(CoverBorderWidth, CoverGold.copy(alpha = COVER_BORDER_ALPHA)), RoundedCornerShape(PageCorner))
            .padding(CoverInset),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(BlockGap)) {
            Text(
                text = stringResource(R.string.book_cover_label),
                style = MaterialTheme.typography.titleMedium,
                color = CoverGold,
            )
            Ornament(tint = CoverGold)
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = LoraFamily),
                color = CoverGold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Ornament(tint = CoverGold)
            Text(
                text = pluralStringResource(R.plurals.book_recipe_count, recipeCount, recipeCount),
                style = MaterialTheme.typography.titleMedium,
                color = CoverGold,
            )
        }
    }
}

private fun Color.darker(): Color = copy(red = red * DARKEN, green = green * DARKEN, blue = blue * DARKEN)

private const val DARKEN = 0.7f
private const val ENDPAPER_ALPHA = 0.12f

@Composable
private fun Endpaper() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(BlockGap)) {
            Ornament()
            Text(
                text = stringResource(R.string.book_endpaper),
                style = HandwrittenSignatureTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Ornament()
        }
    }
}

@Composable
private fun IndexContent(page: BookPage.Index, styles: PageStyles, emptyMessage: String, onGoToPage: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (page.first) {
            Text(
                text = stringResource(R.string.book_index),
                style = styles.indexTitle,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )
            Box(Modifier.fillMaxWidth().padding(top = LineGap, bottom = BlockGap), contentAlignment = Alignment.Center) {
                Ornament()
            }
            if (page.rows.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        page.rows.forEach { row -> IndexRowView(row, onGoToPage) }
    }
}

@Composable
private fun IndexRowView(row: IndexRow, onGoToPage: (Int) -> Unit) {
    val name = row.name
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IndexRowHeight)
            .clickable(onClickLabel = stringResource(R.string.book_go_to_page, row.page)) { onGoToPage(row.page) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (name == null) {
            Text(
                text = stringResource(row.category.labelRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
        } else {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = IndexIndent),
            )
            DottedLeader(Modifier.weight(1f))
            Text(text = row.page.toString(), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun DottedLeader(modifier: Modifier) {
    val color = MaterialTheme.colorScheme.outline
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .height(IndexRowHeight)
            .padding(horizontal = LineGap)
            .drawWithContent {
                val step = with(density) { LineGap.toPx() }
                var x = 0f
                val y = size.height * DOT_HEIGHT_FRACTION
                while (x < size.width) {
                    drawCircle(color, radius = step / DOT_RADIUS_DIVISOR, center = Offset(x, y))
                    x += step
                }
            },
    )
}

private const val DOT_HEIGHT_FRACTION = 0.68f
private const val DOT_RADIUS_DIVISOR = 5f

@Composable
private fun RecipeContent(
    page: BookPage.Recipe,
    recipe: BookRecipe?,
    styles: PageStyles,
    geometry: PageGeometry,
    onOpenRecipe: (Long) -> Unit,
) {
    val openLabel = stringResource(R.string.book_open_recipe, page.name)
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClickLabel = openLabel, role = Role.Button) { onOpenRecipe(page.recipeId) },
        ) {
            if (page.continued) {
                Text(
                    text = stringResource(R.string.book_continued, page.name),
                    style = styles.running,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(RunningHeaderGap))
            }
            page.blocks.forEachIndexed { index, measured ->
                if (index > 0) Spacer(Modifier.height(with(LocalDensity.current) { measured.gapBefore.toDp() }))
                Block(measured.block, recipe, styles, geometry)
            }
        }
        if (!page.continued) {
            FilledTonalIconButton(
                onClick = { onOpenRecipe(page.recipeId) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(ExpandButtonSize),
            ) {
                Icon(painterResource(R.drawable.ic_open_in_full), contentDescription = openLabel)
            }
        }
    }
}

@Composable
private fun Block(block: PageBlock, recipe: BookRecipe?, styles: PageStyles, geometry: PageGeometry) {
    when (block) {
        is PageBlock.Title -> Text(
            text = block.text,
            style = styles.title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TitleSideSpace)
                .semantics { heading() },
        )
        is PageBlock.Info -> Text(
            text = block.text,
            style = styles.info,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        PageBlock.Ornament -> Box(Modifier.fillMaxWidth().height(OrnamentHeight), contentAlignment = Alignment.Center) {
            Ornament()
        }
        PageBlock.Photo -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(LocalDensity.current) { geometry.photoHeight.toDp() }),
            contentAlignment = Alignment.Center,
        ) {
            if (recipe != null) {
                PhotoPrint(modifier = Modifier.fillMaxHeight().aspectRatio(PHOTO_RATIO)) {
                    RecipeImage(image = recipe.image, category = recipe.category, modifier = Modifier.fillMaxSize())
                }
            }
        }
        is PageBlock.Heading -> Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(block.kind.label),
                style = styles.heading,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(HeadingRuleSpace - HeadingRuleThickness))
            RedRule()
        }
        is PageBlock.Ingredient -> Row(Modifier.fillMaxWidth()) {
            Text(text = BULLET, style = styles.body, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(BulletWidth))
            Text(text = block.text, style = styles.body, modifier = Modifier.weight(1f))
        }
        is PageBlock.Step -> Row(Modifier.fillMaxWidth()) {
            Text(
                text = block.number.toString(),
                style = styles.number,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(StepNumberWidth),
            )
            Spacer(Modifier.width(StepNumberGap))
            Text(text = block.text, style = styles.body, modifier = Modifier.weight(1f))
        }
        is PageBlock.Notes -> Text(text = block.text, style = styles.notes, modifier = Modifier.fillMaxWidth())
        is PageBlock.Signature -> Text(
            text = block.text,
            style = styles.signature,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val BULLET = "•"
private val HeadingRuleThickness = 2.dp
