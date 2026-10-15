package com.example.recetario.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.recetario.core.data.domain.InvalidRecipeException
import com.example.recetario.core.data.domain.RecipeError
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.StoredFile
import com.example.recetario.core.database.RecetarioDatabase
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomRecipeRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val clock = MutableClock(Instant.parse("2026-10-12T18:00:00Z"))
    private lateinit var database: RecetarioDatabase
    private lateinit var fileStore: RecipeFileStore
    private lateinit var repository: RoomRecipeRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RecetarioDatabase::class.java,
        ).build()
        fileStore = RecipeFileStore(folder.root, Dispatchers.IO, clock)
        repository = RoomRecipeRepository(database.recipeDao(), fileStore, clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun storedImage() = StoredFile(fileStore.newImageFile().apply { writeText("imagen") }.name, "hash")

    @Test
    fun replacingEverythingKeepsIdsAndTimesAndRebuildsTheSearch() = runTest {
        repository.save(Recipe(name = "Receta local", ingredients = listOf(Ingredient("arroz"))))
        val restored = listOf(
            Recipe(
                id = 40,
                name = "Mole poblano",
                ingredients = listOf(Ingredient("chocolate de mesa")),
                createdAt = Instant.ofEpochSecond(10),
                updatedAt = Instant.ofEpochSecond(20),
            ),
            Recipe(id = 41, name = "Flan"),
        )

        repository.replaceAll(restored)

        val all = repository.allRecipes()
        assertEquals(listOf(40L, 41L), all.map { it.id })
        assertEquals(Instant.ofEpochSecond(10), all.first().createdAt)
        assertEquals(Instant.ofEpochSecond(20), all.first().updatedAt)
        assertEquals(clock.now, all.last().createdAt)
        val search = { query: String -> repository.observeSummaries(RecipeFilter(query = query), RecipeSort.Name) }
        assertEquals(listOf(40L), search("chocolate").first().map { it.id })
        assertTrue(search("arroz").first().isEmpty())
    }

    @Test
    fun anInvalidRecipeInAReplacementKeepsTheCurrentData() = runTest {
        val id = repository.save(Recipe(name = "Receta local"))

        val failure = runCatching { repository.replaceAll(listOf(Recipe(id = 1, name = ""))) }.exceptionOrNull()

        assertTrue(failure is InvalidRecipeException)
        assertEquals(listOf(id), repository.allRecipes().map { it.id })
    }

    @Test
    fun savingStampsCreationAndUpdateTimes() = runTest {
        val createdAt = clock.now
        val id = repository.save(Recipe(name = "Flan"))

        clock.now = createdAt.plusSeconds(60)
        repository.save(checkNotNull(repository.getRecipe(id)).copy(name = "Flan napolitano"))
        val edited = checkNotNull(repository.getRecipe(id))

        assertEquals(createdAt, edited.createdAt)
        assertEquals(createdAt.plusSeconds(60), edited.updatedAt)

        clock.now = createdAt.plusSeconds(120)
        repository.setFavorite(id, true)
        val favorite = checkNotNull(repository.getRecipe(id))

        assertTrue(favorite.favorite)
        assertEquals(createdAt.plusSeconds(60), favorite.updatedAt)
    }

    @Test
    fun savingNormalizesAndRejectsInvalidRecipes() = runTest {
        val id = repository.save(Recipe(name = "  Flan  ", steps = listOf(" Batir ", " ")))

        val error = runCatching { repository.save(Recipe(name = " ")) }.exceptionOrNull()

        assertEquals("Flan", repository.getRecipe(id)?.name)
        assertEquals(listOf("Batir"), repository.getRecipe(id)?.steps)
        assertEquals(listOf(RecipeError.NameMissing), (error as? InvalidRecipeException)?.errors)
        assertEquals(1, repository.observeSummaries(RecipeFilter(), RecipeSort.Name).first().size)
    }

    @Test
    fun fileNamesOutsideTheStoreAreRejected() = runTest {
        val error = runCatching {
            repository.save(Recipe(name = "Flan", image = StoredFile("../recetario.db", "hash")))
        }.exceptionOrNull()

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertTrue(repository.observeSummaries(RecipeFilter(), RecipeSort.Name).first().isEmpty())
    }

    @Test
    fun replacingTheImageDeletesOnlyTheOldFile() = runTest {
        val first = storedImage()
        val scan = StoredFile(fileStore.newScanFile().apply { writeText("escaneo") }.name, "hash")
        val id = repository.save(Recipe(name = "Flan", image = first, scanPages = listOf(scan)))
        val second = storedImage()

        repository.save(checkNotNull(repository.getRecipe(id)).copy(image = second))

        assertFalse(fileStore.imageFile(first.name).exists())
        assertTrue(fileStore.imageFile(second.name).exists())
        assertTrue(fileStore.scanFile(scan.name).exists())
    }

    @Test
    fun deletedRecipeKeepsFilesUntilPurgedAndCanBeRestored() = runTest {
        val image = storedImage()
        val id = repository.save(Recipe(name = "Flan", image = image, ingredients = listOf(Ingredient("leche"))))
        val original = checkNotNull(repository.getRecipe(id))
        clock.now = clock.now.plusSeconds(300)

        val snapshot = checkNotNull(repository.delete(id))

        assertNull(repository.getRecipe(id))
        assertTrue(fileStore.imageFile(image.name).exists())

        assertEquals(id, repository.restore(snapshot))
        assertEquals(original, repository.getRecipe(id))
        assertEquals(
            listOf("Flan"),
            repository.observeSummaries(RecipeFilter(query = "leche"), RecipeSort.Name).first().map { it.name },
        )

        repository.delete(id)?.let { repository.purgeFiles(it) }

        assertFalse(fileStore.imageFile(image.name).exists())
        assertNull(repository.delete(id))
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }
}
