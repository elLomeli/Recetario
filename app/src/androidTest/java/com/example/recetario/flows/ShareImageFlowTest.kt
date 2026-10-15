package com.example.recetario.flows

import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.image.domain.PendingImageRequest
import com.example.recetario.feature.photo.ShareImageActivity
import com.example.recetario.testing.TestClock
import com.example.recetario.testing.TestRoot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class ShareImageFlowTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @Inject lateinit var repository: RecipeRepository

    @Inject lateinit var preferences: UserPreferencesRepository

    @Inject lateinit var clock: TestClock

    @Inject lateinit var root: TestRoot

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        hilt.inject()
    }

    @After
    fun tearDown() {
        root.dir.deleteRecursively()
    }

    private fun share() = ActivityScenario.launch<ShareImageActivity>(
        Intent(context, ShareImageActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, sharedPhotoUri(context))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )

    @Test
    fun anImageFromGeminiIsAssignedToTheRecipeThatAskedForIt() {
        val id = runBlocking { repository.save(Recipe(name = "Flan napolitano")) }
        runBlocking { preferences.setPendingImageRequest(PendingImageRequest(id, clock.instant())) }

        share().use {
            compose.waitForText(context.getString(R.string.share_use_for, "Flan napolitano"))
            assertNull(runBlocking { repository.getRecipe(id) }?.image)

            compose.onNodeWithText(context.getString(R.string.share_use)).performClick()

            compose.waitFor { runBlocking { repository.getRecipe(id) }?.image != null }
            compose.waitFor { runBlocking { preferences.preferences.first().pendingImageRequest } == null }
        }
    }

    @Test
    fun withoutARequestTheRecipeIsChosenAndConfirmed() {
        val id = runBlocking {
            repository.save(Recipe(name = "Arroz rojo"))
            repository.save(Recipe(name = "Mole poblano"))
        }

        share().use {
            compose.waitForText("Mole poblano")
            compose.onNodeWithText("Mole poblano").performClick()
            compose.waitForText(context.getString(R.string.share_replace_note))
            assertNull(runBlocking { repository.getRecipe(id) }?.image)

            compose.onNodeWithText(context.getString(R.string.share_use)).performClick()

            compose.waitFor { runBlocking { repository.getRecipe(id) }?.image != null }
        }
    }
}
