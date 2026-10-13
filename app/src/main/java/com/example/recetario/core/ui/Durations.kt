package com.example.recetario.core.ui

import android.content.res.Resources
import com.example.recetario.R

private const val MINUTES_PER_HOUR = 60

fun formatMinutes(resources: Resources, minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> resources.getString(R.string.minutes_short, minutes)
        rest == 0 -> resources.getString(R.string.hours_short, hours)
        else -> resources.getString(R.string.hours_minutes_short, hours, rest)
    }
}
