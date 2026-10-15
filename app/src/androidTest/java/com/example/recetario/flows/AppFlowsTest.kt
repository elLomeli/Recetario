package com.example.recetario.flows

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.recetario.MainActivity
import com.example.recetario.R
import com.example.recetario.core.ai.AiFailure
import com.example.recetario.core.ai.ScanProcessor
import com.example.recetario.core.backup.RemoteFolder
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.database.FileRef
import com.example.recetario.core.database.ScanDao
import com.example.recetario.core.database.ScanJobEntity
import com.example.recetario.core.database.ScanPageEntity
import com.example.recetario.core.image.RecipePhotoStore
import com.example.recetario.core.quota.domain.QuotaLimit
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import com.example.recetario.feature.book.PAGE_CONTENT_TAG
import com.example.recetario.feature.book.SEARCH_RESULTS_TAG
import com.example.recetario.testing.FakeDriveClient
import com.example.recetario.testing.FakeTranscriber
import com.example.recetario.testing.TestClock
import com.example.recetario.testing.TestRoot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private const val MAX_TURNS = 8

@HiltAndroidTest
class AppFlowsTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var repository: RecipeRepository

    @Inject lateinit var scanDao: ScanDao

    @Inject lateinit var processor: ScanProcessor

    @Inject lateinit var transcriber: FakeTranscriber

    @Inject lateinit var drive: FakeDriveClient

    @Inject lateinit var fileStore: RecipeFileStore

    @Inject lateinit var photoStore: RecipePhotoStore

    @Inject lateinit var preferences: UserPreferencesRepository

    @Inject lateinit var workManager: WorkManager

    @Inject lateinit var clock: TestClock

    @Inject lateinit var root: TestRoot

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun setUp() {
        hilt.inject()
    }

    @After
    fun tearDown() {
        root.dir.deleteRecursively()
    }

    private fun recipes(): List<Recipe> = runBlocking { repository.allRecipes() }

    private fun openTab(label: Int) {
        compose.onAllNodesWithText(text(label)).onFirst().performClick()
    }

    private fun queueScan() = runBlocking {
        val page = fileStore.newScanFile()
        samplePhoto().writeTo(page, Bitmap.CompressFormat.JPEG)
        val now = clock.instant()
        scanDao.enqueue(
            ScanJobEntity(
                state = ScanJobState.Pending,
                attempts = 0,
                resultJson = null,
                errorKind = null,
                retryAt = null,
                createdAt = now,
                updatedAt = now,
            ),
            listOf(ScanPageEntity(recipeId = null, jobId = null, position = 0, file = FileRef(page.name, fileStore.sha256(page), null))),
        )
    }

    private fun openBook(name: String = Cookbook.DEFAULT_NAME) {
        compose.waitForText(name)
        compose.onNodeWithText(name).performClick()
        compose.waitForText(text(R.string.book_cover))
    }

    private fun searchResult(name: String) =
        hasText(name) and hasClickAction() and hasAnyAncestor(hasTestTag(SEARCH_RESULTS_TAG))

    private fun openRecipeFromBook(name: String) {
        openBook()
        compose.onNodeWithContentDescription(text(R.string.book_search)).performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(name)
        compose.waitFor { compose.onAllNodes(searchResult(name)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(searchResult(name)).performClick()
        compose.waitForText(text(R.string.action_cook))
    }

    @Test
    fun createInTheBookSearchDeleteAndUndo() {
        runBlocking { repository.save(Recipe(name = "Agua de jamaica")) }
        openBook()

        compose.onNodeWithText(text(R.string.action_new_recipe)).performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Flan napolitano")
        compose.onNode(hasText(text(R.string.action_save)) and hasClickAction()).performClick()

        compose.waitForText(text(R.string.recipe_saved))
        compose.waitFor {
            compose.onAllNodes(hasClickLabel(text(R.string.book_open_recipe, "Flan napolitano"))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(setOf("Agua de jamaica", "Flan napolitano"), recipes().map { it.name }.toSet())
        val home = runBlocking { repository.allCookbooks() }.single().id
        assertEquals(setOf(home), recipes().single { it.name == "Flan napolitano" }.cookbookIds)

        compose.onNodeWithContentDescription(text(R.string.book_search)).performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("flan")
        compose.waitFor { compose.onAllNodes(searchResult("Flan napolitano")).fetchSemanticsNodes().size == 1 }
        compose.onAllNodes(searchResult("Agua de jamaica")).assertCountEquals(0)
        compose.onNode(searchResult("Flan napolitano")).performClick()

        compose.onNodeWithText(text(R.string.action_delete)).performScrollTo().performClick()
        compose.onNode(hasText(text(R.string.action_delete)) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForText(text(R.string.deleted_message))
        assertEquals(listOf("Agua de jamaica"), recipes().map { it.name })

        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        compose.waitFor { recipes().any { it.name == "Flan napolitano" } }
    }

    @Test
    fun aRecipeCanBeAddedToAnotherCookbook() {
        val id = runBlocking {
            repository.saveCookbook(Cookbook(name = "Postres"))
            repository.save(Recipe(name = "Flan"))
        }
        openRecipeFromBook("Flan")

        compose.onNodeWithText(text(R.string.action_cookbooks)).performScrollTo().performClick()
        compose.onNode(hasText("Postres") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasText(text(R.string.action_save)) and hasAnyAncestor(isDialog())).performClick()

        compose.waitFor { runBlocking { repository.getRecipe(id) }?.cookbookIds?.size == 2 }
        val books = runBlocking { repository.allCookbooks() }
        assertEquals(books.map { it.id }.toSet(), runBlocking { repository.getRecipe(id) }?.cookbookIds)
    }

    @Test
    fun aLongRecipeContinuesOnTheNextPageWithoutCuttingText() {
        val ingredients = (1..28).map { "$it cucharadas de un ingrediente con un nombre bastante largo, el número $it" }
        val steps = (1..8).map { "Paso $it: mezcla con cuidado todos los ingredientes anteriores y deja reposar unos minutos más." }
        runBlocking {
            repository.save(
                Recipe(
                    name = "Mole de olla",
                    category = RecipeCategory.Lunch,
                    ingredients = ingredients.map { Ingredient(it) },
                    steps = steps,
                    notes = "Queda mejor al día siguiente.",
                ),
            )
        }
        openBook()

        val seen = mutableSetOf<String>()
        repeat(MAX_TURNS) {
            compose.waitForIdle()
            val pages = compose.onAllNodesWithTag(PAGE_CONTENT_TAG, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            (ingredients + steps).forEach { line ->
                compose.onAllNodes(hasText(line), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                    val bounds = node.boundsInRoot
                    val page = pages.first { it.left <= bounds.center.x && bounds.center.x <= it.right }
                    assertTrue("$line sale de la página", bounds.bottom <= page.bottom + 1f && bounds.top >= page.top - 1f)
                    seen += line
                }
            }
            val next = compose.onNodeWithContentDescription(text(R.string.book_next_page))
            if (SemanticsProperties.Disabled in next.fetchSemanticsNode().config) return@repeat
            next.performClick()
        }
        assertEquals((ingredients + steps).toSet(), seen)
    }

    @Test
    fun scanReviewAndSave() {
        queueScan()
        transcriber.answer = { TRANSCRIPTION }
        runBlocking { processor.processQueue() }

        openTab(R.string.nav_review)
        compose.waitForText("Pastel de elote")
        compose.onNode(hasText(text(R.string.inbox_review)) and hasClickAction()).performClick()
        compose.waitForText(text(R.string.review_title))
        compose.onNode(hasText(text(R.string.action_save)) and hasClickAction()).performClick()

        compose.waitForText(text(R.string.recipe_saved))
        compose.waitForText(text(R.string.inbox_empty_message))
        val saved = recipes().single()
        assertEquals("Pastel de elote", saved.name)
        assertEquals(SourceType.Digitized, saved.sourceType)
        assertEquals(1, saved.scanPages.size)
        assertEquals(listOf("5 elotes desgranados", "1 lata de leche condensada"), saved.ingredients.map { it.originalText })
        assertTrue(runBlocking { scanDao.observeJobs().first() }.isEmpty())
    }

    @Test
    fun theDailyQuotaPausesTheQueueAndReadingResumesAfterTheReset() {
        queueScan()
        transcriber.answer = { throw AiFailure.Quota(QuotaLimit.Daily) }
        runBlocking { processor.processQueue() }

        openTab(R.string.nav_review)
        compose.waitForText(text(R.string.quota_gemini_daily_title))
        compose.onNodeWithText("No se perdió nada", substring = true).assertExists()
        assertEquals(1, transcriber.calls)

        clock.now = QuotaResetCalculator.nextGeminiReset(clock.instant(), clock.zone).toInstant().plusSeconds(60)
        transcriber.answer = { TRANSCRIPTION }
        runBlocking { processor.processQueue() }

        compose.waitForText(text(R.string.inbox_status_ready))
        compose.waitForNoText(text(R.string.quota_gemini_daily_title))
        compose.onNodeWithText("Pastel de elote").assertExists()
    }

    @Test
    fun editAPhotoAndRestoreTheOriginal() {
        val id = runBlocking { repository.save(Recipe(name = "Flan")) }
        val first = runBlocking { requireNotNull(photoStore.setImage(id, sharedPhotoUri(context), keepOriginal = false)?.image) }

        openRecipeFromBook("Flan")
        compose.onNode(hasClickLabel(text(R.string.photo_change))).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.photo_edit)).performClick()
        compose.waitForText(text(R.string.photo_auto))
        compose.onNodeWithText(text(R.string.photo_auto)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.photo_rotate)).performScrollTo().performClick()
        compose.onNode(hasText(text(R.string.action_save)) and hasClickAction()).performClick()

        compose.waitFor { recipes().single().originalImage != null }
        val edited = recipes().single()
        assertEquals(first.sha256, edited.originalImage?.sha256)
        assertNotEquals(first.sha256, edited.image?.sha256)

        compose.waitForNoText(text(R.string.photo_auto))
        compose.onNode(hasClickLabel(text(R.string.photo_change))).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.photo_restore)).performClick()

        compose.waitFor { recipes().single().originalImage == null }
        assertEquals(first.sha256, recipes().single().image?.sha256)
        compose.waitForText(text(R.string.photo_restored))
    }

    @Test
    fun backUpNowAndRestore() {
        runBlocking {
            repository.save(Recipe(name = "Mole poblano"))
            preferences.setDriveAccount("cocina@example.com")
        }

        openTab(R.string.nav_settings)
        compose.waitForText(text(R.string.backup_account, "cocina@example.com"))
        compose.onNodeWithText(text(R.string.backup_now)).performScrollTo().performClick()
        val work = workManager.getWorkInfosForUniqueWork("manual_backup").get().single()
        requireNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setAllConstraintsMet(work.id)

        compose.waitFor { drive.files.values.any { it.folder == RemoteFolder.Root } }
        compose.waitFor { runBlocking { preferences.preferences.first().backup.lastBackupAt } != null }
        assertNull(runBlocking { preferences.preferences.first().backup.problem })

        runBlocking { repository.replaceAll(emptyList()) }
        compose.onNodeWithText(text(R.string.backup_restore)).performScrollTo().performClick()
        compose.waitForText(text(R.string.backup_choose_title))
        compose.onNode(hasClickAction() and hasAnyAncestor(isDialog()) and hasText(clock.instant().atZone(clock.zone).year.toString(), substring = true))
            .performClick()
        compose.onNode(hasText(text(R.string.backup_restore)) and hasAnyAncestor(isDialog())).performClick()

        compose.waitFor { recipes().map { it.name } == listOf("Mole poblano") }
        compose.waitForText(context.resources.getQuantityString(R.plurals.backup_restored, 1, 1))
        assertNotNull(recipes().single().createdAt)
    }
}
