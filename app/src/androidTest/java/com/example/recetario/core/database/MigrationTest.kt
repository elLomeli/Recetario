package com.example.recetario.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.core.data.model.Cookbook
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RecetarioDatabase::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        context.deleteDatabase(TEST_DATABASE)
    }

    @Test
    fun versionOneRecipesEndUpInTheFirstCookbook() = runTest {
        helper.createDatabase(TEST_DATABASE, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO recipes (id, name, sort_key, category, notes, origin, source_type, favorite, created_at, updated_at)
                VALUES (1, 'Flan', 'flan', 'postre', '', '', 'manual', 0, 0, 0)
                """,
            )
        }

        helper.runMigrationsAndValidate(TEST_DATABASE, 2, true, MIGRATION_1_2).close()

        val database = Room.databaseBuilder(context, RecetarioDatabase::class.java, TEST_DATABASE)
            .addMigrations(MIGRATION_1_2)
            .build()
        try {
            val flan = database.recipeDao().getRecipe(1)
            assertEquals("Flan", flan?.recipe?.name)
            assertEquals(listOf(1L), flan?.cookbookIds)
            assertEquals(listOf(Cookbook.DEFAULT_NAME), database.recipeDao().observeCookbooks().first().map { it.name })
        } finally {
            database.close()
        }
    }

    private companion object {
        const val TEST_DATABASE = "migration-test.db"
    }
}
