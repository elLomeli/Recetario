package com.example.recetario.core.data.model

enum class CookbookColor(val key: String) {
    Burgundy("vino"),
    Forest("bosque"),
    Navy("marino"),
    Mustard("mostaza"),
    Terracotta("barro"),
    Chocolate("chocolate");

    companion object {
        fun fromKey(key: String?): CookbookColor = entries.firstOrNull { it.key == key } ?: Burgundy
    }
}

data class Cookbook(
    val id: Long = 0,
    val name: String,
    val color: CookbookColor = CookbookColor.Burgundy,
    val position: Int = 0,
    val recipeCount: Int = 0,
) {
    companion object {
        const val DEFAULT_NAME = "Mi recetario"
        const val MAX_NAME_LENGTH = 40
    }
}
