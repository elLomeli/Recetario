package com.example.recetario.core.backup

import com.example.recetario.core.backup.domain.RemoteFile
import java.io.File
import java.io.IOException

class FakeBackupClient : BackupClient {

    data class Stored(val id: String, val folder: RemoteFolder, val name: String, val sha256: String, val bytes: ByteArray)

    val files = linkedMapOf<String, Stored>()
    val uploads = mutableListOf<String>()
    var free: Long? = null
    var failure: IOException? = null
    private var nextId = 1

    fun put(folder: RemoteFolder, name: String, sha256: String, bytes: ByteArray = ByteArray(0)): Stored =
        Stored("remote-${nextId++}", folder, name, sha256, bytes).also { files[it.id] = it }

    fun names(folder: RemoteFolder): Set<String> = files.values.filter { it.folder == folder }.map { it.name }.toSet()

    override suspend fun accountEmail(): String = "cocina@example.com"

    override suspend fun freeBytes(): Long? {
        failure?.let { throw it }
        return free
    }

    override suspend fun snapshot(): RemoteSnapshot {
        failure?.let { throw it }
        fun inFolder(folder: RemoteFolder) = files.values.filter { it.folder == folder }
            .map { RemoteFile(it.id, it.name, it.sha256, it.bytes.size.toLong()) }
        return RemoteSnapshot(inFolder(RemoteFolder.Root), inFolder(RemoteFolder.Images), inFolder(RemoteFolder.Scans))
    }

    override suspend fun upload(folder: RemoteFolder, name: String, source: File, sha256: String, existingId: String?) {
        failure?.let { throw it }
        uploads += name
        val id = existingId ?: "remote-${nextId++}"
        files[id] = Stored(id, folder, name, sha256, source.readBytes())
    }

    override suspend fun download(id: String, target: File) {
        target.writeBytes(files.getValue(id).bytes)
    }

    override suspend fun delete(id: String) {
        files.remove(id)
    }
}
