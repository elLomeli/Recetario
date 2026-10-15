package com.example.recetario.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.recetario.R
import com.example.recetario.core.quota.LimitState
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun GeminiLimitBanner(limit: LimitState, modifier: Modifier = Modifier) {
    if (limit !is LimitState.Reached) return
    val resetsAt = limit.resetsAt
    if (resetsAt == null) {
        InfoBanner(
            title = stringResource(R.string.quota_gemini_unavailable_title),
            message = stringResource(R.string.quota_gemini_no_free_tier),
            icon = R.drawable.ic_info,
            modifier = modifier,
        )
    } else {
        InfoBanner(
            title = stringResource(R.string.quota_gemini_daily_title),
            message = stringResource(R.string.quota_gemini_daily_body, quotaResetText(resetsAt)),
            icon = R.drawable.ic_schedule,
            modifier = modifier,
        )
    }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    InfoBanner(
        title = stringResource(R.string.offline_title),
        message = stringResource(R.string.offline_body),
        icon = R.drawable.ic_wifi_off,
        modifier = modifier,
    )
}

@Composable
fun quotaResetText(resetsAt: ZonedDateTime): String {
    val time = remember(resetsAt) { resetsAt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) }
    val today = remember(resetsAt) { LocalDate.now(resetsAt.zone) }
    return when (resetsAt.toLocalDate()) {
        today -> stringResource(R.string.quota_reset_today, time)
        today.plusDays(1) -> stringResource(R.string.quota_reset_tomorrow, time)
        else -> stringResource(
            R.string.quota_reset_on,
            resetsAt.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
            time,
        )
    }
}
