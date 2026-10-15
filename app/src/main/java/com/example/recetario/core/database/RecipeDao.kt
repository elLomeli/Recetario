package com.example.recetario.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import kotlinx.coroutines.flow.Flow

data class RecipeWrite(
    val recipe: RecipeEntity,
    val ingredients: List<IngredientEntity>,
    val steps: List<StepEntity>,
    val scanPages: List<ScanPageEntity>,
    val cookbookIds: Set<Long>,
)

@Dao
interface RecipeDao {

    @Query(
        """
        SELECT id, name, category, servings, favorite,
            image_name AS imageFileName,
            source_type AS sourceType,
            CASE WHEN prep_minutes IS NULL AND cook_minutes IS NULL THEN NULL
                ELSE IFNULL(prep_minutes, 0) + IFNULL(cook_minutes, 0) END AS totalMinutes
        FROM recipes
        WHERE (:category IS NULL OR category = :category)
            AND (:sourceType IS NULL OR source_type = :sourceType)
            AND (:favoritesOnly = 0 OR favorite = 1)
            AND (:match IS NULL OR id IN (SELECT rowid FROM recipes_fts WHERE recipes_fts MATCH :match))
        ORDER BY
            CASE WHEN :sort = 'recent' THEN updated_at END DESC,
            CASE WHEN :sort = 'time' THEN totalMinutes IS NULL END ASC,
            CASE WHEN :sort = 'time' THEN totalMinutes END ASC,
            sort_key ASC,
            id ASC
        """,
    )
    fun observeSummaries(
        category: RecipeCategory?,
        sourceType: SourceType?,
        favoritesOnly: Boolean,
        match: String?,
        sort: String,
    ): Flow<List<RecipeSummaryRow>>

    @Transaction
    @Query(
        """
        SELECT * FROM recipes
        WHERE (:cookbookId IS NULL OR id IN (SELECT recipe_id FROM cookbook_recipes WHERE cookbook_id = :cookbookId))
            AND (:favoritesOnly = 0 OR favorite = 1)
        ORDER BY sort_key ASC, id ASC
        """,
    )
    fun observeBookRecipes(cookbookId: Long?, favoritesOnly: Boolean): Flow<List<RecipeWithDetails>>

    @Query(
        """
        SELECT cookbooks.id, cookbooks.name, cookbooks.color, cookbooks.position,
            COUNT(cookbook_recipes.recipe_id) AS recipeCount
        FROM cookbooks LEFT JOIN cookbook_recipes ON cookbook_recipes.cookbook_id = cookbooks.id
        GROUP BY cookbooks.id
        ORDER BY cookbooks.position ASC, cookbooks.id ASC
        """,
    )
    fun observeCookbooks(): Flow<List<CookbookRow>>

    @Query("SELECT * FROM cookbooks ORDER BY position ASC, id ASC")
    suspend fun getCookbooks(): List<CookbookEntity>

    @Query("SELECT id FROM cookbooks ORDER BY position ASC, id ASC LIMIT 1")
    suspend fun firstCookbookId(): Long?

    @Query("SELECT IFNULL(MAX(position) + 1, 0) FROM cookbooks")
    suspend fun nextCookbookPosition(): Int

    @Query("SELECT id FROM cookbooks WHERE id IN (:ids)")
    suspend fun existingCookbookIds(ids: Set<Long>): List<Long>

    @Insert
    suspend fun insertCookbook(cookbook: CookbookEntity): Long

    @Update
    suspend fun updateCookbook(cookbook: CookbookEntity): Int

    @Query("DELETE FROM cookbooks WHERE id = :id")
    suspend fun deleteCookbookRow(id: Long)

    @Query("DELETE FROM cookbooks")
    suspend fun deleteAllCookbooks()

