package com.example.recetario.core.backup.domain

import com.example.recetario.core.data.model.Recipe

enum class FileKind { Image, OriginalImage, Scan }

data class BackupFile(val name: String, val sha256: String, val kind: FileKind)

data class RemoteFile(val id: String, val name: String, val sha256: String?, val size: Long? = null)

fun Recipe.backupFiles(): List<BackupFile> = buildList {
    image?.let { add(BackupFile(it.name, it.sha256, FileKind.Image)) }
    originalImage?.let { add(BackupFile(it.name, it.sha256, FileKind.OriginalImage)) }
    scanPages.forEach { add(BackupFile(it.name, it.sha256, FileKind.Scan)) }
}

object BackupPlanner {

    const val KEPT_EXPORTS = 7

    fun toUpload(local: List<BackupFile>, remote: Collection<RemoteFile>): List<BackupFile> {
        val uploaded = remote.associate { it.name to it.sha256 }
        return local.distinctBy { it.name }.filter { uploaded[it.name] != it.sha256 }
    }

    fun exportsToKeep(names: Collection<String>): Set<String> = names
        .distinct()
        .mapNotNull { name -> BackupFormat.dateOf(name)?.let { name to it } }
        .sortedByDescending { it.second }
        .take(KEPT_EXPORTS)
        .map { it.first }
        .toSet()

    fun unreferenced(remote: Collection<RemoteFile>, referenced: Set<String>): List<RemoteFile> =
        remote.filter { it.name !in referenced }
}
