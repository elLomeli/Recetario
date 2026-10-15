package com.example.recetario.core.data.model

import java.time.Instant

data class StoredFile(
    val name: String,
    val sha256: String,
    val driveFileId: String? = null,
)

data class Ingredient(
    val originalText: String,
    val quantity: Double? = null,
    val unit: String? = null,
    val name: String? = null,
)

data class Recipe(
    val id: Long = 0,
    val name: String,
    val category: RecipeCategory = RecipeCategory.Other,
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val origin: String = "",
    val sourceType: SourceType = SourceType.Manual,
    val favorite: Boolean = false,
    val image: StoredFile? = null,
    val originalImage: StoredFile? = null,
    val scanPages: List<StoredFile> = emptyList(),
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val cookbookIds: Set<Long> = emptySet(),
) {
    val fileNames: Set<String>
        get() = buildSet {
            image?.let { add(it.name) }
            originalImage?.let { add(it.name) }
            scanPages.forEach { add(it.name) }
        }
}
