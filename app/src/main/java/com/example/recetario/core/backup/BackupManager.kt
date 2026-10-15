package com.example.recetario.core.backup

import com.example.recetario.core.backup.domain.BackupContent
import com.example.recetario.core.backup.domain.BackupFile
import com.example.recetario.core.backup.domain.BackupFormat
import com.example.recetario.core.backup.domain.BackupPlanner
import com.example.recetario.core.backup.domain.FileKind
import com.example.recetario.core.backup.domain.InvalidBackupException
import com.example.recetario.core.backup.domain.RemoteFile
import com.example.recetario.core.backup.domain.backupFiles
import com.example.recetario.core.data.BackupProblem
import com.example.recetario.core.data.IoDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.Recipe
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class BackupTempDir

data class BackupEntry(val id: String, val date: LocalDate)

enum class BackupRunResult { Done, RetryLater, Stopped }

@Singleton
class BackupManager @Inject constructor(
    private val repository: RecipeRepository,
    private val fileStore: RecipeFileStore,
    private val client: BackupClient,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
    @BackupTempDir private val tempDir: File,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    private val mutex = Mutex()

    suspend fun runBackup(canRetry: Boolean): BackupRunResult = try {
        backUp()
        BackupRunResult.Done
    } catch (e: BackupException.StorageFull) {
        preferences.setBackupProblem(BackupProblem.StorageFull, e.neededBytes)
        BackupRunResult.Stopped
    } catch (e: BackupException.NeedsConsent) {
        preferences.setBackupProblem(BackupProblem.NeedsConsent)
        BackupRunResult.Stopped
    } catch (e: IOException) {
        if (canRetry) {
            BackupRunResult.RetryLater
        } else {
            preferences.setBackupProblem(BackupProblem.Failed)
            BackupRunResult.Stopped
        }
    }

    suspend fun backUp() = mutex.withLock {
        val recipes = repository.allRecipes()
        if (recipes.isEmpty()) return@withLock
        val snapshot = client.snapshot()
        val exportName = BackupFormat.exportName(LocalDate.now(clock))
        val export = temporaryFile(exportName)
        try {
            val cookbooks = repository.allCookbooks()
            withContext(ioDispatcher) { export.writeText(BackupFormat.encode(recipes, clock.instant(), cookbooks)) }
            val local = recipes.flatMap { it.backupFiles() }.filter { localFile(it).isFile }
            val remoteFiles = snapshot.images + snapshot.scans
            val pending = BackupPlanner.toUpload(local, remoteFiles)
            val neededBytes = pending.sumOf { localFile(it).length() } + export.length()
            client.freeBytes()?.let { free -> if (free < neededBytes) throw BackupException.StorageFull(neededBytes - free) }
            val remoteByName = remoteFiles.associateBy { it.name }
            pending.forEach { file ->
                client.upload(file.kind.folder, file.name, localFile(file), file.sha256, remoteByName[file.name]?.id)
            }
            client.upload(
                folder = RemoteFolder.Root,
                name = exportName,
                source = export,
                sha256 = fileStore.sha256(export),
                existingId = snapshot.exports.firstOrNull { it.name == exportName }?.id,
            )
            val kept = BackupPlanner.exportsToKeep(snapshot.exports.map { it.name } + exportName)
            snapshot.exports.filter { it.name !in kept }.forEach { client.delete(it.id) }
            val referenced = local.map { it.name }.toMutableSet()
            snapshot.exports.filter { it.name in kept && it.name != exportName }.forEach { older ->
                readExport(older)?.let { referenced += it.recipes.flatMap { recipe -> recipe.backupFiles() }.map(BackupFile::name) }
            }
            BackupPlanner.unreferenced(remoteFiles, referenced).forEach { client.delete(it.id) }
            preferences.setLastBackupAt(clock.instant())
        } finally {
            export.delete()
        }
    }

    suspend fun backups(): List<BackupEntry> = client.snapshot().exports
        .mapNotNull { file -> BackupFormat.dateOf(file.name)?.let { BackupEntry(file.id, it) } }
        .sortedByDescending { it.date }

    suspend fun restore(entry: BackupEntry): Int = mutex.withLock {
        val snapshot = client.snapshot()
        val export = snapshot.exports.firstOrNull { it.id == entry.id } ?: throw InvalidBackupException()
        val content = readExport(export) ?: throw InvalidBackupException()
        val remoteByName = (snapshot.images + snapshot.scans).associateBy { it.name }
        try {
            val restored = content.recipes.map { recipe ->
                recipe.withAvailableFiles { file -> fetch(file, remoteByName[file.name]) }
            }
            repository.replaceAll(restored, content.cookbooks)
            restored.size
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException(e)
        }
    }

    private suspend fun Recipe.withAvailableFiles(available: suspend (BackupFile) -> Boolean): Recipe {
        val files = backupFiles().filter { available(it) }.map { it.name }.toSet()
        return copy(
            image = image?.takeIf { it.name in files },
            originalImage = originalImage?.takeIf { it.name in files },
            scanPages = scanPages.filter { it.name in files },
        )
    }

    private suspend fun fetch(file: BackupFile, remote: RemoteFile?): Boolean {
        val target = localFile(file)
        if (target.isFile && fileStore.sha256(target) == file.sha256) return true
        if (remote == null) return false
        val download = temporaryFile(file.name)
        try {
            client.download(remote.id, download)
            if (fileStore.sha256(download) != file.sha256) return false
            withContext(ioDispatcher) {
                target.parentFile?.mkdirs()
                download.copyTo(target, overwrite = true)
            }
            return true
        } finally {
            download.delete()
        }
    }

    private suspend fun readExport(remote: RemoteFile): BackupContent? {
        val file = temporaryFile(remote.name)
        return try {
            client.download(remote.id, file)
            BackupFormat.decode(withContext(ioDispatcher) { file.readText() })
        } catch (e: InvalidBackupException) {
            null
        } finally {
            file.delete()
        }
    }

    private fun temporaryFile(name: String): File = File(tempDir.apply { mkdirs() }, "${System.nanoTime()}-$name")

    private fun localFile(file: BackupFile): File = when (file.kind) {
        FileKind.Image -> fileStore.imageFile(file.name)
        FileKind.OriginalImage -> fileStore.originalImageFile(file.name)
        FileKind.Scan -> fileStore.scanFile(file.name)
    }

    private val FileKind.folder: RemoteFolder
        get() = if (this == FileKind.Scan) RemoteFolder.Scans else RemoteFolder.Images
}
