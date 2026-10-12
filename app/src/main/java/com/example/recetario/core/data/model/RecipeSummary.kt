package com.example.recetario.core.data.model

data class RecipeSummary(
    val id: Long,
    val name: String,
    val category: RecipeCategory,
    val totalMinutes: Int?,
    val servings: Int?,
    val imageFileName: String?,
    val favorite: Boolean,
    val sourceType: SourceType,
)

data class RecipeFilter(
    val query: String = "",
    val category: RecipeCategory? = null,
    val sourceType: SourceType? = null,
    val favoritesOnly: Boolean = false,
)

enum class RecipeSort(val key: String) {
    Recent("recent"),
    Name("name"),
    TotalTime("time");

    companion object {
        fun fromKey(key: String?): RecipeSort = entries.firstOrNull { it.key == key } ?: Recent
    }
}
