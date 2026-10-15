package com.example.recetario.core.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import java.time.Instant

data class FileRef(
    val name: String,
    val sha256: String,
    @ColumnInfo(name = "drive_id") val driveId: String?,
)

@Entity(
    tableName = "recipes",
    indices = [
        Index("category"),
        Index("source_type"),
        Index("favorite"),
        Index("sort_key"),
        Index("updated_at"),
    ],
)
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_key") val sortKey: String,
    val category: RecipeCategory,
    val servings: Int?,
    @ColumnInfo(name = "prep_minutes") val prepMinutes: Int?,
    @ColumnInfo(name = "cook_minutes") val cookMinutes: Int?,
    val notes: String,
    val origin: String,
    @ColumnInfo(name = "source_type") val sourceType: SourceType,
    val favorite: Boolean,
    @Embedded(prefix = "image_") val image: FileRef?,
    @Embedded(prefix = "original_image_") val originalImage: FileRef?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "ingredients",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipe_id")],
)
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    val position: Int,
    @ColumnInfo(name = "original_text") val originalText: String,
    val quantity: Double?,
    val unit: String?,
    val name: String?,
)

@Entity(
    tableName = "steps",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipe_id")],
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    val position: Int,
    val text: String,
)

@Entity(tableName = "scan_jobs", indices = [Index("state")])
data class ScanJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val state: ScanJobState,
    val attempts: Int,
    @ColumnInfo(name = "result_json") val resultJson: String?,
    @ColumnInfo(name = "error_kind") val errorKind: String?,
    @ColumnInfo(name = "retry_at") val retryAt: Instant?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "scan_pages",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ScanJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["job_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipe_id"), Index("job_id")],
)
data class ScanPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long?,
    @ColumnInfo(name = "job_id") val jobId: Long?,
    val position: Int,
    @Embedded(prefix = "file_") val file: FileRef,
)

@Entity(tableName = "cookbooks")
data class CookbookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: String,
    val position: Int,
)

@Entity(
    tableName = "cookbook_recipes",
    primaryKeys = ["cookbook_id", "recipe_id"],
    foreignKeys = [
        ForeignKey(
            entity = CookbookEntity::class,
            parentColumns = ["id"],
            childColumns = ["cookbook_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipe_id")],
)
data class CookbookRecipeEntity(
    @ColumnInfo(name = "cookbook_id") val cookbookId: Long,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
)

data class CookbookRow(
    val id: Long,
    val name: String,
    val color: String,
    val position: Int,
    val recipeCount: Int,
)

@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])
@Entity(tableName = "recipes_fts")
data class RecipeFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val name: String,
    val ingredients: String,
)

data class RecipeWithDetails(
    @Embedded val recipe: RecipeEntity,
    @Relation(parentColumn = "id", entityColumn = "recipe_id") val ingredients: List<IngredientEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipe_id") val steps: List<StepEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipe_id") val scanPages: List<ScanPageEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "recipe_id",
        entity = CookbookRecipeEntity::class,
        projection = ["cookbook_id"],
    )
    val cookbookIds: List<Long>,
)

data class RecipeSummaryRow(
    val id: Long,
    val name: String,
    val category: RecipeCategory,
    val totalMinutes: Int?,
    val servings: Int?,
    val imageFileName: String?,
    val favorite: Boolean,
    val sourceType: SourceType,
)

data class ScanJobWithPages(
    @Embedded val job: ScanJobEntity,
    @Relation(parentColumn = "id", entityColumn = "job_id") val pages: List<ScanPageEntity>,
)
