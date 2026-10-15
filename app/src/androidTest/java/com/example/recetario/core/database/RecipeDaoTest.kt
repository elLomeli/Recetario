package com.example.recetario.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.recetario.core.data.domain.SearchQuerySanitizer
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeDaoTest {

    private lateinit var database: RecetarioDatabase
    private lateinit var dao: RecipeDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RecetarioDatabase::class.java,
        ).build()
        dao = database.recipeDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun recipe(
        name: String,
        category: RecipeCategory = RecipeCategory.Other,
        sourceType: SourceType = SourceType.Manual,
        favorite: Boolean = false,
        prepMinutes: Int? = null,
        cookMinutes: Int? = null,
        updatedAt: Long = 0,
        image: String? = null,
    ) = RecipeEntity(
        name = name,
        sortKey = name.lowercase(),
        category = category,
        servings = null,
        prepMinutes = prepMinutes,
        cookMinutes = cookMinutes,
        notes = "",
        origin = "",
        sourceType = sourceType,
        favorite = favorite,
        image = image?.let { FileRef(it, "hash", null) },
        originalImage = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.ofEpochSecond(updatedAt),
    )

    private suspend fun save(
        recipe: RecipeEntity,
        ingredients: List<String> = emptyList(),
        steps: List<String> = emptyList(),
        pages: List<String> = emptyList(),
        cookbookIds: Set<Long> = emptySet(),
    ): Long = dao.saveRecipe(
        recipe = recipe,
        ingredients = ingredients.map {
            IngredientEntity(recipeId = 0, position = 0, originalText = it, quantity = null, unit = null, name = null)
        },
        steps = steps.map { StepEntity(recipeId = 0, position = 0, text = it) },
        scanPages = pages.map { ScanPageEntity(recipeId = null, jobId = null, position = 0, file = FileRef(it, "hash", null)) },
        cookbookIds = cookbookIds,
    )

    private suspend fun cookbook(name: String): Long =
        dao.saveCookbook(CookbookEntity(name = name, color = "vino", position = 0))

    private suspend fun bookNames(cookbookId: Long?, favoritesOnly: Boolean = false): List<String> =
        dao.observeBookRecipes(cookbookId, favoritesOnly).first().map { it.recipe.name }

    private suspend fun names(
        query: String = "",
        category: RecipeCategory? = null,
        sourceType: SourceType? = null,
        favoritesOnly: Boolean = false,
        sort: RecipeSort = RecipeSort.Name,
    ): List<String> = dao.observeSummaries(
        category = category,
        sourceType = sourceType,
        favoritesOnly = favoritesOnly,
        match = SearchQuerySanitizer.toMatchQuery(query),
        sort = sort.key,
    ).first().map { it.name }

    private fun count(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test
    fun savedRecipeIsReadBackWithChildrenInOrder() = runTest {
        val id = save(
            recipe("Flan"),
            ingredients = listOf("leche", "huevos", "azúcar"),
            steps = listOf("Batir", "Hornear"),
            pages = listOf("a.jpg", "b.jpg"),
        )

        val saved = checkNotNull(dao.getRecipe(id))

        assertEquals(listOf("leche", "huevos", "azúcar"), saved.ingredients.sortedBy { it.position }.map { it.originalText })
        assertEquals(listOf(0, 1, 2), saved.ingredients.map { it.position }.sorted())
        assertEquals(listOf("Batir", "Hornear"), saved.steps.sortedBy { it.position }.map { it.text })
        assertEquals(listOf("a.jpg", "b.jpg"), saved.scanPages.sortedBy { it.position }.map { it.file.name })
    }

    @Test
    fun savingAgainReplacesChildrenAndSearchText() = runTest {
        val id = save(recipe("Flan"), ingredients = listOf("leche condensada"), steps = listOf("Batir"))

        save(recipe("Flan napolitano").copy(id = id), ingredients = listOf("queso crema"), steps = listOf("Licuar", "Hornear"))

        val saved = checkNotNull(dao.getRecipe(id))
        assertEquals("Flan napolitano", saved.recipe.name)
        assertEquals(listOf("queso crema"), saved.ingredients.map { it.originalText })
        assertEquals(2, saved.steps.size)
        assertEquals(1, count("recipes"))
        assertEquals(1, count("recipes_fts"))
        assertEquals(emptyList<String>(), names("leche"))
        assertEquals(listOf("Flan napolitano"), names("queso"))
    }

    @Test
    fun deletingCascadesToChildrenAndSearchEntry() = runTest {
        val id = save(recipe("Flan"), ingredients = listOf("leche"), steps = listOf("Batir"), pages = listOf("a.jpg"))

        assertTrue(dao.deleteRecipe(id))

        listOf("recipes", "ingredients", "steps", "scan_pages", "recipes_fts").forEach { assertEquals(it, 0, count(it)) }
        assertNull(dao.getRecipe(id))
        assertFalse(dao.deleteRecipe(id))
    }

    @Test
    fun searchMatchesNamesAndIngredientsIgnoringAccentsAndCase() = runTest {
        save(recipe("Pastel de piña"), ingredients = listOf("1 taza de azúcar", "harina"))
        save(recipe("Arroz con leche"), ingredients = listOf("arroz", "leche", "canela"))
        save(recipe("Café de olla"), ingredients = listOf("piloncillo", "canela en raja"))

        assertEquals(listOf("Pastel de piña"), names("pina"))
        assertEquals(listOf("Pastel de piña"), names("AZUCAR"))
        assertEquals(listOf("Arroz con leche", "Café de olla"), names("canela"))
        assertEquals(listOf("Café de olla"), names("cafe pilon"))
        assertEquals(listOf("Arroz con leche", "Café de olla", "Pastel de piña"), names(""))
        assertEquals(emptyList<String>(), names("chocolate"))
    }

    @Test
    fun malformedSearchesNeverThrow() = runTest {
        save(recipe("Flan"), ingredients = listOf("leche"))

        listOf("\"", "\"flan", "OR", "AND NOT", "*", "flan*", "-leche", "NEAR(", "(((", "'; DROP TABLE recipes; --", "名前", "😀")
            .forEach { names(it) }

        assertEquals(1, count("recipes"))
    }

    @Test
    fun filtersCombineWithSearch() = runTest {
        save(recipe("Flan", RecipeCategory.Dessert, SourceType.Digitized, favorite = true), ingredients = listOf("leche"))
        save(recipe("Pastel", RecipeCategory.Dessert), ingredients = listOf("leche"))
        save(recipe("Licuado", RecipeCategory.Drink, favorite = true), ingredients = listOf("leche"))

        assertEquals(listOf("Flan", "Pastel"), names(category = RecipeCategory.Dessert))
        assertEquals(listOf("Flan"), names(sourceType = SourceType.Digitized))
        assertEquals(listOf("Flan", "Licuado"), names(favoritesOnly = true))
        assertEquals(listOf("Licuado"), names("leche", category = RecipeCategory.Drink, favoritesOnly = true))
    }

    @Test
    fun sortsByRecentNameAndTotalTimeWithUnknownTimesLast() = runTest {
        save(recipe("Birria", prepMinutes = 60, cookMinutes = 240, updatedAt = 1))
        save(recipe("Agua fresca", prepMinutes = 10, updatedAt = 3))
        save(recipe("Caldo", updatedAt = 2))
        save(recipe("Elote", cookMinutes = 30, updatedAt = 4))

        assertEquals(listOf("Elote", "Agua fresca", "Caldo", "Birria"), names(sort = RecipeSort.Recent))
        assertEquals(listOf("Agua fresca", "Birria", "Caldo", "Elote"), names(sort = RecipeSort.Name))
        assertEquals(listOf("Agua fresca", "Elote", "Birria", "Caldo"), names(sort = RecipeSort.TotalTime))
    }

    @Test
    fun summaryProjectionCarriesTheCardFields() = runTest {
        val id = save(
            recipe("Flan", RecipeCategory.Dessert, SourceType.Digitized, favorite = true, prepMinutes = 20, image = "img.webp")
                .copy(servings = 8),
        )

        val summary = dao.observeSummaries(null, null, false, null, RecipeSort.Name.key).first().single()

        assertEquals(
            RecipeSummaryRow(id, "Flan", RecipeCategory.Dessert, 20, 8, "img.webp", true, SourceType.Digitized),
            summary,
        )
    }

    @Test
    fun referencedFileNamesIncludeImagesOriginalsAndScanPages() = runTest {
        save(recipe("Flan", image = "a.webp").copy(originalImage = FileRef("b.webp", "hash", null)), pages = listOf("c.jpg"))
        save(recipe("Pastel"))

        assertEquals(setOf("a.webp", "b.webp", "c.jpg"), dao.referencedFileNames().toSet())
    }

    @Test
    fun aRecipeWithoutCookbooksGoesToTheFirstOne() = runTest {
        val id = save(recipe("Flan"))

        val books = dao.observeCookbooks().first()
        assertEquals(listOf("Mi recetario"), books.map { it.name })
        assertEquals(listOf(books.single().id), dao.getRecipe(id)?.cookbookIds)
        assertEquals(1, books.single().recipeCount)
    }

    @Test
    fun aRecipeCanLiveInSeveralCookbooks() = runTest {
        val home = cookbook("Mi recetario")
        val desserts = cookbook("Postres")
        save(recipe("Flan", favorite = true), cookbookIds = setOf(home, desserts))
        save(recipe("Arroz"), cookbookIds = setOf(home))

        assertEquals(listOf("Arroz", "Flan"), bookNames(home))
        assertEquals(listOf("Flan"), bookNames(desserts))
        assertEquals(listOf("Flan"), bookNames(null, favoritesOnly = true))
        assertEquals(listOf(2, 1), dao.observeCookbooks().first().map { it.recipeCount })
    }

    @Test
    fun deletingACookbookKeepsItsRecipesInTheFirstOne() = runTest {
        val home = cookbook("Mi recetario")
        val desserts = cookbook("Postres")
        val flan = save(recipe("Flan"), cookbookIds = setOf(desserts))
        val pastel = save(recipe("Pastel"), cookbookIds = setOf(home, desserts))

        dao.deleteCookbook(desserts)

        assertEquals(listOf("Mi recetario"), dao.observeCookbooks().first().map { it.name })
        assertEquals(listOf(home), dao.getRecipe(flan)?.cookbookIds)
        assertEquals(listOf(home), dao.getRecipe(pastel)?.cookbookIds)
    }

    @Test
    fun unknownCookbooksAreIgnored() = runTest {
        val home = cookbook("Mi recetario")

        val id = save(recipe("Flan"), cookbookIds = setOf(home, 99))

        assertEquals(listOf(home), dao.getRecipe(id)?.cookbookIds)
    }
}
