package com.example.recetario.core.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.example.recetario.core.data.model.RecipeCategory
import java.io.File

@Composable
fun RecipeImage(image: File?, category: RecipeCategory, modifier: Modifier = Modifier) {
    var failed by remember(image) { mutableStateOf(false) }
    if (image == null || failed) {
        CategoryArt(category = category, modifier = modifier)
    } else {
        AsyncImage(
            model = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { failed = true },
            modifier = modifier.background(category.containerColor),
        )
    }
}
