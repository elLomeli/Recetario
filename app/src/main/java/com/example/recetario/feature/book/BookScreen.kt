package com.example.recetario.feature.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.ui.AppShortcut
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.LocalAppShortcuts
import com.example.recetario.core.ui.containerColor
import com.example.recetario.core.ui.labelRes
import com.example.recetario.core.ui.onContainerColor
import com.example.recetario.feature.book.domain.BookLayout
import com.example.recetario.feature.book.domain.BookPage
import com.example.recetario.feature.book.domain.BookPlan
import com.example.recetario.core.ui.CenteredMessage
import com.example.recetario.feature.scan.ScanHost
import com.example.recetario.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SEARCH_RESULTS_TAG = "book_search_results"

private const val PAGE_RATIO = 0.75f
private const val TWO_UP_MIN_SHARE = 0.8f
private const val MAX_SEARCH_RESULTS = 8
private val TabWidth = 104.dp
private val TabHeight = 48.dp
private val ControlsHeight = 56.dp
private val BookMargin = 16.dp
private val SearchWidth = 360.dp
private val SearchResultsHeight = 420.dp

@Composable
fun BookScreen(
    cookbookId: Long?,
    onOpenRecipe: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onNewRecipe: (() -> Unit)? = null,
    savedRecipeId: Long? = null,
    onSavedRecipeShown: () -> Unit = {},
) {
    val viewModel = hiltViewModel<BookViewModel, BookViewModel.Factory>(
        key = "book-$cookbookId",
        creationCallback = { factory -> factory.create(cookbookId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val turnState = rememberPageTurnState()
    val scope = rememberCoroutineScope()
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val shortcuts = LocalAppShortcuts.current
    val savedMessage = stringResource(R.string.recipe_saved)

    LaunchedEffect(shortcuts) {
        shortcuts.collect { if (it == AppShortcut.Search) searching = true }
    }
    LaunchedEffect(searching) { if (searching) searchFocus.requestFocus() }

    val content = @Composable { startScan: (() -> Unit)? ->
        Scaffold(
            modifier = modifier,
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BookTopBar(
                    title = state.title ?: stringResource(R.string.book_favorites_title).takeIf { state.favorites }.orEmpty(),
                    searching = searching,
                    query = query,
                    searchFocus = searchFocus,
                    onQueryChange = viewModel::onQueryChange,
                    onSearchToggle = {
                        searching = !searching
                        if (!searching) viewModel.onQueryChange("")
                    },
                    onBack = onBack,
                    onWrite = onNewRecipe,
                    onScan = startScan,
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                val recipes = state.recipes
                when {
                    state.missing -> CenteredMessage {
                        EmptyState(
                            illustration = R.drawable.illustration_other,
                            message = stringResource(R.string.book_missing),
                            actionLabel = onBack?.let { stringResource(R.string.action_back) },
                            actionIcon = R.drawable.ic_arrow_back,
                            onAction = { onBack?.invoke() },
                        )
                    }
                    recipes == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else -> OpenBook(
                        recipes = recipes,
                        state = state,
                        turnState = turnState,
                        cachedPlan = viewModel.lastPlan,
                        onPlanReady = { viewModel.lastPlan = it },
                        onOpenRecipe = onOpenRecipe,
                        savedRecipeId = savedRecipeId,
                        onSavedRecipeShown = {
                            onSavedRecipeShown()
                            scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                        },
                    )
                }
                if (searching && query.isNotBlank() && recipes != null) {
                    SearchResults(
                        query = query,
                        results = recipes.matching(query).take(MAX_SEARCH_RESULTS),
                        onSelect = { recipeId ->
                            searching = false
                            viewModel.onQueryChange("")
                            onOpenRecipe(recipeId)
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = MaterialTheme.spacing.md),
                    )
                }
            }
        }
    }
    if (onNewRecipe != null) ScanHost(snackbarHostState) { startScan -> content(startScan) } else content(null)
}

@Composable
private fun BookTopBar(
    title: String,
    searching: Boolean,
    query: String,
    searchFocus: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearchToggle: () -> Unit,
    onBack: (() -> Unit)?,
    onWrite: (() -> Unit)?,
    onScan: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = MaterialTheme.spacing.xs, vertical = MaterialTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = MaterialTheme.spacing.xs)
                .semantics { heading() },
        )
        if (searching) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .width(SearchWidth)
                    .focusRequester(searchFocus),
            )
        }
        IconButton(onClick = onSearchToggle) {
            Icon(
                painter = painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search),
                contentDescription = stringResource(if (searching) R.string.search_clear else R.string.book_search),
            )
        }
        if (onScan != null) {
            OutlinedButton(onClick = onScan) {
                Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.action_scan))
            }
        }
        if (onWrite != null) {
            Button(onClick = onWrite) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.action_new_recipe))
            }
        }
    }
}

