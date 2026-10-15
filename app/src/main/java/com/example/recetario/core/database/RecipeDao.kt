package com.example.recetario.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import kotlinx.coroutines.flow.Flow

data class RecipeWrite(
    val recipe: RecipeEntity,
    val ingredients: List<IngredientEntity>,
    val steps: List<StepEntity>,
    val scanPages: List<ScanPageEntity>,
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
        return id
    }

    @Transaction
    suspend fun replaceAll(recipes: List<RecipeWrite>) {
        deleteAllSearchEntries()
        deleteAllRecipeRows()
        recipes.forEach { saveRecipe(it.recipe, it.ingredients, it.steps, it.scanPages) }
    }

    @Transaction
    suspend fun deleteRecipe(recipeId: Long): Boolean {
        deleteSearchEntry(recipeId)
        return deleteRecipeRow(recipeId) > 0
    }
}
