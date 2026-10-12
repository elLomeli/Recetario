package com.example.recetario.core.data.domain

import java.text.Normalizer

object SearchQuerySanitizer {

    private const val MAX_TERMS = 8
    private const val MAX_TERM_LENGTH = 40
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    fun toMatchQuery(raw: String): String? =
        Normalizer.normalize(raw, Normalizer.Form.NFC)
            .lowercase()
            .split(separators)
            .filter { it.isNotEmpty() }
            .take(MAX_TERMS)
            .map { it.take(MAX_TERM_LENGTH) }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" ") { "$it*" }
}
