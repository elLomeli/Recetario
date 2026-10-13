package com.example.recetario.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

enum class AppShortcut { Search }

val LocalAppShortcuts = staticCompositionLocalOf<Flow<AppShortcut>> { emptyFlow() }
