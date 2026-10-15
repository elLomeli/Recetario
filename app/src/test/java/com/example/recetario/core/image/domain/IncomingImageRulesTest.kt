package com.example.recetario.core.image.domain

import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingImageRulesTest {

    @Test
    fun commonPhotoFormatsAreAccepted() {
        listOf("image/jpeg", "image/png", "image/webp", "image/heic", "IMAGE/JPEG").forEach {
            assertNull(it, IncomingImageRules.check(it, 1_000))
        }
    }

    @Test
    fun anythingThatIsNotAPhotoIsRejected() {
        listOf(null, "text/plain", "image/svg+xml", "application/pdf", "video/mp4").forEach {
            assertEquals(it, ImageProblem.Unsupported, IncomingImageRules.check(it, 1_000))
        }
    }

    @Test
    fun imagesOverTwentyMegabytesAreRejected() {
        assertEquals(ImageProblem.TooLarge, IncomingImageRules.check("image/jpeg", IncomingImageRules.MAX_BYTES + 1))
        assertNull(IncomingImageRules.check("image/jpeg", IncomingImageRules.MAX_BYTES))
        assertNull(IncomingImageRules.check("image/jpeg", null))
    }

    @Test
    fun bigImagesShrinkToSixteenHundredPixelsKeepingTheirShape() {
        assertEquals(1600 to 1200, IncomingImageRules.targetSize(4000, 3000))
        assertEquals(900 to 1600, IncomingImageRules.targetSize(1800, 3200))
        assertEquals(800 to 600, IncomingImageRules.targetSize(800, 600))
    }

    @Test
    fun theGeminiDescriptionNamesTheDishAndItsMainIngredients() {
        val recipe = Recipe(
            name = "Mole poblano",
            ingredients = listOf(
                Ingredient("3 chiles mulatos", quantity = 3.0, name = "chiles mulatos"),
                Ingredient("1 tablilla de chocolate", quantity = 1.0, unit = "tablilla", name = "chocolate"),
                Ingredient("sal al gusto"),
            ),
        )

        val prompt = GeminiImagePrompt.create(recipe)

        assertTrue(prompt.startsWith("Fotografía profesional de comida: Mole poblano, preparado con chiles mulatos, chocolate, sal al gusto."))
        listOf("luz natural", "sin texto", "sin personas", "sin marcas").forEach { assertTrue(it, it in prompt) }
    }

    @Test
    fun theGeminiDescriptionOnlyUsesTheNameAndIngredients() {
        val recipe = Recipe(name = "Flan", notes = "Teléfono de la tía: 555 1234", origin = "Calle Falsa 123")

        val prompt = GeminiImagePrompt.create(recipe)

        assertFalse("555" in prompt)
        assertFalse("Calle" in prompt)
    }
}
