package com.example.recetario.core.data

import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecipeFileStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-10-12T18:00:00Z")
    private val store by lazy { RecipeFileStore(folder.root, Dispatchers.Unconfined, Clock.fixed(now, ZoneOffset.UTC)) }

    private fun File.withContent(lastModified: Instant = now): File = apply {
        writeText("contenido")
        setLastModified(lastModified.toEpochMilli())
    }

    @Test
    fun newFilesGetUuidNamesInsideTheirFolders() {
        val image = store.newImageFile()
        val original = store.newOriginalImageFile()
        val scan = store.newScanFile()

        assertEquals(File(folder.root, "recipe_images"), image.parentFile)
        assertEquals(File(folder.root, "recipe_images/originals"), original.parentFile)
        assertEquals(File(folder.root, "recipe_scans"), scan.parentFile)
        assertTrue(image.name.endsWith(".webp") && RecipeFileStore.isValidName(image.name))
        assertTrue(original.name.endsWith(".webp") && RecipeFileStore.isValidName(original.name))
        assertTrue(scan.name.endsWith(".jpg") && RecipeFileStore.isValidName(scan.name))
        assertEquals(store.imageFile(image.name), image)
    }

    @Test
    fun namesThatCouldEscapeTheFoldersAreRejected() {
        val uuid = "0f8fad5b-d9cb-469f-a165-70867728950e"
        listOf("../recetario.db", "../$uuid.webp", "originals/$uuid.webp", "$uuid.png", "$uuid.webp ", "").forEach { name ->
            assertFalse(RecipeFileStore.isValidName(name))
            assertThrows(IllegalArgumentException::class.java) { store.imageFile(name) }
        }
    }

    @Test
    fun sha256MatchesTheKnownDigest() = runTest {
        val file = store.newImageFile().apply { writeText("abc") }

        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", store.sha256(file))
    }

    @Test
    fun deleteRemovesNamedFilesAndIgnoresInvalidNames() = runTest {
        val image = store.newImageFile().withContent()
        val scan = store.newScanFile().withContent()
        val outside = File(folder.root, "keep.webp").withContent()

        store.delete(listOf(image.name, "../keep.webp"))

        assertFalse(image.exists())
        assertTrue(scan.exists())
        assertTrue(outside.exists())
    }

    @Test
    fun deleteOrphansKeepsReferencedAndRecentFiles() = runTest {
        val old = now.minus(RecipeFileStore.orphanMinimumAge).minus(Duration.ofMinutes(1))
        val referenced = store.newImageFile().withContent(old)
        val orphanOriginal = store.newOriginalImageFile().withContent(old)
        val orphanScan = store.newScanFile().withContent(old)
        val recent = store.newImageFile().withContent(now.minus(Duration.ofMinutes(5)))

        val deleted = store.deleteOrphans(setOf(referenced.name))

        assertEquals(2, deleted)
        assertTrue(referenced.exists())
        assertTrue(recent.exists())
        assertFalse(orphanOriginal.exists())
        assertFalse(orphanScan.exists())
    }
}
