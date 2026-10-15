package com.example.recetario.core.backup.domain

import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class InvalidBackupException(cause: Throwable? = null) : IllegalArgumentException(cause)

@Serializable
data class BackupExport(
    val schemaVersion: Int,
    val createdAt: Long,
    val recipes: List<ExportedRecipe>,
)

@Serializable
data class ExportedRecipe(
    val id: Long,
    val name: String,
    val category: String,
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val ingredients: List<ExportedIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val origin: String = "",
    val sourceType: String,
    val favorite: Boolean = false,
    val image: ExportedFile? = null,
    val originalImage: ExportedFile? = null,
    val scanPages: List<ExportedFile> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
)

@Serializable
data class ExportedIngredient(
    val originalText: String,
    val quantity: Double? = null,
    val unit: String? = null,
    val name: String? = null,
)

@Serializable
data class ExportedFile(val name: String, val sha256: String)

object BackupFormat {

    const val SCHEMA_VERSION = 1
    private const val PREFIX = "recetas-"
    private const val SUFFIX = ".json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun exportName(date: LocalDate): String = "$PREFIX$date$SUFFIX"

    fun dateOf(name: String): LocalDate? {
        if (!name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) return null
        return try {
            LocalDate.parse(name.removePrefix(PREFIX).removeSuffix(SUFFIX))
        } catch (e: DateTimeParseException) {
            null
        }
    }

    fun encode(recipes: List<Recipe>, createdAt: Instant): String = json.encodeToString(
        BackupExport.serializer(),
        BackupExport(SCHEMA_VERSION, createdAt.toEpochMilli(), recipes.map { it.toExported() }),
    )

    fun decode(text: String): List<Recipe> {
        val export = try {
            json.decodeFromString(BackupExport.serializer(), text)
        } catch (e: SerializationException) {
            throw InvalidBackupException(e)
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException(e)
        }
        if (export.schemaVersion !in 1..SCHEMA_VERSION) throw InvalidBackupException()
        return export.recipes.map { it.toRecipe() }
    }

    private fun Recipe.toExported() = ExportedRecipe(
        id = id,
        name = name,
        category = category.key,
        servings = servings,
        prepMinutes = prepMinutes,
        cookMinutes = cookMinutes,
        ingredients = ingredients.map { ExportedIngredient(it.originalText, it.quantity, it.unit, it.name) },
        steps = steps,
        notes = notes,
        origin = origin,
        sourceType = sourceType.key,
        favorite = favorite,
        image = image?.toExported(),
        originalImage = originalImage?.toExported(),
        scanPages = scanPages.map { it.toExported() },
        createdAt = createdAt?.toEpochMilli(),
        updatedAt = updatedAt?.toEpochMilli(),
    )

    private fun ExportedRecipe.toRecipe() = Recipe(
        id = id,
        name = name,
        category = RecipeCategory.fromKey(category),
        servings = servings,
        prepMinutes = prepMinutes,
        cookMinutes = cookMinutes,
        ingredients = ingredients.map { Ingredient(it.originalText, it.quantity, it.unit, it.name) },
        steps = steps,
        notes = notes,
        origin = origin,
        sourceType = SourceType.fromKey(sourceType),
        favorite = favorite,
        image = image?.toStored(),
        originalImage = originalImage?.toStored(),
        scanPages = scanPages.map { it.toStored() },
        createdAt = createdAt?.let(Instant::ofEpochMilli),
        updatedAt = updatedAt?.let(Instant::ofEpochMilli),
    )

    private fun StoredFile.toExported() = ExportedFile(name, sha256)

    private fun ExportedFile.toStored() = StoredFile(name, sha256)
}
