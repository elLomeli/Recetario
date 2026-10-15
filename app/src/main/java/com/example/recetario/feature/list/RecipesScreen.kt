package com.example.recetario.feature.list

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.ui.AppShortcut
import com.example.recetario.core.ui.LocalAppShortcuts
import com.example.recetario.core.ui.LocalPaneVisibilityScope
import com.example.recetario.core.ui.LocalSharedTransitionScope
import com.example.recetario.core.ui.SHORT_ANIMATION_MS
import com.example.recetario.feature.detail.RecipeDetailEffect
import com.example.recetario.feature.detail.RecipeDetailPane
import com.example.recetario.feature.detail.RecipeDetailViewModel
import com.example.recetario.feature.photo.RecipePhotoHost
import com.example.recetario.feature.scan.ScanHost
import kotlinx.coroutines.launch

private const val LIST_PANE_WIDTH_FRACTION = 0.4f

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun RecipesScreen(
    favoritesTab: Boolean,
    onCook: (recipeId: Long, servings: Int?) -> Unit,
    onEdit: (recipeId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onNewRecipe: (() -> Unit)? = null,
    savedRecipeId: Long? = null,
    onSavedRecipeShown: () -> Unit = {},
    onEditPhoto: (Long) -> Unit = {},
    photoRecipeId: Long? = null,
    onPhotoRecipeShown: () -> Unit = {},
    headerAction: @Composable () -> Unit = {},
) {
    val listViewModel = hiltViewModel<RecipeListViewModel, RecipeListViewModel.Factory>(
        creationCallback = { factory -> factory.create(favoritesTab) },
    )
    val detailViewModel = hiltViewModel<RecipeDetailViewModel>()
    val listState by listViewModel.uiState.collectAsStateWithLifecycle()
    val detailState by detailViewModel.uiState.collectAsStateWithLifecycle()
    val navigator = rememberListDetailPaneScaffoldNavigator<Long>(scaffoldDirective = scaffoldDirectiveWithoutAutoFocus())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val searchFocusRequester = remember { FocusRequester() }
    val shortcuts = LocalAppShortcuts.current
    val selectedRecipeId = navigator.currentDestination
        ?.takeIf { it.pane == ListDetailPaneScaffoldRole.Detail }
        ?.contentKey
    val listHidden = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Hidden
    val singlePane = listHidden || navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Hidden
    val deletedMessage = stringResource(R.string.deleted_message)
    val undoLabel = stringResource(R.string.action_undo)
    val savedMessage = stringResource(R.string.recipe_saved)

    LaunchedEffect(selectedRecipeId) { detailViewModel.select(selectedRecipeId) }
    LaunchedEffect(savedRecipeId) {
        val recipeId = savedRecipeId ?: return@LaunchedEffect
        if (recipeId != selectedRecipeId) navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, recipeId)
        scope.launch { snackbarHostState.showSnackbar(savedMessage) }
        onSavedRecipeShown()
    }
    LaunchedEffect(shortcuts) {
        shortcuts.collect { shortcut ->
            if (shortcut == AppShortcut.Search) {
                if (listHidden) navigator.navigateBack(BackNavigationBehavior.PopUntilScaffoldValueChange)
                searchFocusRequester.requestFocus()
            }
        }
    }
    LaunchedEffect(detailViewModel) {
        detailViewModel.effects.collect { effect ->
            when (effect) {
                is RecipeDetailEffect.Deleted -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    navigator.navigateBack(BackNavigationBehavior.PopUntilCurrentDestinationChange)
                    launch {
                        val result = snackbarHostState.showSnackbar(
                            message = deletedMessage,
                            actionLabel = undoLabel,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            detailViewModel.onUndoDelete(effect.recipeId)
                        } else {
                            detailViewModel.onDeletionMessageDismissed(effect.recipeId)
                        }
                    }
                }
            }
        }
    }

    ScanHost(snackbarHostState) { startScan ->
        RecipePhotoHost(snackbarHostState, onEditPhoto) { openPhotos ->
            LaunchedEffect(photoRecipeId) {
                val recipeId = photoRecipeId ?: return@LaunchedEffect
                onPhotoRecipeShown()
                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, recipeId)
                openPhotos(recipeId)
            }
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = Color.Transparent,
                modifier = modifier,
            ) { padding ->
                SharedTransitionLayout(
                    modifier = Modifier
                        .padding(padding)
                        .consumeWindowInsets(padding),
                ) {
                    CompositionLocalProvider(LocalSharedTransitionScope provides takeIf { singlePane }) {
                        NavigableListDetailPaneScaffold(
                            navigator = navigator,
                            listPane = {
                                AnimatedPane(
                                    modifier = Modifier.preferredWidth(LIST_PANE_WIDTH_FRACTION),
                                    enterTransition = fadeIn(tween(SHORT_ANIMATION_MS)),
                                    exitTransition = fadeOut(tween(SHORT_ANIMATION_MS)),
                                    boundsAnimationSpec = tween(SHORT_ANIMATION_MS),
                                ) {
                                    CompositionLocalProvider(LocalPaneVisibilityScope provides this) {
                                        RecipeListPane(
                                            state = listState,
                                            selectedRecipeId = selectedRecipeId,
                                            onQueryChange = listViewModel::onQueryChange,
                                            onCategorySelected = listViewModel::onCategorySelected,
                                            onSourceTypeSelected = listViewModel::onSourceTypeSelected,
                                            onFavoritesOnlyToggled = listViewModel::onFavoritesOnlyToggled,
                                            onSortSelected = listViewModel::onSortSelected,
                                            onClearFilters = listViewModel::onClearFilters,
                                            onRetry = listViewModel::onRetry,
                                            onRecipeClick = { id ->
                                                scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, id) }
                                            },
                                            onFavoriteToggled = listViewModel::onFavoriteToggled,
                                            searchFocusRequester = searchFocusRequester,
                                            onNewRecipe = onNewRecipe,
                                        onScan = if (onNewRecipe == null) null else startScan,
                                            headerAction = headerAction,
                                        )
                                    }
                                }
                            },
                            detailPane = {
                                AnimatedPane(
                                    enterTransition = fadeIn(tween(SHORT_ANIMATION_MS)),
                                    exitTransition = fadeOut(tween(SHORT_ANIMATION_MS)),
                                    boundsAnimationSpec = tween(SHORT_ANIMATION_MS),
                                ) {
                                    CompositionLocalProvider(LocalPaneVisibilityScope provides this) {
                                        RecipeDetailPane(
                                            state = detailState,
                                            showBack = listHidden,
                                            onBack = { scope.launch { navigator.navigateBack() } },
                                            onIncreaseServings = detailViewModel::onIncreaseServings,
                                            onDecreaseServings = detailViewModel::onDecreaseServings,
                                            onIngredientToggled = detailViewModel::onIngredientToggled,
                                            onFavoriteToggled = detailViewModel::onFavoriteToggled,
                                            onDeleteConfirmed = detailViewModel::onDeleteConfirmed,
                                            onCook = { recipe -> onCook(recipe.id, recipe.servings) },
                                            onEdit = { recipe -> onEdit(recipe.id) },
                                        onImageClick = { recipe -> openPhotos(recipe.id) },
                                        )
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

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun scaffoldDirectiveWithoutAutoFocus(): PaneScaffoldDirective {
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    return PaneScaffoldDirective(
        maxHorizontalPartitions = directive.maxHorizontalPartitions,
        horizontalPartitionSpacerSize = directive.horizontalPartitionSpacerSize,
        maxVerticalPartitions = directive.maxVerticalPartitions,
        verticalPartitionSpacerSize = directive.verticalPartitionSpacerSize,
        defaultPanePreferredWidth = directive.defaultPanePreferredWidth,
        defaultPanePreferredHeight = directive.defaultPanePreferredHeight,
        excludedBounds = directive.excludedBounds,
        shouldAutoFocusCurrentDestination = false,
    )
}
