package com.example.recetario.core.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TranscriptionDto(
    @SerialName("titulo") val title: String? = null,
    @SerialName("porciones") val servings: Double? = null,
    @SerialName("tiempo_preparacion_min") val prepMinutes: Double? = null,
    @SerialName("tiempo_coccion_min") val cookMinutes: Double? = null,
    @SerialName("categoria") val category: String? = null,
    @SerialName("ingredientes") val ingredients: List<IngredientDto> = emptyList(),
    @SerialName("pasos") val steps: List<String> = emptyList(),
    @SerialName("notas") val notes: String? = null,
)

@Serializable
data class IngredientDto(
    @SerialName("texto_original") val originalText: String? = null,
    @SerialName("cantidad") val quantity: Double? = null,
    @SerialName("unidad") val unit: String? = null,
    @SerialName("nombre") val name: String? = null,
)
