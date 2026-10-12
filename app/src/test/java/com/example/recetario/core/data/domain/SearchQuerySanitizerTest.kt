package com.example.recetario.core.data.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQuerySanitizerTest {

    @Test
    fun blankOrSymbolOnlyInputHasNoQuery() {
        listOf("", "   ", "\"*()-:^", "\n\t").forEach { assertNull(SearchQuerySanitizer.toMatchQuery(it)) }
    }

    @Test
    fun termsBecomeLowercasePrefixTerms() {
        assertEquals("pollo* con* arroz*", SearchQuerySanitizer.toMatchQuery("  Pollo   CON arroz "))
    }

    @Test
    fun ftsOperatorsAndQuotesAreNeutralized() {
        assertEquals(
            "pollo* or* arroz* near* 2* col*",
            SearchQuerySanitizer.toMatchQuery("\"pollo\" OR -arroz NEAR/2 col*"),
        )
        assertEquals("name* pastel*", SearchQuerySanitizer.toMatchQuery("name:pastel"))
    }

    @Test
    fun accentsAreKeptInComposedForm() {
        assertEquals("azúcar* piña*", SearchQuerySanitizer.toMatchQuery("Azúcar PIÑA"))
    }

    @Test
    fun termCountAndLengthAreLimited() {
        val query = SearchQuerySanitizer.toMatchQuery((1..12).joinToString(" ") { "t$it" })

        assertEquals((1..8).joinToString(" ") { "t$it*" }, query)
        assertEquals("a".repeat(40) + "*", SearchQuerySanitizer.toMatchQuery("a".repeat(60)))
    }
}
