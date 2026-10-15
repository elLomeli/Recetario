package com.example.recetario.core.backup.domain

import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupDomainTest {

    private val mole = Recipe(
        id = 7,
        name = "Mole poblano",
        category = RecipeCategory.Lunch,
        servings = 10,
        prepMinutes = 60,
        cookMinutes = 120,
        ingredients = listOf(
            Ingredient("1/2 kilo de chile mulato", 0.5, "kg", "chile mulato"),
            Ingredient("sal al gusto", null, "al gusto", "sal"),
        ),
        steps = listOf("Tostar los chiles.", "Moler con el chocolate.\nSazonar."),
        notes = "Receta de la abuela Rosa",
        origin = "Puebla",
        sourceType = SourceType.Digitized,
        favorite = true,
        image = StoredFile("image.webp", "a1"),
        originalImage = StoredFile("original.webp", "b2"),
        scanPages = listOf(StoredFile("page1.jpg", "c3"), StoredFile("page2.jpg", "d4")),
        createdAt = Instant.ofEpochMilli(1_000),
        updatedAt = Instant.ofEpochMilli(2_000),
        cookbookIds = setOf(1, 2),
    )

    private val cookbooks = listOf(
        Cookbook(id = 1, name = "Mi recetario"),
        Cookbook(id = 2, name = "De la abuela", color = CookbookColor.Forest, position = 1),
    )

    @Test
    fun anExportReadsBackWithoutLosingAnything() {
        val recipes = listOf(mole, Recipe(id = 8, name = "Agua de jamaica"))

        val text = BackupFormat.encode(recipes, Instant.ofEpochSecond(5), cookbooks)

        assertEquals(BackupContent(recipes, cookbooks), BackupFormat.decode(text))
    }

    @Test
    fun exportsMadeBeforeCookbooksStillRestore() {
        val text = """{"schemaVersion":1,"createdAt":0,"recipes":[{"id":3,"name":"Flan","category":"postre","sourceType":"manual"}]}"""

        val content = BackupFormat.decode(text)

        assertEquals(listOf("Flan"), content.recipes.map { it.name })
        assertEquals(emptySet<Long>(), content.recipes.single().cookbookIds)
        assertEquals(emptyList<Cookbook>(), content.cookbooks)
    }

    @Test
    fun repeatedCookbooksAreRejected() {
        val text = BackupFormat.encode(listOf(mole), Instant.EPOCH, cookbooks + cookbooks.first())

        assertThrows(InvalidBackupException::class.java) { BackupFormat.decode(text) }
    }

    @Test
    fun exportsFromANewerVersionAreRejected() {
        val newer = BackupFormat.encode(listOf(mole), Instant.EPOCH).replace("\"schemaVersion\":${BackupFormat.SCHEMA_VERSION}", "\"schemaVersion\":99")

        assertThrows(InvalidBackupException::class.java) { BackupFormat.decode(newer) }
    }

    @Test
    fun damagedExportsAreRejected() {
        assertThrows(InvalidBackupException::class.java) { BackupFormat.decode("{\"recetas\": ") }
        assertThrows(InvalidBackupException::class.java) { BackupFormat.decode("[]") }
    }

    @Test
    fun exportsAreNamedByDay() {
        assertEquals("recetas-2026-10-14.json", BackupFormat.exportName(LocalDate.of(2026, 10, 14)))
        assertEquals(LocalDate.of(2026, 10, 14), BackupFormat.dateOf("recetas-2026-10-14.json"))
        assertNull(BackupFormat.dateOf("recetas-ayer.json"))
        assertNull(BackupFormat.dateOf("notas-2026-10-14.json"))
    }

    @Test
    fun everyFileOfARecipeIsBackedUpWithItsKind() {
        assertEquals(
            listOf(
                BackupFile("image.webp", "a1", FileKind.Image),
                BackupFile("original.webp", "b2", FileKind.OriginalImage),
                BackupFile("page1.jpg", "c3", FileKind.Scan),
                BackupFile("page2.jpg", "d4", FileKind.Scan),
            ),
            mole.backupFiles(),
        )
    }

    @Test
    fun onlyNewOrChangedFilesAreUploaded() {
        val local = listOf(
            BackupFile("same.webp", "1", FileKind.Image),
            BackupFile("changed.webp", "2", FileKind.Image),
            BackupFile("new.jpg", "3", FileKind.Scan),
            BackupFile("new.jpg", "3", FileKind.Scan),
        )
        val remote = listOf(
            RemoteFile("a", "same.webp", "1"),
            RemoteFile("b", "changed.webp", "old"),
            RemoteFile("c", "gone.webp", "9"),
        )

        assertEquals(listOf("changed.webp", "new.jpg"), BackupPlanner.toUpload(local, remote).map { it.name })
    }

    @Test
    fun onlyTheSevenMostRecentDailyExportsAreKept() {
        val names = (1..10).map { "recetas-2026-10-%02d.json".format(it) } + "otra-cosa.json"

        val kept = BackupPlanner.exportsToKeep(names)

        assertEquals((4..10).map { "recetas-2026-10-%02d.json".format(it) }.toSet(), kept)
    }

    @Test
    fun filesNoKeptExportUsesAreDeleted() {
        val remote = listOf(RemoteFile("a", "keep.webp", "1"), RemoteFile("b", "old.webp", "2"))

        assertEquals(listOf("old.webp"), BackupPlanner.unreferenced(remote, setOf("keep.webp")).map { it.name })
    }
}
