package com.example.recetario.core.data

import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.RecipeSummary
import kotlinx.coroutines.flow.Flow

interface RecipeRepository {

    fun observeSummaries(filter: RecipeFilter, sort: RecipeSort): Flow<List<RecipeSummary>>

    fun observeRecipe(id: Long): Flow<Recipe?>

    suspend fun getRecipe(id: Long): Recipe?

    suspend fun allRecipes(): List<Recipe>

    suspend fun replaceAll(recipes: List<Recipe>)

    suspend fun save(recipe: Recipe): Long

    suspend fun restore(recipe: Recipe): Long

    suspend fun setFavorite(id: Long, favorite: Boolean)

    suspend fun delete(id: Long): Recipe?

    suspend fun purgeFiles(recipe: Recipe)

    suspend fun deleteOrphanFiles(): Int
}
