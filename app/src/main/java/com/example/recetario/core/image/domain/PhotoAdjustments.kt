package com.example.recetario.core.image.domain

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

private const val FULL_TURN = 4

@Serializable
data class ChannelLevels(val black: Float = 0f, val white: Float = 255f)

@Serializable
data class PhotoAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val warmth: Float = 0f,
    val saturation: Float = 0f,
    val sharpness: Float = 0f,
    val red: ChannelLevels = ChannelLevels(),
    val green: ChannelLevels = ChannelLevels(),
    val blue: ChannelLevels = ChannelLevels(),
    val quarterTurns: Int = 0,
    val cropToFourThree: Boolean = false,
    val cropPosition: Float = 0.5f,
) {
    fun rotated(): PhotoAdjustments = copy(quarterTurns = (quarterTurns + 1) % FULL_TURN)

    fun withAuto(auto: PhotoAdjustments): PhotoAdjustments =
        auto.copy(quarterTurns = quarterTurns, cropToFourThree = cropToFourThree, cropPosition = cropPosition)
}

data class CropRect(val left: Int, val top: Int, val width: Int, val height: Int)

object PhotoMath {

    const val PHOTO_RATIO = 4f / 3f
    private const val MAX = 255f
    private const val MID = 128f
    private const val BRIGHTNESS_RANGE = 64f
    private const val WARMTH_RANGE = 0.15f
    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f
    private const val CLIP_FRACTION = 0.005
    private const val MIN_RANGE = 32
    private const val MAX_BLACK = 64f
    private const val MIN_WHITE = 160f
    private const val AUTO_CONTRAST = 0.08f
    private const val AUTO_SATURATION = 0.12f
    private const val AUTO_SHARPNESS = 0.35f
    private const val CHANNELS = 256

    fun colorMatrix(adjustments: PhotoAdjustments): FloatArray {
        val levels = scaleMatrix(
            scales = floatArrayOf(adjustments.red.scale(), adjustments.green.scale(), adjustments.blue.scale()),
            offsets = floatArrayOf(adjustments.red.offset(), adjustments.green.offset(), adjustments.blue.offset()),
        )
        val brightness = adjustments.brightness * BRIGHTNESS_RANGE
        val contrastFactor = 1f + adjustments.contrast
        val contrastOffset = MID * (1f - contrastFactor) + brightness
        val tone = scaleMatrix(
            scales = floatArrayOf(contrastFactor, contrastFactor, contrastFactor),
            offsets = floatArrayOf(contrastOffset, contrastOffset, contrastOffset),
        )
        val warmth = scaleMatrix(
            scales = floatArrayOf(1f + adjustments.warmth * WARMTH_RANGE, 1f, 1f - adjustments.warmth * WARMTH_RANGE),
            offsets = floatArrayOf(0f, 0f, 0f),
        )
        return concat(saturationMatrix(1f + adjustments.saturation), concat(warmth, concat(tone, levels)))
    }

    fun apply(matrix: FloatArray, pixel: Int): Int {
        val r = (pixel shr 16 and 0xFF).toFloat()
        val g = (pixel shr 8 and 0xFF).toFloat()
        val b = (pixel and 0xFF).toFloat()
        fun row(i: Int) = (matrix[i * 5] * r + matrix[i * 5 + 1] * g + matrix[i * 5 + 2] * b + matrix[i * 5 + 4])
            .roundToInt().coerceIn(0, MAX.toInt())
        return (pixel and 0xFF000000.toInt()) or (row(0) shl 16) or (row(1) shl 8) or row(2)
    }

    fun autoAdjust(pixels: IntArray): PhotoAdjustments {
        if (pixels.isEmpty()) return PhotoAdjustments()
        val histograms = Array(3) { IntArray(CHANNELS) }
        pixels.forEach { pixel ->
            histograms[0][pixel shr 16 and 0xFF]++
            histograms[1][pixel shr 8 and 0xFF]++
            histograms[2][pixel and 0xFF]++
        }
        val clip = (pixels.size * CLIP_FRACTION).toInt()
        val levels = histograms.map { it.levels(clip) }
        return PhotoAdjustments(
            contrast = AUTO_CONTRAST,
            saturation = AUTO_SATURATION,
            sharpness = AUTO_SHARPNESS,
            red = levels[0],
            green = levels[1],
            blue = levels[2],
        )
    }

    fun sharpen(pixels: IntArray, width: Int, height: Int, amount: Float): IntArray {
        if (amount <= 0f || width < 3 || height < 3) return pixels
        val result = pixels.copyOf()
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val i = y * width + x
                val neighbours = intArrayOf(pixels[i - 1], pixels[i + 1], pixels[i - width], pixels[i + width])
                fun channel(shift: Int): Int {
                    val center = pixels[i] shr shift and 0xFF
                    val around = neighbours.sumOf { it shr shift and 0xFF }
                    return (center + amount * (4 * center - around)).roundToInt().coerceIn(0, MAX.toInt())
                }
                result[i] = (pixels[i] and 0xFF000000.toInt()) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
            }
        }
        return result
    }

    fun cropRect(width: Int, height: Int, position: Float): CropRect {
        val along = position.coerceIn(0f, 1f)
        return if (width.toFloat() / height > PHOTO_RATIO) {
            val cropWidth = (height * PHOTO_RATIO).roundToInt().coerceAtMost(width)
            CropRect(((width - cropWidth) * along).roundToInt(), 0, cropWidth, height)
        } else {
            val cropHeight = (width / PHOTO_RATIO).roundToInt().coerceAtMost(height)
            CropRect(0, ((height - cropHeight) * along).roundToInt(), width, cropHeight)
        }
    }

    private fun ChannelLevels.scale(): Float = MAX / (white - black).coerceAtLeast(1f)

    private fun ChannelLevels.offset(): Float = -black * scale()

    private fun IntArray.levels(clip: Int): ChannelLevels {
        var low = 0
        var seen = 0
        while (low < CHANNELS - 1 && seen + this[low] <= clip) seen += this[low++]
        var high = CHANNELS - 1
        seen = 0
        while (high > 0 && seen + this[high] <= clip) seen += this[high--]
        if (high - low < MIN_RANGE) return ChannelLevels()
        return ChannelLevels(black = low.toFloat().coerceAtMost(MAX_BLACK), white = high.toFloat().coerceAtLeast(MIN_WHITE))
    }

    private fun scaleMatrix(scales: FloatArray, offsets: FloatArray): FloatArray = floatArrayOf(
        scales[0], 0f, 0f, 0f, offsets[0],
        0f, scales[1], 0f, 0f, offsets[1],
        0f, 0f, scales[2], 0f, offsets[2],
        0f, 0f, 0f, 1f, 0f,
    )

    private fun saturationMatrix(saturation: Float): FloatArray {
        val inverse = 1f - saturation
        val r = LUMA_R * inverse
        val g = LUMA_G * inverse
        val b = LUMA_B * inverse
        return floatArrayOf(
            r + saturation, g, b, 0f, 0f,
            r, g + saturation, b, 0f, 0f,
            r, g, b + saturation, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun concat(outer: FloatArray, inner: FloatArray): FloatArray {
        val result = FloatArray(20)
        for (row in 0 until 4) {
            for (column in 0 until 5) {
                var sum = if (column == 4) outer[row * 5 + 4] else 0f
                for (k in 0 until 4) sum += outer[row * 5 + k] * inner[k * 5 + column]
                result[row * 5 + column] = sum
            }
        }
        return result
    }
}