@Composable
private fun SearchResults(query: String, results: List<BookRecipe>, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(modifier = modifier.width(SearchWidth).testTag(SEARCH_RESULTS_TAG)) {
        if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.book_search_no_results, query),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(MaterialTheme.spacing.md),
            )
        } else {
            LazyColumn(Modifier.heightIn(max = SearchResultsHeight)) {
                items(results, key = { it.id }) { recipe ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(recipe.id) }
                            .padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.sm),
                    ) {
                        Text(recipe.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(recipe.category.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private class BookSize(val pageWidth: Dp, val pageHeight: Dp, val twoUp: Boolean)

private fun bookSize(maxWidth: Dp, maxHeight: Dp): BookSize {
    val width = maxWidth - TabWidth - BookMargin * 2
    val height = maxHeight - BookMargin * 2
    val twoUpHeight = min(height, width / 2 / PAGE_RATIO)
    val oneUpHeight = min(height, width / PAGE_RATIO)
    return if (twoUpHeight >= oneUpHeight * TWO_UP_MIN_SHARE) {
        BookSize(twoUpHeight * PAGE_RATIO, twoUpHeight, twoUp = true)
    } else {
        BookSize(oneUpHeight * PAGE_RATIO, oneUpHeight, twoUp = false)
    }
}

@Composable
private fun OpenBook(
    recipes: List<BookRecipe>,
    state: BookUiState,
    turnState: PageTurnState,
    cachedPlan: BookPlan?,
    onPlanReady: (BookPlan) -> Unit,
    onOpenRecipe: (Long) -> Unit,
    savedRecipeId: Long?,
    onSavedRecipeShown: () -> Unit,
) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    val fontResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current
    val styles = rememberPageStyles()
    val scope = rememberCoroutineScope()
    val title = state.title ?: stringResource(R.string.book_favorites_title)
    val emptyMessage = stringResource(if (state.favorites) R.string.book_favorites_empty else R.string.book_empty)
    val byId = remember(recipes) { recipes.associateBy { it.id } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
            val size = bookSize(maxWidth, maxHeight - ControlsHeight)
            val geometry = with(density) { pageGeometry(size.pageWidth.toPx(), size.pageHeight.toPx(), density) }
            val coverOnly = remember(size.twoUp) { BookPlan(listOf(BookPage.Cover), size.twoUp, emptyMap()) }
            val measured by produceState(cachedPlan?.takeIf { it.twoUp == size.twoUp }, recipes, size.pageWidth, size.pageHeight, size.twoUp, density, styles) {
                value = withContext(Dispatchers.Default) {
                    val measurer = PageMeasurer(
                        TextMeasurer(fontResolver, density, layoutDirection, cacheSize = 0),
                        styles,
                        density,
                        resources,
                        geometry,
                    )
                    BookLayout.plan(
                        recipes = recipes.map(measurer::measure),
                        firstPageHeight = geometry.contentHeight,
                        laterPageHeight = geometry.contentHeight - measurer.runningHeaderHeight,
                        rowsPerFirstIndexPage = ((geometry.contentHeight - measurer.indexHeaderHeight) / measurer.indexRowHeight).toInt(),
                        rowsPerIndexPage = (geometry.contentHeight / measurer.indexRowHeight).toInt(),
                        twoUp = size.twoUp,
                    )
                }.also(onPlanReady)
            }
            val plan = measured ?: coverOnly
            LaunchedEffect(measured) { measured?.let { turnState.settle(it.spreadCount) } }
            LaunchedEffect(measured, savedRecipeId) {
                val recipeId = savedRecipeId ?: return@LaunchedEffect
                val page = measured?.pageOfRecipe(recipeId) ?: return@LaunchedEffect
                onSavedRecipeShown()
                turnState.turnTo(plan.spreadOf(page), plan.spreadCount)
            }
            val goTo = { page: Int -> scope.launch { turnState.turnTo(plan.spreadOf(page), plan.spreadCount) } }
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlippingBook(
                    plan = plan,
                    state = turnState,
                    pageWidth = size.pageWidth,
                    pageHeight = size.pageHeight,
                    page = { index, page, side ->
                        BookPageView(
                            page = page,
                            number = index,
                            side = side,
                            title = title,
                            color = state.color,
                            recipeCount = recipes.size,
                            emptyMessage = emptyMessage,
                            recipes = byId,
                            styles = styles,
                            geometry = geometry,
                            onOpenRecipe = onOpenRecipe,
                            onGoToPage = { goTo(it) },
                        )
                    },
                )
                BookTabs(
                    plan = plan,
                    visible = turnState.spread > 0 || (turnState.target ?: 0) > 0,
                    currentPage = plan.pagesOf(turnState.spread).last,
                    onGoToPage = { goTo(it) },
                    modifier = Modifier
                        .width(TabWidth)
                        .height(size.pageHeight),
                )
            }
            PageControls(plan = plan, turnState = turnState, onTurn = { scope.launch { turnState.turnTo(it, plan.spreadCount) } })
            }
    }
}

