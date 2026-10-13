package com.example.recetario.feature.detail.domain

import com.example.recetario.core.data.model.Ingredient
import org.junit.Assert.assertEquals
import org.junit.Test

class StepIngredientMatcherTest {

    private val ingredients = listOf(
        Ingredient("5 elotes desgranados"),
        Ingredient("1 lata de leche condensada"),
        Ingredient("1/2 taza de aceite"),
        Ingredient("3 huevos"),
        Ingredient("1 1/2 cdas. de polvo de hornear"),
        Ingredient("una pizca de sal"),
        Ingredient("1 taza de azúcar"),
        Ingredient("2 jitomates"),
        Ingredient("2 dientes de ajo picados", name = "ajo"),
    )

    private fun matches(step: String) = StepIngredientMatcher.match(step, ingredients)

    @Test
    fun findsIngredientsMentionedInTheStep() {
        assertEquals(listOf(0, 1, 2), matches("Licuar los elotes con la leche y el aceite."))
        assertEquals(listOf(3, 4, 5), matches("Agregar los huevos, el polvo y la sal."))
    }

    @Test
    fun ignoresAccentsCaseAndNumber() {
        assertEquals(listOf(6), matches("Agrega el AZUCAR poco a poco."))
        assertEquals(listOf(7), matches("Licúa el jitomate."))
    }

    @Test
    fun prefersTheNormalizedName() {
        assertEquals(listOf(8), matches("Sofríe el ajo hasta que dore."))
    }

    @Test
    fun cookingVerbsAndUnitsDoNotMatch() {
        assertEquals(emptyList<Int>(), matches("Hornear 30 minutos."))
        assertEquals(emptyList<Int>(), matches("Mide una taza y una cucharada."))
    }
}
