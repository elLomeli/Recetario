package com.example.recetario.feature.detail.domain

import com.example.recetario.core.data.model.Ingredient
import java.text.Normalizer

object StepIngredientMatcher {

    private const val MIN_WORD_LENGTH = 3
    private val combiningMarks = Regex("\\p{Mn}+")
    private val nonLetters = Regex("[^\\p{L}]+")

    private val ignoredWords = setOf(
        "del", "las", "los", "una", "uno", "unos", "unas", "con", "sin", "para", "por", "que", "bien", "cada",
        "taza", "cucharada", "cucharadita", "pizca", "gramo", "kilo", "litro", "mililitro", "lata", "sobre",
        "paquete", "pieza", "rebanada", "diente", "rama", "hoja", "manojo", "chorrito", "puno", "vaso", "cubo",
        "barra", "onza", "libra", "docena", "medio", "media", "dos", "tres", "cuatro", "cinco", "seis", "siete",
        "ocho", "nueve", "diez", "doce", "gusto", "poco", "mas", "grande", "chico", "chica", "mediano", "mediana",
        "picado", "picada", "finamente", "fresco", "fresca", "molido", "molida", "cocido", "cocida", "rallado",
        "rallada", "derretido", "derretida", "cortado", "cortada", "rebanado", "rebanada", "pelado", "pelada",
        "entero", "entera", "suave", "tibio", "tibia", "frio", "fria", "caliente", "natural", "opcional",
        "aproximadamente", "desgranado", "desgranada", "hornear", "freir", "cocer", "hervir", "batir", "picar",
        "mezclar", "cocinar", "asar", "servir", "decorar", "untar", "engrasar", "espolvorear",
    ).map(::stem).toSet()

    fun match(step: String, ingredients: List<Ingredient>): List<Int> {
        val stepWords = keywords(step)
        return ingredients.indices.filter { index ->
            val ingredient = ingredients[index]
            val source = ingredient.name?.takeIf { it.isNotBlank() } ?: ingredient.originalText
            keywords(source).any { it in stepWords }
        }
    }

    private fun keywords(text: String): Set<String> =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .split(nonLetters)
            .filter { it.length >= MIN_WORD_LENGTH }
            .map(::stem)
            .filterNot { it in ignoredWords }
            .toSet()

    private fun stem(word: String): String = word.removeSuffix("s").removeSuffix("e")
}
