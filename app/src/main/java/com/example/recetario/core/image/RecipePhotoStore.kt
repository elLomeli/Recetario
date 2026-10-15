package com.example.recetario.core.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.recetario.core.data.IoDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.StorageChecker
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.StoredFile
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.core.image.domain.IncomingImageRules
import com.example.recetario.core.image.domain.PhotoAdjustments
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Clock
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class RecipePhotoStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: RecipeRepository,
    private val fileStore: RecipeFileStore,
    private val importer: ImageImporter,
    private val enhancer: ImageEnhancer,
    private val storage: StorageChecker,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    private val capturesDir = File(context.cacheDir, CAPTURES_DIR)
    private val sharedDir = File(context.cacheDir, SHARED_DIR)

    suspend fun setImage(recipeId: Long, source: Uri, keepOriginal: Boolean): Recipe? {
        val recipe = repository.getRecipe(recipeId) ?: return null
        val image = importer.import(source)
        val current = recipe.image
        val original = if (keepOriginal && current != null) recipe.originalImage ?: copyToOriginals(current) else null
        return recipe.copy(image = image, originalImage = original).also { repository.save(it) }
    }

    suspend fun loadPreview(recipeId: Long): Bitmap? {
        val image = repository.getRecipe(recipeId)?.image ?: return null
        return enhancer.load(fileStore.imageFile(image.name), PREVIEW_SIDE)
    }

    suspend fun saveEdit(recipeId: Long, adjustments: PhotoAdjustments): Recipe? {
        val recipe = repository.getRecipe(recipeId) ?: return null
        val current = recipe.image ?: return null
        if (!storage.hasRoomFor(StorageChecker.PHOTO_BYTES)) throw ImageImportException(ImageProblem.NoSpace)
        val source = enhancer.load(fileStore.imageFile(current.name), IncomingImageRules.MAX_SIDE_PX)
        val rendered = enhancer.render(source, adjustments)
        source.recycle()
        val file = fileStore.newImageFile()
        withContext(ioDispatcher) {
            try {
                rendered.writeWebp(file)
            } finally {
                rendered.recycle()
            }
        }
        val edited = StoredFile(name = file.name, sha256 = fileStore.sha256(file))
        val original = recipe.originalImage ?: copyToOriginals(current)
        return recipe.copy(image = edited, originalImage = original).also { repository.save(it) }
    }

    suspend fun restoreOriginal(recipeId: Long): Recipe? {
        val recipe = repository.getRecipe(recipeId) ?: return null
        val original = recipe.originalImage ?: return null
        val restored = fileStore.newImageFile()
        withContext(ioDispatcher) { fileStore.originalImageFile(original.name).copyTo(restored) }
        return recipe.copy(image = original.copy(name = restored.name, driveFileId = null), originalImage = null)
            .also { repository.save(it) }
    }

    suspend fun newCaptureUri(): Uri = withContext(ioDispatcher) {
        capturesDir.mkdirs()
        uriFor(File(capturesDir, "${UUID.randomUUID()}.jpg"))
    }

    suspend fun deleteCapture(uri: Uri) = withContext(ioDispatcher) {
        uri.lastPathSegment?.let { File(capturesDir, File(it).name).delete() }
    }

    suspend fun shareableCopy(recipeId: Long): Uri? {
        val image = repository.getRecipe(recipeId)?.image ?: return null
        return withContext(ioDispatcher) {
            sharedDir.mkdirs()
            val copy = File(sharedDir, "${UUID.randomUUID()}.webp")
            fileStore.imageFile(image.name).copyTo(copy)
            uriFor(copy)
        }
    }

    suspend fun deleteTemporaryFiles() = withContext(ioDispatcher) {
        val cutoff = clock.millis() - temporaryLifetime.toMillis()
        listOf(capturesDir, sharedDir)
            .flatMap { it.listFiles()?.toList().orEmpty() }
            .filter { it.lastModified() < cutoff }
            .forEach(File::delete)
    }

    private suspend fun copyToOriginals(image: StoredFile): StoredFile = withContext(ioDispatcher) {
        val target = fileStore.newOriginalImageFile()
        fileStore.imageFile(image.name).copyTo(target)
        image.copy(name = target.name, driveFileId = null)
    }

    private fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", file)

    companion object {
        const val AUTHORITY_SUFFIX = ".files"
        private const val CAPTURES_DIR = "captures"
        private const val SHARED_DIR = "shared"
        private const val PREVIEW_SIDE = 1280
        private val temporaryLifetime: Duration = Duration.ofHours(1)
    }
}
