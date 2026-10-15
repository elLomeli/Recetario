package com.example.recetario.core.backup

import com.example.recetario.core.backup.domain.RemoteFile
import java.io.File
import java.io.IOException

enum class RemoteFolder { Root, Images, Scans }

data class RemoteSnapshot(
    val exports: List<RemoteFile> = emptyList(),
    val images: List<RemoteFile> = emptyList(),
    val scans: List<RemoteFile> = emptyList(),
)

sealed class BackupException(cause: Throwable? = null) : IOException(cause) {
    class NeedsConsent(cause: Throwable? = null) : BackupException(cause)
    class StorageFull(val neededBytes: Long?) : BackupException()
    class Unavailable(cause: Throwable? = null) : BackupException(cause)
}

interface BackupClient {
    suspend fun accountEmail(): String
    suspend fun freeBytes(): Long?
    suspend fun snapshot(): RemoteSnapshot
    suspend fun upload(folder: RemoteFolder, name: String, source: File, sha256: String, existingId: String?)
    suspend fun download(id: String, target: File)
    suspend fun delete(id: String)
}
