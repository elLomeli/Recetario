package com.example.recetario.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.example.recetario.core.data.model.RecipeCategory
import java.io.File

const val SHORT_ANIMATION_MS = 300

val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalPaneVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

private val sharedImageBounds = BoundsTransform { _, _ -> tween(SHORT_ANIMATION_MS) }

data class SharedRecipeImageKey(val recipeId: Long)

@Composable
fun RecipeImage(
    image: File?,
    category: RecipeCategory,
    modifier: Modifier = Modifier,
    recipeId: Long? = null,
) {
    val transitionScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalPaneVisibilityScope.current
    val sharedModifier = if (recipeId != null && transitionScope != null && visibilityScope != null) {
        with(transitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(SharedRecipeImageKey(recipeId)),
                animatedVisibilityScope = visibilityScope,
                boundsTransform = sharedImageBounds,
            )
        }
    } else {
        Modifier
    }
    var failed by remember(image) { mutableStateOf(false) }
    if (image == null || failed) {
        CategoryArt(category = category, modifier = modifier.then(sharedModifier))
    } else {
        AsyncImage(
            model = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { failed = true },
            modifier = modifier
                .then(sharedModifier)
                .background(category.containerColor),
        )
    }
}
