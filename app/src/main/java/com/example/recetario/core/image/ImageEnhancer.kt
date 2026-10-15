package com.example.recetario.core.image

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import androidx.core.graphics.scale
import com.example.recetario.core.data.DefaultDispatcher
import com.example.recetario.core.image.domain.PhotoAdjustments
import com.example.recetario.core.image.domain.PhotoMath
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

interface ImageEnhancer {
    suspend fun load(file: File, maxSide: Int): Bitmap
    suspend fun autoAdjust(source: Bitmap): PhotoAdjustments
    suspend fun render(source: Bitmap, adjustments: PhotoAdjustments): Bitmap
}

class DeviceImageEnhancer @Inject constructor(
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : ImageEnhancer {

    override suspend fun load(file: File, maxSide: Int): Bitmap = withContext(dispatcher) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                decoder.setTargetSize(info.size.width * maxSide / longest, info.size.height * maxSide / longest)
            }
        }
    }

    override suspend fun autoAdjust(source: Bitmap): PhotoAdjustments = withContext(dispatcher) {
        val sample = source.scale(SAMPLE_SIDE, SAMPLE_SIDE * source.height / source.width)
        val pixels = IntArray(sample.width * sample.height)
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
        if (sample !== source) sample.recycle()
        PhotoMath.autoAdjust(pixels)
    }

    override suspend fun render(source: Bitmap, adjustments: PhotoAdjustments): Bitmap = withContext(dispatcher) {
        val rotated = if (adjustments.quarterTurns == 0) {
            source
        } else {
            val matrix = Matrix().apply { postRotate(QUARTER_TURN_DEGREES * adjustments.quarterTurns) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }
        val crop = if (adjustments.cropToFourThree) {
            PhotoMath.cropRect(rotated.width, rotated.height, adjustments.cropPosition)
        } else {
            null
        }
        val width = crop?.width ?: rotated.width
        val height = crop?.height ?: rotated.height
        val pixels = IntArray(width * height)
        rotated.getPixels(pixels, 0, width, crop?.left ?: 0, crop?.top ?: 0, width, height)
        if (rotated !== source) rotated.recycle()
        val matrix = PhotoMath.colorMatrix(adjustments)
        for (i in pixels.indices) pixels[i] = PhotoMath.apply(matrix, pixels[i])
        val sharpened = PhotoMath.sharpen(pixels, width, height, adjustments.sharpness)
        Bitmap.createBitmap(sharpened, width, height, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        const val SAMPLE_SIDE = 256
        const val QUARTER_TURN_DEGREES = 90f
    }
}
