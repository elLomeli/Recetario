package com.example.recetario.core.data

import com.example.recetario.core.data.domain.InvalidRecipeException
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.domain.SearchQuerySanitizer
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.RecipeSummary
import com.example.recetario.core.data.model.StoredFile
import com.example.recetario.core.database.CookbookEntity
import com.example.recetario.core.database.CookbookRow
import com.example.recetario.core.database.FileRef
import com.example.recetario.core.database.IngredientEntity
import com.example.recetario.core.database.RecipeDao
import com.example.recetario.core.database.RecipeEntity
import com.example.recetario.core.database.RecipeSummaryRow
import com.example.recetario.core.database.RecipeWrite
import com.example.recetario.core.database.RecipeWithDetails
import com.example.recetario.core.database.ScanPageEntity
import com.example.recetario.core.database.StepEntity
import java.text.Normalizer
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomRecipeRepository @Inject constructor(
    private val dao: RecipeDao,
    private val fileStore: RecipeFileStore,
    private val clock: Clock,
) : RecipeRepository {

    override fun observeSummaries(filter: RecipeFilter, sort: RecipeSort): Flow<List<RecipeSummary>> =
        dao.observeSummaries(
            category = filter.category,
            sourceType = filter.sourceType,
            favoritesOnly = filter.favoritesOnly,
            match = SearchQuerySanitizer.toMatchQuery(filter.query),
            sort = sort.key,
        )
            .map { rows -> rows.map { it.toSummary() } }
            .distinctUntilChanged()

    override fun observeRecipe(id: Long): Flow<Recipe?> =
        dao.observeRecipe(id).map { it?.toRecipe() }.distinctUntilChanged()

    override suspend fun getRecipe(id: Long): Recipe? = dao.getRecipe(id)?.toRecipe()

    override suspend fun allRecipes(): List<Recipe> = dao.getAllRecipes().map { it.toRecipe() }

    override suspend fun replaceAll(recipes: List<Recipe>, cookbooks: List<Cookbook>) {
        val now = clock.instant()
        dao.replaceAll(
            recipes = recipes.map { prepare(it.copy(createdAt = it.createdAt ?: now, updatedAt = it.updatedAt ?: now)) },
            cookbooks = cookbooks.map { validated(it).toEntity() },
        )
    }

    override fun observeCookbooks(): Flow<List<Cookbook>> =
        dao.observeCookbooks().map { rows -> rows.map { it.toCookbook() } }.distinctUntilChanged()

    override fun observeBookRecipes(cookbookId: Long?, favoritesOnly: Boolean): Flow<List<Recipe>> =
        dao.observeBookRecipes(cookbookId, favoritesOnly).map { rows -> rows.map { it.toRecipe() } }.distinctUntilChanged()

    override suspend fun allCookbooks(): List<Cookbook> = dao.getCookbooks().map { it.toCookbook() }

    override suspend fun saveCookbook(cookbook: Cookbook): Long = dao.saveCookbook(validated(cookbook).toEntity())

    override suspend fun deleteCookbook(id: Long) = dao.deleteCookbook(id)

    override suspend fun setCookbooks(recipeId: Long, cookbookIds: Set<Long>) = dao.setCookbooks(recipeId, cookbookIds)

    private fun validated(cookbook: Cookbook): Cookbook {
        val name = cookbook.name.trim()
        require(name.isNotEmpty() && name.length <= Cookbook.MAX_NAME_LENGTH)
        return cookbook.copy(name = name)
    }

    override suspend fun save(recipe: Recipe): Long {
        val previous = if (recipe.id == 0L) null else dao.getRecipe(recipe.id)?.toRecipe()
        val now = clock.instant()
        val id = write(recipe.copy(createdAt = previous?.createdAt ?: now, updatedAt = now))
        if (previous != null) fileStore.delete(previous.fileNames - recipe.fileNames)
        return id
    }

    override suspend fun restore(recipe: Recipe): Long {
        val now = clock.instant()
        return write(recipe.copy(createdAt = recipe.createdAt ?: now, updatedAt = recipe.updatedAt ?: now))
    }

    override suspend fun setFavorite(id: Long, favorite: Boolean) {
        dao.setFavorite(id, favorite)
    }

    override suspend fun delete(id: Long): Recipe? {
        val snapshot = dao.getRecipe(id)?.toRecipe() ?: return null
        dao.deleteRecipe(id)
        return snapshot
    }

    override suspend fun purgeFiles(recipe: Recipe) {
        fileStore.delete(recipe.fileNames)
    }

    override suspend fun deleteOrphanFiles(): Int = fileStore.deleteOrphans(dao.referencedFileNames().toSet())

    private suspend fun write(recipe: Recipe): Long {
        val rows = prepare(recipe)
        return dao.saveRecipe(rows.recipe, rows.ingredients, rows.steps, rows.scanPages, rows.cookbookIds)
    }

    private fun prepare(recipe: Recipe): RecipeWrite {
        require(recipe.fileNames.all(RecipeFileStore::isValidName))
        val normalized = RecipeValidator.normalize(recipe)
        val errors = RecipeValidator.validate(normalized)
        if (errors.isNotEmpty()) throw InvalidRecipeException(errors)
        return RecipeWrite(
            recipe = normalized.toEntity(),
            ingredients = normalized.ingredients.map { it.toEntity() },
            steps = normalized.steps.map { StepEntity(recipeId = 0, position = 0, text = it) },
            scanPages = normalized.scanPages.map {
                ScanPageEntity(recipeId = null, jobId = null, position = 0, file = it.toFileRef())
            },
            cookbookIds = normalized.cookbookIds,
        )
    }
}