@Composable
private fun BookTabs(plan: BookPlan, visible: Boolean, currentPage: Int, onGoToPage: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(top = MaterialTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        if (!visible || plan.pages.size <= 1) return@Column
        val sections = RecipeCategory.entries.mapNotNull { category -> plan.categoryPages[category]?.let { category to it } }
        val current = sections.lastOrNull { it.second <= currentPage }?.first
        BookTab(
            label = stringResource(R.string.book_index),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurface,
            selected = current == null,
            onClick = { onGoToPage(plan.indexPage) },
        )
        sections.forEach { (category, page) ->
            BookTab(
                label = stringResource(category.labelRes),
                container = category.containerColor,
                content = category.onContainerColor,
                selected = category == current,
                onClick = { onGoToPage(page) },
            )
        }
    }
}

@Composable
private fun BookTab(label: String, container: Color, content: Color, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(topEnd = MaterialTheme.spacing.xs, bottomEnd = MaterialTheme.spacing.xs),
        shadowElevation = if (selected) MaterialTheme.spacing.xxs else 1.dp,
        modifier = Modifier
            .padding(end = if (selected) 0.dp else MaterialTheme.spacing.xs)
            .fillMaxWidth()
            .heightIn(min = TabHeight),
    ) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = MaterialTheme.spacing.sm)) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PageControls(plan: BookPlan, turnState: PageTurnState, onTurn: (Int) -> Unit) {
    val spread = turnState.spread
    val last = plan.pages.size - 1
    val pages = plan.pagesOf(spread)
    val label = when {
        spread == 0 -> stringResource(R.string.book_cover)
        plan.twoUp -> stringResource(R.string.book_pages, pages.first, pages.last, last)
        else -> stringResource(R.string.book_page, pages.first, last)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = MaterialTheme.spacing.xs),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onTurn(spread - 1) }, enabled = spread > 0 && !turnState.busy) {
            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.book_previous_page))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.widthIn(min = SearchWidth / 2),
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { onTurn(spread + 1) }, enabled = spread < plan.spreadCount - 1 && !turnState.busy) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.book_next_page))
        }
    }
}
