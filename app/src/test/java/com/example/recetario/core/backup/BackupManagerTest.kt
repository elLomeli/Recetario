package com.example.recetario.core.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.recetario.core.backup.domain.BackupFormat
import com.example.recetario.core.backup.domain.InvalidBackupException
import com.example.recetario.core.data.BackupProblem
import com.example.recetario.core.data.FakeRecipeRepository
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.StoredFile
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-10-14T18:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val today = BackupFormat.exportName(LocalDate.of(2026, 10, 14))
    private val repository = FakeRecipeRepository()
    private val client = FakeBackupClient()
    private lateinit var fileStore: RecipeFileStore
    private lateinit var preferences: UserPreferencesRepository

    private fun TestScope.manager(): BackupManager {
        val io = UnconfinedTestDispatcher(testScheduler)
        fileStore = RecipeFileStore(folder.newFolder("files"), io, clock)
        preferences = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { File(folder.root, "test.preferences_pb") }),
        )
        return BackupManager(repository, fileStore, client, preferences, clock, folder.newFolder("tmp"), io)
    }

    private suspend fun stored(file: File, text: String): StoredFile {
        file.writeText(text)
        return StoredFile(file.name, fileStore.sha256(file))
    }

    private suspend fun recipeWithFiles(name: String = "Flan"): Recipe {
        val recipe = Recipe(
            name = name,
            image = stored(fileStore.newImageFile(), "foto de $name"),
            originalImage = stored(fileStore.newOriginalImageFile(), "original de $name"),
            scanPages = listOf(stored(fileStore.newScanFile(), "escaneo de $name")),
        )
        return repository.add(recipe)
    }

    @Test
    fun theFirstBackupUploadsEverythingAndTheNextOnlyTheExport() = runTest {
        val manager = manager()
        val flan = recipeWithFiles()

        manager.backUp()

        assertEquals(setOf(flan.image?.name, flan.originalImage?.name), client.names(RemoteFolder.Images))
        assertEquals(setOf(flan.scanPages.single().name), client.names(RemoteFolder.Scans))
        assertEquals(setOf(today), client.names(RemoteFolder.Root))
        assertEquals(now, preferences.preferences.first().backup.lastBackupAt)

        client.uploads.clear()
        manager.backUp()

        assertEquals(listOf(today), client.uploads)
        assertEquals(1, client.files.values.count { it.name == today })
    }

    @Test
    fun anEmptyTabletNeverOverwritesTheBackupInDrive() = runTest {
        val manager = manager()
        recipeWithFiles()
        manager.backUp()
        val before = client.names(RemoteFolder.Root) + client.names(RemoteFolder.Images) + client.names(RemoteFolder.Scans)
        repository.replaceAll(emptyList())
        client.uploads.clear()

        manager.backUp()

        assertTrue(client.uploads.isEmpty())
        assertEquals(before, client.names(RemoteFolder.Root) + client.names(RemoteFolder.Images) + client.names(RemoteFolder.Scans))
    }

    @Test
    fun aFullDrivePausesTheBackupAndSaysHowMuchSpaceIsNeeded() = runTest {
        val manager = manager()
        recipeWithFiles()
        client.free = 10

        assertEquals(BackupRunResult.Stopped, manager.runBackup(canRetry = true))

        assertTrue(client.uploads.isEmpty())
        val status = preferences.preferences.first().backup
        assertEquals(BackupProblem.StorageFull, status.problem)
        assertTrue(requireNotNull(status.neededBytes) > 0)
        assertNull(status.lastBackupAt)
    }

    @Test
    fun aMissingPermissionIsReportedWithoutRetrying() = runTest {
        val manager = manager()
        recipeWithFiles()
        client.failure = BackupException.NeedsConsent()

        assertEquals(BackupRunResult.Stopped, manager.runBackup(canRetry = true))

        assertEquals(BackupProblem.NeedsConsent, preferences.preferences.first().backup.problem)
    }

    @Test
    fun connectionProblemsAreRetriedBeforeGivingUp() = runTest {
        val manager = manager()
        recipeWithFiles()
        client.failure = BackupException.Unavailable()

        assertEquals(BackupRunResult.RetryLater, manager.runBackup(canRetry = true))
        assertNull(preferences.preferences.first().backup.problem)

        assertEquals(BackupRunResult.Stopped, manager.runBackup(canRetry = false))
        assertEquals(BackupProblem.Failed, preferences.preferences.first().backup.problem)
    }

    @Test
    fun onlySevenDailyExportsAndTheFilesTheyUseAreKept() = runTest {
        val manager = manager()
        val current = recipeWithFiles()
        val keptOld = "11111111-1111-1111-1111-111111111111.webp"
        val droppedOld = "22222222-2222-2222-2222-222222222222.webp"
        client.put(RemoteFolder.Images, keptOld, "k")
        client.put(RemoteFolder.Images, droppedOld, "d")
        (1..8).forEach { day ->
            val image = if (day <= 2) droppedOld else keptOld
            val export = BackupFormat.encode(listOf(Recipe(id = 1, name = "Viejo", image = StoredFile(image, "x"))), now)
            client.put(RemoteFolder.Root, BackupFormat.exportName(LocalDate.of(2026, 10, day)), "s", export.toByteArray())
        }

        manager.backUp()

        val expected = (3..8).map { BackupFormat.exportName(LocalDate.of(2026, 10, it)) }.toSet() + today
        assertEquals(expected, client.names(RemoteFolder.Root))
        assertTrue(keptOld in client.names(RemoteFolder.Images))
        assertFalse(droppedOld in client.names(RemoteFolder.Images))
        assertTrue(current.image?.name in client.names(RemoteFolder.Images))
    }

    @Test
    fun restoringReplacesLocalDataAndBringsBackMissingFiles() = runTest {
        val manager = manager()
        val flan = recipeWithFiles("Flan")
        val mole = recipeWithFiles("Mole")
        manager.backUp()
        val backup = manager.backups().single()
        repository.replaceAll(listOf(Recipe(id = 50, name = "Receta nueva")))
        fileStore.delete(flan.fileNames + mole.fileNames)

        val restored = manager.restore(backup)

        assertEquals(2, restored)
        assertEquals(listOf(flan, mole), repository.allRecipes())
        listOf(flan, mole).forEach { recipe ->
            assertEquals(recipe.image?.sha256, fileStore.sha256(fileStore.imageFile(requireNotNull(recipe.image).name)))
            assertTrue(fileStore.originalImageFile(requireNotNull(recipe.originalImage).name).isFile)
            assertTrue(fileStore.scanFile(recipe.scanPages.single().name).isFile)
        }
    }

    @Test
    fun restoringBringsBackTheCookbooksOfEachRecipe() = runTest {
        val manager = manager()
        val desserts = repository.saveCookbook(Cookbook(name = "Postres", position = 1))
        val flan = repository.add(Recipe(name = "Flan", cookbookIds = setOf(desserts)))
        manager.backUp()
        repository.replaceAll(listOf(Recipe(id = 50, name = "Receta nueva")))

        manager.restore(manager.backups().single())

        assertEquals(listOf(Cookbook.DEFAULT_NAME, "Postres"), repository.allCookbooks().map { it.name })
        assertEquals(setOf(desserts), repository.getRecipe(flan.id)?.cookbookIds)
    }

    @Test
    fun filesMissingFromDriveAreLeftOutInsteadOfBreakingTheRestore() = runTest {
        val manager = manager()
        val flan = recipeWithFiles()
        manager.backUp()
        client.files.values.filter { it.name == flan.image?.name }.forEach { client.files.remove(it.id) }
        fileStore.delete(flan.fileNames)

        manager.restore(manager.backups().single())

        val restored = requireNotNull(repository.getRecipe(flan.id))
        assertNull(restored.image)
        assertEquals(flan.originalImage, restored.originalImage)
        assertEquals(flan.scanPages, restored.scanPages)
    }

    @Test
    fun aTamperedBackupChangesNothing() = runTest {
        val manager = manager()
        val local = repository.add(Recipe(name = "Local"))
        val tampered = BackupFormat.encode(listOf(Recipe(id = 1, name = "Malo", image = StoredFile("../../datos.db", "x"))), now)
        client.put(RemoteFolder.Root, today, "s", tampered.toByteArray())
        client.put(RemoteFolder.Images, "../../datos.db", "x")

        val failure = runCatching { manager.restore(manager.backups().single()) }.exceptionOrNull()

        assertTrue(failure is InvalidBackupException)
        assertEquals(listOf(local), repository.allRecipes())
    }
}
