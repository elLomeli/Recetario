package com.example.recetario.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
    fun versionOneSchemaOpensWithTheCurrentDatabase() = runTest {
        helper.createDatabase(TEST_DATABASE, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO recipes (id, name, sort_key, category, notes, origin, source_type, favorite, created_at, updated_at)
                VALUES (1, 'Flan', 'flan', 'postre', '', '', 'manual', 0, 0, 0)
                """,
            )
        }

        val database = Room.databaseBuilder(context, RecetarioDatabase::class.java, TEST_DATABASE).build()
        try {
            assertEquals("Flan", database.recipeDao().getRecipe(1)?.recipe?.name)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val TEST_DATABASE = "migration-test.db"
    }
}
