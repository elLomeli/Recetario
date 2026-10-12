package com.example.recetario.core.quota.domain

import java.time.LocalDate

data class DailyUsage(val day: LocalDate? = null, val reads: Int = 0) {

    fun readsOn(quotaDay: LocalDate): Int = if (day == quotaDay) reads else 0

    fun recordRead(quotaDay: LocalDate): DailyUsage = DailyUsage(quotaDay, readsOn(quotaDay) + 1)
}
