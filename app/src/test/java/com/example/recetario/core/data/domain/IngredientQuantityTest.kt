package com.example.recetario.core.data.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientQuantityTest {

    private fun assertScaled(expected: String, text: String, factor: Double) =
        assertEquals(expected, IngredientQuantity.scale(text, factor))

    @Test
    fun originalServingsKeepTheTextAsWritten() {
        assertScaled("un puño de harina", "un puño de harina", 1.0)
        assertScaled("1 1/2 tazas de leche", "1 1/2 tazas de leche", 1.0)
    }

    @Test
    fun wholeNumbersScaleAndUnitsAgree() {
        assertScaled("2 tazas de azúcar", "1 taza de azúcar", 2.0)
        assertScaled("1 taza de harina", "2 tazas de harina", 0.5)
        assertScaled("375 g de mantequilla", "250 g de mantequilla", 1.5)
        assertScaled("1 kg de carne", "2 kg de carne", 0.5)
        assertScaled("2 cda. de vainilla", "1 cda. de vainilla", 2.0)
    }

    @Test
    fun fractionsDecimalsAndMixedNumbersAreRead() {
        assertScaled("1 taza de aceite", "1/2 taza de aceite", 2.0)
        assertScaled("3 cdas. de polvo de hornear", "1 1/2 cdas. de polvo de hornear", 2.0)
        assertScaled("3 tazas de agua", "1 y 1/2 tazas de agua", 2.0)
        assertScaled("3 tazas de agua", "1½ tazas de agua", 2.0)
        assertScaled("1 cebolla", "½ cebolla", 2.0)
        assertScaled("3 kg de papas", "1,5 kg de papas", 2.0)
        assertScaled("1 1/2 tazas de leche", "3/4 de taza de leche", 2.0)
    }

    @Test
    fun householdWordsAreQuantities() {
        assertScaled("2 pizcas de sal", "Una pizca de sal", 2.0)
        assertScaled("1 kilo de carne", "medio kilo de carne", 2.0)
        assertScaled("2 kilos de carne", "medio kilo de carne", 4.0)
        assertScaled("1 huevo", "dos huevos", 0.5)
        assertScaled("un poco de sal", "un poco de sal", 2.0)
    }

    @Test
    fun resultsRoundToKitchenFractions() {
        assertScaled("1 1/2 huevos", "3 huevos", 0.5)
        assertScaled("1 huevo", "3 huevos", 1.0 / 3)
        assertScaled("1/3 taza de arroz", "1 taza de arroz", 1.0 / 3)
        assertScaled("Espinazo con lomo 1/2", "Espinazo con lomo 1/4", 2.0)
        assertScaled("elote tierno 6", "elote tierno 3", 2.0)
        assertScaled("1/8 taza de arroz", "1 taza de arroz", 0.05)
        assertScaled("10 tazas de caldo", "4 tazas de caldo", 2.6)
        assertScaled("15 tortillas", "12 tortillas", 1.25)
    }

    @Test
    fun nounsChangeBetweenSingularAndPlural() {
        assertScaled("2 limones", "1 limón", 2.0)
        assertScaled("1 limón", "2 limones", 0.5)
        assertScaled("3 nueces", "1 nuez", 3.0)
        assertScaled("1 pan", "2 panes", 0.5)
        assertScaled("2 frijoles", "1 frijol", 2.0)
    }

    @Test
    fun rangesScaleBothEnds() {
        assertScaled("4-6 chiles serranos", "2-3 chiles serranos", 2.0)
        assertScaled("4 a 6 chiles", "2 a 3 chiles", 2.0)
    }

    @Test
    fun onlyTheFirstRealQuantityChanges() {
        assertScaled("2 latas de 400 g de tomate", "1 lata de 400 g de tomate", 2.0)
        assertScaled("Pechuga de pollo, 4 piezas", "Pechuga de pollo, 2 piezas", 2.0)
        assertScaled("Huevos (6)", "Huevos (3)", 2.0)
    }

    @Test
    fun textWithoutQuantityStaysTheSame() {
        assertScaled("Sal al gusto", "Sal al gusto", 2.0)
        assertScaled("Leche al 3% de grasa", "Leche al 3% de grasa", 2.0)
        assertScaled("Papel para hornear a 180°", "Papel para hornear a 180°", 2.0)
        assertScaled("Aceite para freír", "Aceite para freír", 2.0)
    }
}
