package com.example.recetario.core.quota.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class QuotaResetCalculatorTest {

    private val mexicoCity = ZoneId.of("America/Mexico_City")
    private val newYork = ZoneId.of("America/New_York")
    private val tokyo = ZoneId.of("Asia/Tokyo")

    private fun reset(now: String, zone: ZoneId): ZonedDateTime =
        QuotaResetCalculator.nextGeminiReset(Instant.parse(now), zone)

    @Test
    fun pacificDaylightMidnightIsOneInTheMorningInMexicoCity() {
        val result = reset("2026-10-11T02:00:00Z", mexicoCity)

        assertEquals(ZonedDateTime.of(2026, 10, 11, 1, 0, 0, 0, mexicoCity), result)
    }

    @Test
    fun pacificStandardMidnightIsTwoInTheMorningInMexicoCity() {
        val result = reset("2026-11-05T18:00:00Z", mexicoCity)

        assertEquals(ZonedDateTime.of(2026, 11, 6, 2, 0, 0, 0, mexicoCity), result)
    }

    @Test
    fun resetOnTheNightDaylightSavingEndsUsesDaylightOffset() {
        val result = reset("2026-11-01T03:00:00Z", mexicoCity)

        assertEquals(Instant.parse("2026-11-01T07:00:00Z"), result.toInstant())
    }

    @Test
    fun firstResetAfterDaylightSavingEndsUsesStandardOffset() {
        val result = reset("2026-11-01T10:00:00Z", mexicoCity)

        assertEquals(Instant.parse("2026-11-02T08:00:00Z"), result.toInstant())
    }

    @Test
    fun resetOnTheNightDaylightSavingStartsUsesStandardOffset() {
        val result = reset("2026-03-08T06:00:00Z", newYork)

        assertEquals(Instant.parse("2026-03-08T08:00:00Z"), result.toInstant())
        assertEquals(ZonedDateTime.of(2026, 3, 8, 4, 0, 0, 0, newYork), result)
    }

    @Test
    fun firstResetAfterDaylightSavingStartsUsesDaylightOffset() {
        val result = reset("2026-03-08T20:00:00Z", newYork)

        assertEquals(Instant.parse("2026-03-09T07:00:00Z"), result.toInstant())
        assertEquals(ZonedDateTime.of(2026, 3, 9, 3, 0, 0, 0, newYork), result)
    }

    @Test
    fun exactlyAtPacificMidnightTheNextResetIsTheFollowingDay() {
        val result = reset("2026-10-11T07:00:00Z", tokyo)

        assertEquals(Instant.parse("2026-10-12T07:00:00Z"), result.toInstant())
        assertEquals(ZonedDateTime.of(2026, 10, 12, 16, 0, 0, 0, tokyo), result)
    }

    @Test
    fun quotaDayFollowsPacificTime() {
        fun quotaDay(now: String) = QuotaResetCalculator.geminiQuotaDay(Instant.parse(now))

        assertEquals(LocalDate.of(2026, 10, 11), quotaDay("2026-10-12T06:59:59Z"))
        assertEquals(LocalDate.of(2026, 10, 12), quotaDay("2026-10-12T07:00:00Z"))
        assertEquals(LocalDate.of(2026, 11, 2), quotaDay("2026-11-02T08:00:00Z"))
    }
}
