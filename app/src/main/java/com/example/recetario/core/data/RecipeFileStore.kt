package com.example.recetario.core.data

import java.io.File
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class RecipeFileStore(
    rootDir: File,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: Clock,
) {

    private val imagesDir = File(rootDir, "recipe_images")
    private val originalsDir = File(imagesDir, "originals")
    private val scansDir = File(rootDir, "recipe_scans")

    private val directories = listOf(imagesDir, originalsDir, scansDir)

    fun newImageFile(): File = newFile(imagesDir, IMAGE_EXTENSION)

    fun newOriginalImageFile(): File = newFile(originalsDir, IMAGE_EXTENSION)

    fun newScanFile(): File = newFile(scansDir, SCAN_EXTENSION)

    fun imageFile(name: String): File = resolve(imagesDir, name)

    fun originalImageFile(name: String): File = resolve(originalsDir, name)

    fun scanFile(name: String): File = resolve(scansDir, name)

    suspend fun sha256(file: File): String = withContext(ioDispatcher) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun delete(names: Collection<String>) = withContext(ioDispatcher) {
        names.filter(::isValidName).forEach { name ->
            directories.forEach { File(it, name).delete() }
        }
    }

    suspend fun deleteOrphans(referenced: Set<String>): Int = withContext(ioDispatcher) {
        val cutoff = clock.millis() - orphanMinimumAge.toMillis()
        directories
            .flatMap { directory -> directory.listFiles()?.filter { it.isFile }.orEmpty() }
            .filter { it.name !in referenced && it.lastModified() < cutoff }
            .count { it.delete() }
    }

    private fun newFile(directory: File, extension: String): File {
        directory.mkdirs()
        return File(directory, "${UUID.randomUUID()}.$extension")
    }

    private fun resolve(directory: File, name: String): File {
        require(isValidName(name))
        return File(directory, name)
    }

    companion object {
        private const val IMAGE_EXTENSION = "webp"
        private const val SCAN_EXTENSION = "jpg"
        private const val BUFFER_SIZE = 64 * 1024
        val orphanMinimumAge: Duration = Duration.ofHours(1)
        private val namePattern =
            Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(webp|jpg)")

        fun isValidName(name: String): Boolean = namePattern.matches(name)
    }
}
