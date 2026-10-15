package com.example.recetario.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RoomRecipeRepository
import com.example.recetario.core.data.StorageChecker
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.database.RecetarioDatabase
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.core.image.domain.PhotoAdjustments
import java.io.File
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipePhotoStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val sharedDir = File(context.cacheDir, "shared")
    private val sources = mutableListOf<File>()
    private lateinit var root: File
    private lateinit var database: RecetarioDatabase
    private lateinit var fileStore: RecipeFileStore
    private lateinit var repository: RoomRecipeRepository
    private lateinit var photos: RecipePhotoStore

    @Before
    fun setUp() {
        root = File(context.cacheDir, "photo-test-${UUID.randomUUID()}").apply { mkdirs() }
        database = Room.inMemoryDatabaseBuilder(context, RecetarioDatabase::class.java).build()
        val clock = Clock.systemUTC()
        fileStore = RecipeFileStore(root, Dispatchers.IO, clock)
        repository = RoomRecipeRepository(database.recipeDao(), fileStore, clock)
        val storage = StorageChecker(context, Dispatchers.IO)
        photos = RecipePhotoStore(
            context = context,
            repository = repository,
            fileStore = fileStore,
            importer = DeviceImageImporter(context, fileStore, storage, Dispatchers.IO),
            enhancer = DeviceImageEnhancer(Dispatchers.Default),
            storage = storage,
            clock = clock,
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
        sources.forEach(File::delete)
    }

    private fun shared(extension: String, write: (File) -> Unit): Uri {
        sharedDir.mkdirs()
        val file = File(sharedDir, "test-${UUID.randomUUID()}.$extension").also(write)
        sources += file
        return FileProvider.getUriForFile(context, "${context.packageName}${RecipePhotoStore.AUTHORITY_SUFFIX}", file)
    }

    private fun photo(width: Int = 2400, height: Int = 1800, color: Int = Color.rgb(180, 120, 60)): Uri = shared("png") { file ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private suspend fun newRecipe(): Long = repository.save(Recipe(name = "Flan"))

    private suspend fun expectProblem(problem: ImageProblem, source: Uri) {
        val recipeId = newRecipe()
        try {
            photos.setImage(recipeId, source, keepOriginal = false)
            fail("Expected $problem")
        } catch (e: ImageImportException) {
            assertEquals(problem, e.problem)
        }
        assertNull(repository.getRecipe(recipeId)?.image)
    }

    @Test
    fun importedPhotosAreShrunkAndSavedAsWebp() = runTest {
        val recipeId = newRecipe()

        val saved = photos.setImage(recipeId, photo(), keepOriginal = false)

        val image = repository.getRecipe(recipeId)?.image
        assertEquals(saved?.image, image)
        val file = fileStore.imageFile(requireNotNull(image).name)
        assertTrue(file.name.endsWith(".webp"))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals("image/webp", bounds.outMimeType)
        assertEquals(1600, bounds.outWidth)
        assertEquals(1200, bounds.outHeight)
        assertNull(repository.getRecipe(recipeId)?.originalImage)
    }

    @Test
    fun corruptImagesAreRejected() = runTest {
        expectProblem(ImageProblem.Corrupt, shared("jpg") { it.writeText("esto no es una foto") })
    }

    @Test
    fun filesThatAreNotImagesAreRejected() = runTest {
        expectProblem(ImageProblem.Unsupported, shared("txt") { it.writeText("hola") })
    }

    @Test
    fun imagesOverTheLimitAreRejected() = runTest {
        expectProblem(ImageProblem.TooLarge, shared("jpg") { it.writeBytes(ByteArray(21 * 1024 * 1024)) })
    }

    @Test
    fun editingKeepsTheOriginalAndRestoringBringsItBack() = runTest {
        val recipeId = newRecipe()
        val first = requireNotNull(photos.setImage(recipeId, photo(), keepOriginal = false)?.image)

        val edited = requireNotNull(photos.saveEdit(recipeId, PhotoAdjustments(brightness = 0.5f, quarterTurns = 1)))

        val editedImage = requireNotNull(edited.image)
        val original = requireNotNull(edited.originalImage)
        assertNotEquals(first.sha256, editedImage.sha256)
        assertEquals(first.sha256, original.sha256)
        assertTrue(fileStore.originalImageFile(original.name).isFile)
        assertFalse(fileStore.imageFile(first.name).exists())
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(fileStore.imageFile(editedImage.name).path, bounds)
        assertEquals(1200, bounds.outWidth)

        val restored = requireNotNull(photos.restoreOriginal(recipeId))

        assertEquals(first.sha256, restored.image?.sha256)
        assertNull(restored.originalImage)
        assertFalse(fileStore.imageFile(editedImage.name).exists())
        assertFalse(fileStore.originalImageFile(original.name).exists())
        assertEquals(restored.image, repository.getRecipe(recipeId)?.image)
    }

    @Test
    fun aSecondEditStillKeepsTheFirstOriginal() = runTest {
        val recipeId = newRecipe()
        val first = requireNotNull(photos.setImage(recipeId, photo(), keepOriginal = false)?.image)

        photos.saveEdit(recipeId, PhotoAdjustments(contrast = 0.3f))
        val second = requireNotNull(photos.saveEdit(recipeId, PhotoAdjustments(saturation = -1f)))

        assertEquals(first.sha256, second.originalImage?.sha256)
    }

    @Test
    fun anImageFromGeminiKeepsThePreviousPhotoAsTheOriginal() = runTest {
        val recipeId = newRecipe()
        val first = requireNotNull(photos.setImage(recipeId, photo(), keepOriginal = false)?.image)

        val fromGemini = requireNotNull(photos.setImage(recipeId, photo(color = Color.WHITE), keepOriginal = true))

        assertEquals(first.sha256, fromGemini.originalImage?.sha256)
        assertNotEquals(first.sha256, fromGemini.image?.sha256)
    }

    @Test
    fun aNewPhotoFromTheCameraOrGalleryReplacesEverything() = runTest {
        val recipeId = newRecipe()
        photos.setImage(recipeId, photo(), keepOriginal = false)
        photos.saveEdit(recipeId, PhotoAdjustments(brightness = 0.2f))

        val replaced = requireNotNull(photos.setImage(recipeId, photo(color = Color.BLUE), keepOriginal = false))

        assertNull(replaced.originalImage)
        assertEquals(listOf(replaced.image?.name), root.resolve("recipe_images").listFiles { f -> f.isFile }?.map { it.name })
        assertTrue(root.resolve("recipe_images/originals").listFiles().isNullOrEmpty())
    }
}
