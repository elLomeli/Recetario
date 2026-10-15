package com.example.recetario

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.example.recetario.core.ui.AppShortcut
import com.example.recetario.core.ui.LocalAppShortcuts
import com.example.recetario.ui.theme.RecetarioTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val shortcuts = MutableSharedFlow<AppShortcut>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecetarioTheme {
                CompositionLocalProvider(LocalAppShortcuts provides shortcuts) {
                    RecetarioApp()
                }
            }
        }
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_F -> shortcuts.tryEmit(AppShortcut.Search)
        KeyEvent.KEYCODE_N -> shortcuts.tryEmit(AppShortcut.NewRecipe)
        else -> super.onKeyShortcut(keyCode, event)
    }
}
