package com.example.recetario

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.ui.AppShortcut
import com.example.recetario.core.ui.LocalAppShortcuts
import com.example.recetario.ui.theme.RecetarioTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferences: UserPreferencesRepository

    private val shortcuts = MutableSharedFlow<AppShortcut>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val dynamicColor by remember { preferences.preferences.map { it.dynamicColor } }
                .collectAsStateWithLifecycle(initialValue = false)
            RecetarioTheme(dynamicColor = dynamicColor) {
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
