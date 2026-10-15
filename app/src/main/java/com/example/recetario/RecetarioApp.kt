package com.example.recetario

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.recetario.core.ui.AppShortcut
import com.example.recetario.core.ui.LocalAppShortcuts
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.debug.DebugToolsButton
import com.example.recetario.feature.book.BookScreen
import com.example.recetario.feature.book.ShelfScreen
import com.example.recetario.feature.detail.CookingModeScreen
import com.example.recetario.feature.detail.RecipeScreen
import com.example.recetario.feature.edit.EditRecipeScreen
import com.example.recetario.feature.photo.PhotoEditorScreen
import com.example.recetario.feature.review.ReviewInboxScreen
import com.example.recetario.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
data object RecipesRoute

@Serializable
data object FavoritesRoute

@Serializable
data class CookingRoute(val recipeId: Long, val servings: Int? = null)

@Serializable
data object ReviewInboxRoute

@Serializable
data object SettingsRoute

@Serializable
data class PhotoEditorRoute(val recipeId: Long)

@Serializable
data class EditRecipeRoute(val recipeId: Long? = null, val scanJobId: Long? = null, val cookbookId: Long? = null)

@Serializable
data class BookRoute(val cookbookId: Long)

@Serializable
data class RecipeRoute(val recipeId: Long, val openPhotos: Boolean = false)

private const val SAVED_RECIPE_KEY = "saved_recipe_id"
private const val PHOTOS_OPENED_KEY = "photos_opened"

private enum class TopLevelDestination(
    val route: Any,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    @param:StringRes val label: Int,
) {
    Recipes(RecipesRoute, R.drawable.ic_menu_book, R.drawable.ic_menu_book, R.string.nav_recipes),
    Favorites(FavoritesRoute, R.drawable.ic_favorite, R.drawable.ic_favorite_filled, R.string.nav_favorites),
    Review(ReviewInboxRoute, R.drawable.ic_inbox, R.drawable.ic_inbox, R.string.nav_review),
    Settings(SettingsRoute, R.drawable.ic_settings, R.drawable.ic_settings, R.string.nav_settings),
}

