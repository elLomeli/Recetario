package com.example.recetario

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.debug.DebugToolsButton
import com.example.recetario.feature.detail.CookingModeScreen
import com.example.recetario.feature.list.RecipesScreen
import kotlinx.serialization.Serializable

@Serializable
data object RecipesRoute

@Serializable
data object FavoritesRoute

@Serializable
data class CookingRoute(val recipeId: Long, val servings: Int? = null)

private enum class TopLevelDestination(
    val route: Any,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    @param:StringRes val label: Int,
) {
    Recipes(RecipesRoute, R.drawable.ic_menu_book, R.drawable.ic_menu_book, R.string.nav_recipes),
    Favorites(FavoritesRoute, R.drawable.ic_favorite, R.drawable.ic_favorite_filled, R.string.nav_favorites),
}

@Composable
fun RecetarioApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val destination = currentEntry?.destination
    val fullScreen = destination?.hasRoute(CookingRoute::class) == true
    val suiteType = if (fullScreen) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    }
    val openCooking = { recipeId: Long, servings: Int? -> navController.navigate(CookingRoute(recipeId, servings)) }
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
                    RecipesScreen(favoritesTab = false, onCook = openCooking, headerAction = { DebugToolsButton() })
                }
                composable<FavoritesRoute> {
                    RecipesScreen(favoritesTab = true, onCook = openCooking)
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

private fun NavController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
