package com.example.recetario.core.data

import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.RecipeSummary
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRecipeRepository : RecipeRepository {

    private val recipes = MutableStateFlow<Map<Long, Recipe>>(emptyMap())
    private var nextId = 1L
    private var clockSeconds = 0L
    val purged = mutableListOf<Recipe>()

    fun add(recipe: Recipe): Recipe {
        val id = if (recipe.id == 0L) nextId++ else recipe.id
        val stored = recipe.copy(id = id, updatedAt = recipe.updatedAt ?: Instant.ofEpochSecond(++clockSeconds))
        recipes.update { it + (id to stored) }
        return stored
    }

    fun recipe(id: Long): Recipe? = recipes.value[id]

    override fun observeSummaries(filter: RecipeFilter, sort: RecipeSort): Flow<List<RecipeSummary>> =
        recipes.map { all ->
            all.values
                .filter { recipe -> filter.category == null || recipe.category == filter.category }
                .filter { recipe -> filter.sourceType == null || recipe.sourceType == filter.sourceType }
                .filter { recipe -> !filter.favoritesOnly || recipe.favorite }
                .filter { recipe -> filter.query.isBlank() || recipe.matches(filter.query.trim()) }
                .sortedWith(comparatorFor(sort))
                .map { it.toSummary() }
        }

    override fun observeRecipe(id: Long): Flow<Recipe?> = recipes.map { it[id] }

    override suspend fun getRecipe(id: Long): Recipe? = recipes.value[id]

    override suspend fun allRecipes(): List<Recipe> = recipes.value.values.sortedBy { it.id }

    override suspend fun replaceAll(recipes: List<Recipe>) {
        this.recipes.value = recipes.associateBy { it.id }
        nextId = (recipes.maxOfOrNull { it.id } ?: 0) + 1
    }

    override suspend fun save(recipe: Recipe): Long = add(recipe.copy(updatedAt = null)).id

    override suspend fun restore(recipe: Recipe): Long = add(recipe).id

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        recipes.update { all -> all[id]?.let { all + (id to it.copy(favorite = favorite)) } ?: all }
    }

    override suspend fun delete(id: Long): Recipe? {
        val recipe = recipes.value[id] ?: return null
        recipes.update { it - id }
        return recipe
    }

    override suspend fun purgeFiles(recipe: Recipe) {
        purged += recipe
    }

    override suspend fun deleteOrphanFiles(): Int = 0

    private fun Recipe.matches(query: String): Boolean =
        name.contains(query, ignoreCase = true) || ingredients.any { it.originalText.contains(query, ignoreCase = true) }

    private fun Recipe.totalMinutes(): Int? =
        if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0)

    private fun comparatorFor(sort: RecipeSort): Comparator<Recipe> = when (sort) {
        RecipeSort.Recent -> compareByDescending { it.updatedAt }
        RecipeSort.Name -> compareBy { it.name.lowercase() }
        RecipeSort.TotalTime -> compareBy<Recipe, Int?>(nullsLast()) { it.totalMinutes() }
    }

    private fun Recipe.toSummary() = RecipeSummary(
        id = id,
        name = name,
        category = category,
        totalMinutes = totalMinutes(),
        servings = servings,
        imageFileName = image?.name,
        favorite = favorite,
        sourceType = sourceType,
    )
}