@Composable
fun RecetarioApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val appViewModel = hiltViewModel<RecetarioAppViewModel>()
    val inboxCount by appViewModel.inboxCount.collectAsStateWithLifecycle()
    val currentEntry by navController.currentBackStackEntryAsState()
    val destination = currentEntry?.destination
    val fullScreen = listOf(
        CookingRoute::class,
        EditRecipeRoute::class,
        PhotoEditorRoute::class,
        BookRoute::class,
        RecipeRoute::class,
    )
        .any { destination?.hasRoute(it) == true }
    val onTopLevel = TopLevelDestination.entries.any { destination?.hasRoute(it.route::class) == true }
    val suiteType = if (fullScreen) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    }
    val openCooking = { recipeId: Long, servings: Int? -> navController.navigate(CookingRoute(recipeId, servings)) }
    val openEditor = { recipeId: Long? -> navController.navigate(EditRecipeRoute(recipeId)) }
    val openPhotoEditor = { recipeId: Long -> navController.navigate(PhotoEditorRoute(recipeId)) }
    val openRecipe = { recipeId: Long -> navController.navigate(RecipeRoute(recipeId)) }
    val addPhoto = { recipeId: Long -> navController.navigate(RecipeRoute(recipeId, openPhotos = true)) }
    val shortcuts = LocalAppShortcuts.current
    val canCreate by rememberUpdatedState(onTopLevel)
    LaunchedEffect(shortcuts) {
        shortcuts.collect { shortcut ->
            if (shortcut == AppShortcut.NewRecipe && canCreate) openEditor(null)
        }
    }
    PaperSurface(modifier = modifier) {
        NavigationSuiteScaffold(
            navigationItems = {
                TopLevelDestination.entries.forEach { topLevel ->
                    val selected = destination?.hasRoute(topLevel.route::class) == true
                    NavigationSuiteItem(
                        selected = selected,
                        onClick = { navController.navigateToTopLevel(topLevel.route) },
                        icon = {
                            Icon(
                                painter = painterResource(if (selected) topLevel.selectedIcon else topLevel.icon),
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(topLevel.label)) },
                        badge = if (topLevel == TopLevelDestination.Review && inboxCount > 0) {
                            { Badge { Text(inboxCount.toString()) } }
                        } else {
                            null
                        },
                        navigationSuiteType = suiteType,
                    )
                }
            },
            navigationSuiteType = suiteType,
            navigationSuiteColors = NavigationSuiteDefaults.colors(navigationRailContainerColor = Color.Transparent),
            containerColor = Color.Transparent,
        ) {
            NavHost(navController = navController, startDestination = RecipesRoute) {
                composable<RecipesRoute> {
                    ShelfScreen(
                        onOpen = { cookbookId -> navController.navigate(BookRoute(cookbookId)) },
                        headerAction = { DebugToolsButton() },
                    )
                }
                composable<BookRoute> { entry ->
                    val cookbookId = entry.toRoute<BookRoute>().cookbookId
                    val savedRecipeId by entry.savedRecipeId()
                    BookScreen(
                        cookbookId = cookbookId,
                        onOpenRecipe = openRecipe,
                        onBack = { navController.popBackStack() },
                        onNewRecipe = { navController.navigate(EditRecipeRoute(cookbookId = cookbookId)) },
                        savedRecipeId = savedRecipeId,
                        onSavedRecipeShown = { entry.savedStateHandle[SAVED_RECIPE_KEY] = null },
                    )
                }
                composable<FavoritesRoute> {
                    BookScreen(cookbookId = null, onOpenRecipe = openRecipe)
                }
                composable<RecipeRoute> { entry ->
                    val route = entry.toRoute<RecipeRoute>()
                    val savedRecipeId by entry.savedRecipeId()
                    val photosOpened by entry.savedStateHandle.getStateFlow(PHOTOS_OPENED_KEY, false)
                        .collectAsStateWithLifecycle()
                    RecipeScreen(
                        recipeId = route.recipeId,
                        onClose = { navController.popBackStack() },
                        onCook = openCooking,
                        onEdit = openEditor,
                        onEditPhoto = openPhotoEditor,
                        openPhotos = route.openPhotos && !photosOpened,
                        onPhotosOpened = { entry.savedStateHandle[PHOTOS_OPENED_KEY] = true },
                        savedRecipeId = savedRecipeId,
                        onSavedRecipeShown = { entry.savedStateHandle[SAVED_RECIPE_KEY] = null },
                    )
                }
                composable<ReviewInboxRoute> { entry ->
                    val savedRecipeId by entry.savedRecipeId()
                    ReviewInboxScreen(
                        onReview = { jobId -> navController.navigate(EditRecipeRoute(scanJobId = jobId)) },
                        onAddPhoto = addPhoto,
                        savedRecipeId = savedRecipeId,
                        onSavedRecipeShown = { entry.savedStateHandle[SAVED_RECIPE_KEY] = null },
                    )
                }
                composable<SettingsRoute> {
                    SettingsScreen()
                }
                composable<EditRecipeRoute> { entry ->
                    val route = entry.toRoute<EditRecipeRoute>()
                    EditRecipeScreen(
                        recipeId = route.recipeId,
                        scanJobId = route.scanJobId,
                        cookbookId = route.cookbookId,
                        onClose = { navController.popBackStack() },
                        onSaved = { recipeId ->
                            navController.previousBackStackEntry?.savedStateHandle?.set(SAVED_RECIPE_KEY, recipeId)
                            navController.popBackStack()
                        },
                    )
                }
                composable<PhotoEditorRoute> { entry ->
                    PhotoEditorScreen(
                        recipeId = entry.toRoute<PhotoEditorRoute>().recipeId,
                        onClose = { navController.popBackStack() },
                    )
                }
                composable<CookingRoute> { entry ->
                    val route = entry.toRoute<CookingRoute>()
                    CookingModeScreen(
                        recipeId = route.recipeId,
                        servings = route.servings,
                        onClose = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun NavBackStackEntry.savedRecipeId() =
    savedStateHandle.getStateFlow<Long?>(SAVED_RECIPE_KEY, null).collectAsStateWithLifecycle()

private fun NavController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
