package com.example.recetario.core.data.domain

import com.example.recetario.core.data.model.Ingredient
import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientParserTest {

    private fun assertParsed(text: String, quantity: Double?, unit: String?, name: String?) {
        assertEquals(Ingredient(text, quantity, unit, name), IngredientParser.parse(text))
    }

    @Test
    fun readsNumbersUnitsAndNames() {
        assertParsed("2 tazas de harina", 2.0, "taza", "harina")
        assertParsed("3 huevos", 3.0, null, "huevos")
        assertParsed("1 lata de leche condensada", 1.0, "lata", "leche condensada")
        assertParsed("2 dientes de ajo", 2.0, "diente", "ajo")
        assertParsed("1 cucharadita de vainilla", 1.0, "cucharadita", "vainilla")
    }

    @Test
    fun readsFractionsAndDecimals() {
        assertParsed("1 1/2 cdas. de polvo de hornear", 1.5, "cucharada", "polvo de hornear")
        assertParsed("½ kg de carne molida", 0.5, "kg", "carne molida")
        assertParsed("1½ taza de leche", 1.5, "taza", "leche")
        assertParsed("1/4 de taza de crema", 0.25, "taza", "crema")
        assertParsed("2,5 kg de papas", 2.5, "kg", "papas")
        assertParsed("0 tazas de leche", 0.0, "taza", "leche")
    }

    @Test
    fun readsQuantitiesWrittenAsWords() {
        assertParsed("media taza de azúcar", 0.5, "taza", "azúcar")
        assertParsed("un cuarto de taza de leche", 0.25, "taza", "leche")
        assertParsed("tres cuartos de taza de aceite", 0.75, "taza", "aceite")
        assertParsed("una taza y media de harina", 1.5, "taza", "harina")
        assertParsed("una pizca de sal", 1.0, "pizca", "sal")
        assertParsed("un puño de harina", 1.0, "puño", "harina")
    }

    @Test
    fun keepsToTasteWithoutAQuantity() {
        assertParsed("Sal al gusto", null, IngredientParser.TO_TASTE, "sal")
        assertParsed("Sal y pimienta al gusto", null, IngredientParser.TO_TASTE, "sal y pimienta")
        assertParsed("Azúcar c/s", null, IngredientParser.TO_TASTE, "azúcar")
    }

    @Test
    fun handlesAbbreviationsBulletsAndOtherLayouts() {
        assertParsed("- 2 Tz. de Leche", 2.0, "taza", "leche")
        assertParsed("500g de mantequilla", 500.0, "g", "mantequilla")
        assertParsed("Harina: 2 tazas", 2.0, "taza", "harina")
        assertParsed("2 a 3 chiles serranos", 2.0, null, "chiles serranos")
        assertParsed("1 cucharada sopera de aceite", 1.0, "cucharada", "aceite")
    }

    @Test
    fun readsQuantitiesWrittenAtTheEnd() {
        assertParsed("Espinazo con lomo 1/4", 0.25, null, "espinazo con lomo")
        assertParsed("elote tierno 3", 3.0, null, "elote tierno")
        assertParsed("chiles de rellenar 2", 2.0, null, "chiles de rellenar")
        assertParsed("Harina 2 tazas", 2.0, "taza", "harina")
    }

    @Test
    fun leavesTextWithoutQuantitiesAsAName() {
        assertParsed("Aceite para freír", null, null, "aceite para freír")
        assertParsed("Un poco de sal", null, null, "un poco de sal")
        assertParsed("Unas gotas de limón", null, null, "unas gotas de limón")
    }

    @Test
    fun alwaysKeepsTheOriginalText() {
        val text = "Un puño de harina, cernida"

        assertEquals(text, IngredientParser.parse(text).originalText)
    }
}
