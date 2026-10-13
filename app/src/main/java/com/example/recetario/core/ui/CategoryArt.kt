package com.example.recetario.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.example.recetario.R
import com.example.recetario.core.data.model.RecipeCategory

private const val ILLUSTRATION_FRACTION = 0.7f

@get:StringRes
val RecipeCategory.labelRes: Int
    get() = when (this) {
        RecipeCategory.Breakfast -> R.string.category_breakfast
        RecipeCategory.Lunch -> R.string.category_lunch
        RecipeCategory.Dinner -> R.string.category_dinner
        RecipeCategory.Dessert -> R.string.category_dessert
        RecipeCategory.Drink -> R.string.category_drink
        RecipeCategory.Other -> R.string.category_other
    }

@get:DrawableRes
val RecipeCategory.illustrationRes: Int
    get() = when (this) {
        RecipeCategory.Breakfast -> R.drawable.illustration_breakfast
        RecipeCategory.Lunch -> R.drawable.illustration_lunch
        RecipeCategory.Dinner -> R.drawable.illustration_dinner
        RecipeCategory.Dessert -> R.drawable.illustration_dessert
        RecipeCategory.Drink -> R.drawable.illustration_drink
        RecipeCategory.Other -> R.drawable.illustration_other
    }

val RecipeCategory.containerColor: Color
    @Composable
    @ReadOnlyComposable
    get() = when (this) {
        RecipeCategory.Breakfast, RecipeCategory.Drink -> MaterialTheme.colorScheme.tertiaryContainer
        RecipeCategory.Lunch, RecipeCategory.Other -> MaterialTheme.colorScheme.secondaryContainer
        RecipeCategory.Dinner, RecipeCategory.Dessert -> MaterialTheme.colorScheme.primaryContainer
    }

val RecipeCategory.onContainerColor: Color
    @Composable
    @ReadOnlyComposable
    get() = when (this) {
        RecipeCategory.Breakfast, RecipeCategory.Drink -> MaterialTheme.colorScheme.onTertiaryContainer
        RecipeCategory.Lunch, RecipeCategory.Other -> MaterialTheme.colorScheme.onSecondaryContainer
        RecipeCategory.Dinner, RecipeCategory.Dessert -> MaterialTheme.colorScheme.onPrimaryContainer
    }

@Composable
fun CategoryArt(category: RecipeCategory, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(category.containerColor), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(category.illustrationRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(ILLUSTRATION_FRACTION),
        )
    }
}