private val combiningMarks = Regex("\\p{Mn}+")

private fun sortKeyOf(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()

private fun Recipe.toEntity(): RecipeEntity = RecipeEntity(
    id = id,
    name = name,
    sortKey = sortKeyOf(name),
    category = category,
    servings = servings,
    prepMinutes = prepMinutes,
    cookMinutes = cookMinutes,
    notes = notes,
    origin = origin,
    sourceType = sourceType,
    favorite = favorite,
    image = image?.toFileRef(),
    originalImage = originalImage?.toFileRef(),
    createdAt = createdAt ?: Instant.EPOCH,
    updatedAt = updatedAt ?: Instant.EPOCH,
)

private fun Ingredient.toEntity(): IngredientEntity = IngredientEntity(
    recipeId = 0,
    position = 0,
    originalText = originalText,
    quantity = quantity,
    unit = unit,
    name = name,
)

private fun StoredFile.toFileRef(): FileRef = FileRef(name = name, sha256 = sha256, driveId = driveFileId)

private fun FileRef.toStoredFile(): StoredFile = StoredFile(name = name, sha256 = sha256, driveFileId = driveId)

private fun RecipeWithDetails.toRecipe(): Recipe = Recipe(
    id = recipe.id,
    name = recipe.name,
    category = recipe.category,
    servings = recipe.servings,
    prepMinutes = recipe.prepMinutes,
    cookMinutes = recipe.cookMinutes,
    ingredients = ingredients.sortedBy { it.position }.map {
        Ingredient(originalText = it.originalText, quantity = it.quantity, unit = it.unit, name = it.name)
    },
    steps = steps.sortedBy { it.position }.map { it.text },
    notes = recipe.notes,
    origin = recipe.origin,
    sourceType = recipe.sourceType,
    favorite = recipe.favorite,
    image = recipe.image?.toStoredFile(),
    originalImage = recipe.originalImage?.toStoredFile(),
    scanPages = scanPages.sortedBy { it.position }.map { it.file.toStoredFile() },
    createdAt = recipe.createdAt,
    updatedAt = recipe.updatedAt,
    cookbookIds = cookbookIds.toSet(),
)

private fun Cookbook.toEntity(): CookbookEntity = CookbookEntity(id = id, name = name, color = color.key, position = position)

private fun CookbookEntity.toCookbook(): Cookbook =
    Cookbook(id = id, name = name, color = CookbookColor.fromKey(color), position = position)

private fun CookbookRow.toCookbook(): Cookbook =
    Cookbook(id = id, name = name, color = CookbookColor.fromKey(color), position = position, recipeCount = recipeCount)

private fun RecipeSummaryRow.toSummary(): RecipeSummary = RecipeSummary(
    id = id,
    name = name,
    category = category,
    totalMinutes = totalMinutes,
    servings = servings,
    imageFileName = imageFileName,
    favorite = favorite,
    sourceType = sourceType,
)
