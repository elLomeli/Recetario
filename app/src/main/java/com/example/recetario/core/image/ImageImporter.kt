package com.example.recetario.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import com.example.recetario.core.data.IoDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.StorageChecker
import com.example.recetario.core.data.model.StoredFile
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.core.image.domain.IncomingImageRules
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class ImageImportException(val problem: ImageProblem, cause: Throwable? = null) : IOException(cause)

interface ImageImporter {
    suspend fun import(source: Uri): StoredFile
}

class DeviceImageImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileStore: RecipeFileStore,
    private val storage: StorageChecker,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImageImporter {

    override suspend fun import(source: Uri): StoredFile = withContext(ioDispatcher) {
        if (!storage.hasRoomFor(StorageChecker.PHOTO_BYTES)) throw ImageImportException(ImageProblem.NoSpace)
        val resolver = context.contentResolver
        IncomingImageRules.check(resolver.getType(source), sizeOf(source))?.let { throw ImageImportException(it) }
        val bytes = resolver.openInputStream(source)?.use { it.readAtMost(IncomingImageRules.MAX_BYTES + 1) }
            ?: throw ImageImportException(ImageProblem.Corrupt)
        if (bytes.size > IncomingImageRules.MAX_BYTES) throw ImageImportException(ImageProblem.TooLarge)
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (width, height) = IncomingImageRules.targetSize(info.size.width, info.size.height)
                decoder.setTargetSize(width, height)
            }
        } catch (e: IOException) {
            throw ImageImportException(ImageProblem.Corrupt, e)
        }
        val file = fileStore.newImageFile()
        try {
            bitmap.writeWebp(file)
        } finally {
            bitmap.recycle()
        }
        StoredFile(name = file.name, sha256 = fileStore.sha256(file))
    }

    private fun sizeOf(source: Uri): Long? =
        context.contentResolver.query(source, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }

    private fun InputStream.readAtMost(limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (output.size() < limit) {
            val read = read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
    }
}

fun Bitmap.writeWebp(file: File) {
    try {
        file.outputStream().use { output ->
            if (!compress(Bitmap.CompressFormat.WEBP_LOSSY, IncomingImageRules.WEBP_QUALITY, output)) {
                throw ImageImportException(ImageProblem.Corrupt)
            }
        }
    } catch (e: IOException) {
        file.delete()
        throw e
    }
}
