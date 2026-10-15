package com.example.recetario.core.data

import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.RecipeSummary
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRecipeRepository : RecipeRepository {

    private val recipes = MutableStateFlow<Map<Long, Recipe>>(emptyMap())
    private val cookbooks = MutableStateFlow(listOf(Cookbook(id = 1, name = Cookbook.DEFAULT_NAME)))
    private var nextId = 1L
    private var clockSeconds = 0L
    val purged = mutableListOf<Recipe>()

    fun add(recipe: Recipe): Recipe {
        val id = if (recipe.id == 0L) nextId++ else recipe.id
        val stored = recipe.copy(
            id = id,
            updatedAt = recipe.updatedAt ?: Instant.ofEpochSecond(++clockSeconds),
            cookbookIds = validCookbooks(recipe.cookbookIds),
        )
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

    override suspend fun replaceAll(recipes: List<Recipe>, cookbooks: List<Cookbook>) {
        this.cookbooks.value = cookbooks
        this.recipes.value = recipes.associate { it.id to it.copy(cookbookIds = validCookbooks(it.cookbookIds)) }
        nextId = (recipes.maxOfOrNull { it.id } ?: 0) + 1
    }

    override fun observeCookbooks(): Flow<List<Cookbook>> = combine(cookbooks, recipes) { books, all ->
        books.map { book -> book.copy(recipeCount = all.values.count { book.id in it.cookbookIds }) }
    }

    override fun observeBookRecipes(cookbookId: Long?, favoritesOnly: Boolean): Flow<List<Recipe>> = recipes.map { all ->
        all.values
            .filter { cookbookId == null || cookbookId in it.cookbookIds }
            .filter { !favoritesOnly || it.favorite }
            .sortedBy { it.name.lowercase() }
    }

    override suspend fun allCookbooks(): List<Cookbook> = cookbooks.value

    override suspend fun saveCookbook(cookbook: Cookbook): Long {
        val id = if (cookbook.id == 0L) (cookbooks.value.maxOfOrNull { it.id } ?: 0) + 1 else cookbook.id
        cookbooks.update { books -> books.filter { it.id != id } + cookbook.copy(id = id) }
        return id
    }

    override suspend fun deleteCookbook(id: Long) {
        cookbooks.update { books -> books.filter { it.id != id } }
        recipes.update { all -> all.mapValues { (_, recipe) -> recipe.copy(cookbookIds = validCookbooks(recipe.cookbookIds - id)) } }
    }

    override suspend fun setCookbooks(recipeId: Long, cookbookIds: Set<Long>) {
        recipes.update { all -> all[recipeId]?.let { all + (recipeId to it.copy(cookbookIds = validCookbooks(cookbookIds))) } ?: all }
    }

    private fun validCookbooks(ids: Set<Long>): Set<Long> {
        val existing = cookbooks.value.map { it.id }.toSet()
        return ids.filter { it in existing }.toSet().ifEmpty { setOf(defaultCookbookId()) }
    }

    private fun defaultCookbookId(): Long = cookbooks.value.firstOrNull()?.id
        ?: Cookbook(id = 1, name = Cookbook.DEFAULT_NAME).also { cookbooks.value = listOf(it) }.id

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
