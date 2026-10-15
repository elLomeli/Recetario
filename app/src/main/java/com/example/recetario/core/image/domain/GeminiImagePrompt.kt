package com.example.recetario.core.image.domain

import com.example.recetario.core.data.model.Recipe

object GeminiImagePrompt {

    private const val MAIN_INGREDIENTS = 5

    const val ENHANCE = "Mejora esta foto de comida para un recetario: luz, color, presentación y fondo limpio, " +
        "sin cambiar el platillo."

    fun create(recipe: Recipe): String {
        val ingredients = recipe.ingredients
            .mapNotNull { it.name ?: it.originalText.takeIf(String::isNotBlank) }
            .distinct()
            .take(MAIN_INGREDIENTS)
        val withIngredients = if (ingredients.isEmpty()) "" else ", preparado con ${ingredients.joinToString(", ")}"
        return "Fotografía profesional de comida: ${recipe.name}$withIngredients. " +
            "El platillo servido y listo para comer, con luz natural, sin texto, sin personas y sin marcas."
    }
}
