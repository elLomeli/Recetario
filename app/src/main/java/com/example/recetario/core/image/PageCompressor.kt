package com.example.recetario.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.example.recetario.core.data.DefaultDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class PageCompressor @Inject constructor(
    @ApplicationContext private val context: Context,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {

    suspend fun compressForUpload(page: Uri): ByteArray = compress(ImageDecoder.createSource(context.contentResolver, page))

    suspend fun compressForUpload(page: File): ByteArray = compress(ImageDecoder.createSource(page))

    suspend fun compressForUpload(page: Bitmap): ByteArray = withContext(dispatcher) { page.toJpeg() }

    private suspend fun compress(source: ImageDecoder.Source): ByteArray = withContext(dispatcher) {
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longestSide = maxOf(info.size.width, info.size.height)
            if (longestSide > MAX_SIDE_PX) {
                val scale = MAX_SIDE_PX.toFloat() / longestSide
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt(),
                    (info.size.height * scale).roundToInt(),
                )
            }
        }
        try {
            bitmap.toJpeg()
        } finally {
            bitmap.recycle()
        }
    }

    private fun Bitmap.toJpeg(): ByteArray = ByteArrayOutputStream().use { output ->
        compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        output.toByteArray()
    }

    companion object {
        const val MAX_SIDE_PX = 2560
        const val JPEG_QUALITY = 85
    }
}
