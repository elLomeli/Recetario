package com.example.recetario.feature.photo

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.example.recetario.R
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.ui.theme.RecetarioTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ShareImageActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val image = intent.sharedImage()
        if (image == null) {
            Toast.makeText(this, R.string.share_invalid, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            RecetarioTheme {
                PaperSurface {
                    ShareImageScreen(
                        image = image,
                        onDone = { recipeName ->
                            Toast.makeText(this, getString(R.string.share_done, recipeName), Toast.LENGTH_LONG).show()
                            finish()
                        },
                        onCancel = ::finish,
                    )
                }
            }
        }
    }

    private fun Intent.sharedImage(): Uri? {
        if (action != Intent.ACTION_SEND || type?.startsWith(IMAGE_TYPE_PREFIX) != true) return null
        return IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
            ?.takeIf { it.scheme == CONTENT_SCHEME }
    }

    private companion object {
        const val IMAGE_TYPE_PREFIX = "image/"
        const val CONTENT_SCHEME = "content"
    }
}
