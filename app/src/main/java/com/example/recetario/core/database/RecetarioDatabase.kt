package com.example.recetario.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        RecipeEntity::class,
        IngredientEntity::class,
        StepEntity::class,
        ScanJobEntity::class,
        ScanPageEntity::class,
        RecipeFtsEntity::class,
        CookbookEntity::class,
        CookbookRecipeEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class RecetarioDatabase : RoomDatabase() {

    abstract fun recipeDao(): RecipeDao

    abstract fun scanDao(): ScanDao

    companion object {
        const val NAME = "recetario.db"
    }
}
