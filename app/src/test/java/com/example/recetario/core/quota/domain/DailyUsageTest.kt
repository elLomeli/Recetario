package com.example.recetario.core.quota.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyUsageTest {

    private val today = LocalDate.of(2026, 10, 12)

    @Test
    fun readsCountOnlyForTheirQuotaDay() {
        val usage = DailyUsage(today, 3)

        assertEquals(3, usage.readsOn(today))
        assertEquals(0, usage.readsOn(today.plusDays(1)))
        assertEquals(0, DailyUsage().readsOn(today))
    }

    @Test
    fun recordingOnTheSameDayIncrements() {
        assertEquals(DailyUsage(today, 4), DailyUsage(today, 3).recordRead(today))
    }

    @Test
    fun recordingOnANewQuotaDayStartsAgain() {
        assertEquals(DailyUsage(today.plusDays(1), 1), DailyUsage(today, 3).recordRead(today.plusDays(1)))
    }
}
