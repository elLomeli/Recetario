package com.example.recetario.core.data.domain

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

object IngredientQuantity {

    private const val WHOLE_NUMBERS_FROM = 10.0
    private const val FRACTIONS = "½¼¾⅓⅔⅛⅜⅝⅞"
    private const val NUMBER =
        "\\d+\\s+(?:y\\s+)?(?:\\d+/\\d+|[$FRACTIONS])|\\d+[$FRACTIONS]|\\d+/\\d+|\\d+[.,]\\d+|\\d+|[$FRACTIONS]"

    private val digitQuantity =
        Regex("(?<![\\p{L}\\d/.,])($NUMBER)(?:(\\s*(?:-|–|a|o)\\s*)($NUMBER))?(?![\\d/%°])")
    private val wordQuantity = Regex(
        "^\\s*(?:[-•*·]\\s*)?(un|una|uno|medio|media|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|doce)" +
            "(?!\\p{L})(?!\\s+(?:poco|poquito|toque|tanto)(?!\\p{L}))",
        RegexOption.IGNORE_CASE,
    )
    private val followingWord = Regex("^(\\s+)(?:(de)(\\s+))?(\\p{L}+)(\\.?)")
    private val whitespace = Regex("\\s+")

    private val unicodeFractions = mapOf(
        '½' to 1.0 / 2, '¼' to 1.0 / 4, '¾' to 3.0 / 4, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3,
        '⅛' to 1.0 / 8, '⅜' to 3.0 / 8, '⅝' to 5.0 / 8, '⅞' to 7.0 / 8,
    )
    private val numberWords = mapOf(
        "un" to 1.0, "una" to 1.0, "uno" to 1.0, "medio" to 0.5, "media" to 0.5, "dos" to 2.0, "tres" to 3.0,
        "cuatro" to 4.0, "cinco" to 5.0, "seis" to 6.0, "siete" to 7.0, "ocho" to 8.0, "nueve" to 9.0,
        "diez" to 10.0, "doce" to 12.0,
    )
    private val displayFractions = listOf(
        0.0 to "", 1.0 / 8 to "1/8", 1.0 / 4 to "1/4", 1.0 / 3 to "1/3", 1.0 / 2 to "1/2",
        2.0 / 3 to "2/3", 3.0 / 4 to "3/4", 1.0 to "",
    )
    private val abbreviations = setOf(
        "g", "gr", "grs", "kg", "kgs", "mg", "ml", "cl", "l", "lt", "lts", "cc", "oz", "lb", "lbs",
        "cda", "cdas", "cdta", "cdtas", "cdita", "cditas", "pza", "pzas", "tz",
    )
    private val irregularPlurals = mapOf(
        "pan" to "panes", "flor" to "flores", "frijol" to "frijoles", "col" to "coles", "nopal" to "nopales",
        "tamal" to "tamales", "pastel" to "pasteles", "betabel" to "betabeles", "bistec" to "bisteces",
        "dulce" to "dulces",
    )
    private val irregularSingulars = irregularPlurals.entries.associate { (singular, plural) -> plural to singular }
    private val unaccented = mapOf('á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u')

    private class Quantity(val value: Double, val upper: Double?, val separator: String, val range: IntRange)

    fun scale(text: String, factor: Double): String {
        if (factor <= 0.0 || factor == 1.0) return text
        val quantity = find(text) ?: return text
        val largest = quantity.upper ?: quantity.value
        val replacement = buildString {
            append(rounded(quantity.value * factor).second)
            quantity.upper?.let { append(quantity.separator).append(rounded(it * factor).second) }
        }
        val rest = text.substring(quantity.range.last + 1)
        val wasPlural = largest > 1.0
        val isPlural = rounded(largest * factor).first > 1.0
        val adjustedRest = if (wasPlural == isPlural) rest else agree(rest, isPlural)
        return text.substring(0, quantity.range.first) + replacement + adjustedRest
    }

    private fun find(text: String): Quantity? {
        wordQuantity.find(text)?.groups?.get(1)?.let { word ->
            numberWords[word.value.lowercase()]?.let { return Quantity(it, null, "", word.range) }
        }
        return digitQuantity.findAll(text).firstNotNullOfOrNull { match ->
            val value = parse(match.groupValues[1])?.takeIf { it > 0.0 } ?: return@firstNotNullOfOrNull null
            val upper = match.groups[3]?.let { parse(it.value) }
            Quantity(value, upper, match.groupValues[2], match.range)
        }
    }

    private fun parse(token: String): Double? {
        val parts = token.trim().split(whitespace).filter { it != "y" }
        if (parts.size == 2) {
            val whole = parts[0].toDoubleOrNull() ?: return null
            return parse(parts[1])?.let { whole + it }
        }
        val single = parts.singleOrNull() ?: return null
        unicodeFractions[single.last()]?.let { fraction ->
            val whole = single.dropLast(1)
            return if (whole.isEmpty()) fraction else whole.toDoubleOrNull()?.plus(fraction)
        }
        if ('/' in single) {
            val (numerator, denominator) = single.split('/').map { it.toDoubleOrNull() ?: return null }
            return if (denominator == 0.0) null else numerator / denominator
        }
        return single.replace(',', '.').toDoubleOrNull()
    }

    private fun rounded(value: Double): Pair<Double, String> {
        if (value >= WHOLE_NUMBERS_FROM) {
            val whole = value.roundToLong()
            return whole.toDouble() to whole.toString()
        }
        val whole = floor(value)
        val (fraction, label) = displayFractions.minBy { abs(value - whole - it.first) }
        val total = whole + fraction
        if (total <= 0.0) return displayFractions[1]
        val wholePart = floor(total).toLong()
        val text = when {
            label.isEmpty() -> wholePart.toString()
            wholePart == 0L -> label
            else -> "$wholePart $label"
        }
        return total to text
    }

    private fun agree(rest: String, plural: Boolean): String {
        val match = followingWord.find(rest) ?: return rest
        val (space, de, deSpace, word, dot) = match.destructured
        if (dot.isNotEmpty() || word.lowercase() in abbreviations) return rest
        val prefix = if (de.isNotEmpty() && !plural) space + de + deSpace else space
        val adjusted = if (plural) pluralize(word) else singularize(word)
        return prefix + adjusted + rest.substring(match.range.last + 1)
    }

    private fun pluralize(word: String): String {
        val lower = word.lowercase()
        irregularPlurals[lower]?.let { return word.first() + it.drop(1) }
        val last = lower.last()
        val beforeLast = lower.getOrNull(lower.length - 2)
        return when {
            last == 's' || last == 'x' -> word
            last in "aeiouáéó" -> word + "s"
            last in "íú" -> word + "es"
            last == 'z' -> word.dropLast(1) + "ces"
            last == 'n' && beforeLast != null && beforeLast in unaccented ->
                word.dropLast(2) + unaccented.getValue(beforeLast) + "nes"
            else -> word + "es"
        }
    }

    private fun singularize(word: String): String {
        val lower = word.lowercase()
        irregularSingulars[lower]?.let { return word.first() + it.drop(1) }
        return when {
            !lower.endsWith("s") -> word
            lower.endsWith("ones") -> word.dropLast(4) + "ón"
            lower.endsWith("ces") -> word.dropLast(3) + "z"
            lower.endsWith("íes") || lower.endsWith("úes") -> word.dropLast(2)
            else -> word.dropLast(1)
        }
    }
}
