package com.example.recetario.core.data.model

enum class RecipeCategory(val key: String) {
    Breakfast("desayuno"),
    Lunch("comida"),
    Dinner("cena"),
    Dessert("postre"),
    Drink("bebida"),
    Other("otro");

    companion object {
        fun fromKey(key: String?): RecipeCategory = entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: Other
    }
}
