package com.example.recetario.core.data.domain

import com.example.recetario.core.data.model.Ingredient

object IngredientParser {

    const val TO_TASTE = "al gusto"

    private const val HALF = 0.5
    private const val QUARTER = 0.25

    private val bullet = Regex("^\\s*[-•*·]\\s*")
    private val toTaste = Regex("(?<!\\p{L})(?:al\\s+gusto|c/s)(?!\\p{L})", RegexOption.IGNORE_CASE)
    private val fractionWords = Regex(
        "^\\s*(un|una|uno|dos|tres|cinco|siete|\\d+)\\s+(cuartos?|tercios?|octavos?)(?!\\p{L})",
        RegexOption.IGNORE_CASE,
    )
    private val zeroAmount = Regex("^\\s*0+(?:[.,]0+)?(?![\\d/.,])")
    private val leadingOf = Regex("^\\s*del?\\s+", RegexOption.IGNORE_CASE)
    private val emptyParentheses = Regex("\\(\\s*\\)")
    private val edgePunctuation = Regex("^[\\s:;,.\\-–]+|[\\s:;,.\\-–]+$")
    private val whitespace = Regex("\\s+")

    private val numerators = mapOf("un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cinco" to 5, "siete" to 7)
    private val denominators = mapOf("cuarto" to 4, "tercio" to 3, "octavo" to 8)

    private val units: Map<String, String> = listOf(
        "taza" to listOf("taza", "tazas", "tz", "tza", "tzas"),
        "cucharada" to listOf("cucharada", "cucharadas", "cda", "cdas"),
        "cucharadita" to listOf("cucharadita", "cucharaditas", "cdta", "cdtas", "cdita", "cditas"),
        "pizca" to listOf("pizca", "pizcas", "pizquita", "pizquitas"),
        "puño" to listOf("puño", "puños", "puñado", "puñados", "puñito", "puñitos"),
        "g" to listOf("g", "gr", "grs", "gramo", "gramos"),
        "kg" to listOf("kg", "kgs", "kilo", "kilos", "kilogramo", "kilogramos"),
        "ml" to listOf("ml", "mililitro", "mililitros", "cc"),
        "l" to listOf("l", "lt", "lts", "litro", "litros"),
        "oz" to listOf("oz", "onza", "onzas"),
        "lb" to listOf("lb", "lbs", "libra", "libras"),
        "pieza" to listOf("pieza", "piezas", "pza", "pzas"),
        "lata" to listOf("lata", "latas"),
        "diente" to listOf("diente", "dientes"),
        "rebanada" to listOf("rebanada", "rebanadas"),
        "chorrito" to listOf("chorrito", "chorritos", "chorro", "chorros"),
        "manojo" to listOf("manojo", "manojos"),
        "rama" to listOf("rama", "ramas", "ramita", "ramitas"),
        "hoja" to listOf("hoja", "hojas"),
        "paquete" to listOf("paquete", "paquetes"),
        "sobre" to listOf("sobre", "sobres"),
        "barra" to listOf("barra", "barras"),
        "vaso" to listOf("vaso", "vasos"),
        "trozo" to listOf("trozo", "trozos", "pedazo", "pedazos"),
        "gota" to listOf("gota", "gotas"),
    ).flatMap { (canonical, forms) -> forms.map { it to canonical } }.toMap()

    private val unitPattern = Regex(
        "^\\s*(?:de\\s+)?(${units.keys.sortedByDescending { it.length }.joinToString("|")})\\.?(?!\\p{L})" +
            "(?:\\s+(?:soperas?|cafeteras?|rasas?|copeteadas?|colmadas?|grandes?|medianas?|chicas?)(?!\\p{L}))?" +
            "(?:\\s+y\\s+(medio|media|cuarto)(?!\\p{L}))?",
        RegexOption.IGNORE_CASE,
    )

    private class Amount(val value: Double, val start: Int, val end: Int)

    fun parse(text: String): Ingredient {
        val line = text.replaceFirst(bullet, "")
        val taste = toTaste.find(line)
        val body = if (taste == null) line else line.removeRange(taste.range)
        val amount = amountOf(body)
            ?: return Ingredient(text, quantity = null, unit = if (taste == null) null else TO_TASTE, name = nameOf(body))
        val after = body.substring(amount.end)
        val unitMatch = unitPattern.find(after)
        val unit = unitMatch?.let { units[it.groupValues[1].lowercase()] }
        val extra = when (unitMatch?.groups?.get(2)?.value?.lowercase()) {
            null -> 0.0
            "cuarto" -> QUARTER
            else -> HALF
        }
        val rest = if (unitMatch == null) after else after.substring(unitMatch.range.last + 1)
        val name = nameOf(body.substring(0, amount.start) + " " + rest.replaceFirst(leadingOf, ""))
        return Ingredient(text, quantity = amount.value + extra, unit = unit, name = name)
    }

    private fun amountOf(line: String): Amount? {
        zeroAmount.find(line)?.let { return Amount(0.0, it.range.first, it.range.last + 1) }
        fractionWords.find(line)?.let { match ->
            val numerator = match.groupValues[1].lowercase().let { numerators[it] ?: it.toIntOrNull() }
            val denominator = denominators[match.groupValues[2].lowercase().removeSuffix("s")]
            if (numerator != null && denominator != null) {
                return Amount(numerator.toDouble() / denominator, match.range.first, match.range.last + 1)
            }
        }
        val quantity = IngredientQuantity.find(line) ?: return null
        return Amount(quantity.value, quantity.range.first, quantity.range.last + 1)
    }

    private fun nameOf(raw: String): String? = raw
        .replace(emptyParentheses, " ")
        .replace(whitespace, " ")
        .replace(edgePunctuation, "")
        .lowercase()
        .ifEmpty { null }
}
