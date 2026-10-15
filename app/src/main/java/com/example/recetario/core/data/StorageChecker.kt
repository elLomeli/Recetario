package com.example.recetario.core.data

import android.content.Context
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class StorageChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun hasRoomFor(bytes: Long): Boolean = withContext(ioDispatcher) {
        val storage = context.getSystemService(StorageManager::class.java)
        val freeBytes = try {
            storage.getAllocatableBytes(storage.getUuidForPath(context.filesDir))
        } catch (e: IOException) {
            context.filesDir.usableSpace
        }
        freeBytes >= bytes
    }

    companion object {
        const val SCAN_BYTES = 100L * 1024 * 1024
        const val PHOTO_BYTES = 50L * 1024 * 1024
    }
}
