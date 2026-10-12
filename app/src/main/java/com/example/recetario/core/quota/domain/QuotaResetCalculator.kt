package com.example.recetario.core.quota.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object QuotaResetCalculator {

    val geminiQuotaZone: ZoneId = ZoneId.of("America/Los_Angeles")

    fun geminiQuotaDay(now: Instant): LocalDate = now.atZone(geminiQuotaZone).toLocalDate()

    fun nextGeminiReset(now: Instant, deviceZone: ZoneId): ZonedDateTime =
        now.atZone(geminiQuotaZone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(geminiQuotaZone)
            .withZoneSameInstant(deviceZone)
}
