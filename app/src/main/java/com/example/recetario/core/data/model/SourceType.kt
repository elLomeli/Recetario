package com.example.recetario.core.data.model

enum class SourceType(val key: String) {
    Manual("manual"),
    Digitized("digitalizada");

    companion object {
        fun fromKey(key: String?): SourceType = entries.firstOrNull { it.key == key } ?: Manual
    }
}
