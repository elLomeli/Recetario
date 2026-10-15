package com.example.recetario.core.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cookbooks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `color` TEXT NOT NULL, `position` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cookbook_recipes` (`cookbook_id` INTEGER NOT NULL, `recipe_id` INTEGER NOT NULL, " +
                "PRIMARY KEY(`cookbook_id`, `recipe_id`), " +
                "FOREIGN KEY(`cookbook_id`) REFERENCES `cookbooks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`recipe_id`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_cookbook_recipes_recipe_id` ON `cookbook_recipes` (`recipe_id`)",
        )
        db.insertDefaultCookbook()
        db.execSQL("INSERT INTO cookbook_recipes (cookbook_id, recipe_id) SELECT 1, id FROM recipes")
    }
}

val CreateDefaultCookbook = object : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) = db.insertDefaultCookbook()
}

private fun SupportSQLiteDatabase.insertDefaultCookbook() = execSQL(
    "INSERT INTO cookbooks (id, name, color, position) VALUES (1, ?, ?, 0)",
    arrayOf(Cookbook.DEFAULT_NAME, CookbookColor.Burgundy.key),
)
