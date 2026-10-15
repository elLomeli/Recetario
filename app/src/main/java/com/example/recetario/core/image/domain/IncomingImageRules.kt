package com.example.recetario.core.image.domain

enum class ImageProblem { Unsupported, TooLarge, Corrupt, NoSpace }

object IncomingImageRules {

    const val MAX_BYTES = 20L * 1024 * 1024
    const val MAX_SIDE_PX = 1600
    const val WEBP_QUALITY = 85

    private val supportedTypes = setOf(
        "image/jpeg",
        "image/png",
        "image/webp",
        "image/heic",
        "image/heif",
        "image/avif",
    )

    fun check(mimeType: String?, sizeBytes: Long?): ImageProblem? = when {
        mimeType?.lowercase() !in supportedTypes -> ImageProblem.Unsupported
        sizeBytes != null && sizeBytes > MAX_BYTES -> ImageProblem.TooLarge
        else -> null
    }

    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= MAX_SIDE_PX) return width to height
        val scale = MAX_SIDE_PX.toDouble() / longest
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }
}