    @Query("DELETE FROM cookbook_recipes WHERE recipe_id = :recipeId")
    suspend fun deleteMemberships(recipeId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemberships(memberships: List<CookbookRecipeEntity>)

    @Query(
        """
        INSERT INTO cookbook_recipes (cookbook_id, recipe_id)
        SELECT :cookbookId, id FROM recipes WHERE id NOT IN (SELECT recipe_id FROM cookbook_recipes)
        """,
    )
    suspend fun adoptOrphanRecipes(cookbookId: Long)

    @Transaction
    suspend fun defaultCookbookId(): Long = firstCookbookId()
        ?: insertCookbook(CookbookEntity(name = Cookbook.DEFAULT_NAME, color = CookbookColor.Burgundy.key, position = 0))

    @Transaction
    suspend fun saveCookbook(cookbook: CookbookEntity): Long =
        if (cookbook.id == 0L) {
            insertCookbook(cookbook.copy(position = nextCookbookPosition()))
        } else {
            updateCookbook(cookbook)
            cookbook.id
        }

    @Transaction
    suspend fun deleteCookbook(id: Long) {
        deleteCookbookRow(id)
        adoptOrphanRecipes(defaultCookbookId())
    }

    @Transaction
    suspend fun setCookbooks(recipeId: Long, cookbookIds: Set<Long>) {
        deleteMemberships(recipeId)
        val targets = existingCookbookIds(cookbookIds).ifEmpty { listOf(defaultCookbookId()) }
        insertMemberships(targets.map { CookbookRecipeEntity(it, recipeId) })
    }

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeRecipe(id: Long): Flow<RecipeWithDetails?>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun getRecipe(id: Long): RecipeWithDetails?

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY id")
    suspend fun getAllRecipes(): List<RecipeWithDetails>

    @Query(
        """
        SELECT image_name FROM recipes WHERE image_name IS NOT NULL
        UNION SELECT original_image_name FROM recipes WHERE original_image_name IS NOT NULL
        UNION SELECT file_name FROM scan_pages
        """,
    )
    suspend fun referencedFileNames(): List<String>

    @Query("UPDATE recipes SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Insert
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity): Int

    @Insert
    suspend fun insertIngredients(ingredients: List<IngredientEntity>)

    @Insert
    suspend fun insertSteps(steps: List<StepEntity>)

    @Insert
    suspend fun insertScanPages(pages: List<ScanPageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchEntry(entry: RecipeFtsEntity)

    @Query("DELETE FROM ingredients WHERE recipe_id = :recipeId")
    suspend fun deleteIngredients(recipeId: Long)

    @Query("DELETE FROM steps WHERE recipe_id = :recipeId")
    suspend fun deleteSteps(recipeId: Long)

    @Query("DELETE FROM scan_pages WHERE recipe_id = :recipeId")
    suspend fun deleteRecipeScanPages(recipeId: Long)

    @Query("DELETE FROM recipes_fts WHERE rowid = :recipeId")
    suspend fun deleteSearchEntry(recipeId: Long)

    @Query("DELETE FROM recipes WHERE id = :recipeId")
    suspend fun deleteRecipeRow(recipeId: Long): Int

    @Query("DELETE FROM recipes")
    suspend fun deleteAllRecipeRows()

    @Query("DELETE FROM recipes_fts")
    suspend fun deleteAllSearchEntries()

    @Transaction
    suspend fun saveRecipe(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>,
        steps: List<StepEntity>,
        scanPages: List<ScanPageEntity>,
        cookbookIds: Set<Long>,
    ): Long {
        val id = when {
            recipe.id == 0L -> insertRecipe(recipe)
            updateRecipe(recipe) == 0 -> insertRecipe(recipe)
            else -> recipe.id
        }
        deleteIngredients(id)
        deleteSteps(id)
        deleteRecipeScanPages(id)
        insertIngredients(ingredients.mapIndexed { index, item -> item.copy(id = 0, recipeId = id, position = index) })
        insertSteps(steps.mapIndexed { index, item -> item.copy(id = 0, recipeId = id, position = index) })
        insertScanPages(
            scanPages.mapIndexed { index, page -> page.copy(id = 0, recipeId = id, jobId = null, position = index) },
        )
        upsertSearchEntry(
            RecipeFtsEntity(
                rowId = id,
                name = recipe.name,
                ingredients = ingredients.joinToString("\n") { listOfNotNull(it.originalText, it.name).joinToString(" ") },
            ),
        )
        setCookbooks(id, cookbookIds)
        return id
    }

    @Transaction
    suspend fun replaceAll(recipes: List<RecipeWrite>, cookbooks: List<CookbookEntity>) {
        deleteAllSearchEntries()
        deleteAllRecipeRows()
        deleteAllCookbooks()
        cookbooks.forEach { insertCookbook(it) }
        recipes.forEach { saveRecipe(it.recipe, it.ingredients, it.steps, it.scanPages, it.cookbookIds) }
    }

    @Transaction
    suspend fun deleteRecipe(recipeId: Long): Boolean {
        deleteSearchEntry(recipeId)
        return deleteRecipeRow(recipeId) > 0
    }
}
