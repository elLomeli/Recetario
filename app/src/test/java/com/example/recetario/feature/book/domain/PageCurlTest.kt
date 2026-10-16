package com.example.recetario.feature.book.domain

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlTest {

    private val width = 100f

    @Test
    fun atTheStartThePageLiesFlat() {
        val curl = PageCurl(width, 0f, 20f)

        listOf(0f, 50f, 100f).forEach { assertEquals(it, curl.at(it).x, 0.001f) }
        assertEquals(0f, curl.at(100f).angle, 0f)
    }

    @Test
    fun atTheEndThePageLiesFlatOnTheOtherSideOfTheSpine() {
        val curl = PageCurl(width, 1f, 20f)

        listOf(0f, 50f, 100f).forEach { assertEquals(-it, curl.at(it).x, 0.01f) }
        assertEquals(PI.toFloat(), curl.at(100f).angle, 0.001f)
    }

    @Test
    fun midwayThePageBendsAroundTheFoldInsteadOfShrinking() {
        val curl = PageCurl(width, 0.5f, 20f)

        assertEquals(30f, curl.at(30f).x, 0.001f)
        val bent = (50..100 step 5).map { curl.at(it.toFloat()) }
        assertTrue(bent.any { it.angle > 0f && it.angle < PI.toFloat() })
        assertTrue(bent.all { it.x <= curl.farthest + 0.001f })
        assertTrue(bent.maxOf { it.lift } > 0f)
        assertTrue(curl.at(100f).angle > PI.toFloat() / 2)
    }
}
