package com.example.recetario.flows

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.core.content.FileProvider
import com.example.recetario.core.image.RecipePhotoStore
import java.io.File
import java.util.UUID

const val FLOW_TIMEOUT_MS = 10_000L

fun ComposeTestRule.waitForText(text: String, substring: Boolean = false) =
    waitUntil(FLOW_TIMEOUT_MS) { onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

fun ComposeTestRule.waitForNoText(text: String) =
    waitUntil(FLOW_TIMEOUT_MS) { onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

fun ComposeTestRule.waitFor(condition: () -> Boolean) = waitUntil(FLOW_TIMEOUT_MS, condition)

fun hasClickLabel(label: String) = SemanticsMatcher("click label = $label") { node ->
    node.config.getOrNull(SemanticsActions.OnClick)?.label == label
}

fun Bitmap.writeTo(file: File, format: Bitmap.CompressFormat) {
    file.outputStream().use { compress(format, 90, it) }
}

fun samplePhoto(color: Int = Color.rgb(200, 120, 40)): Bitmap =
    Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

fun sharedPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "flow-${UUID.randomUUID()}.png")
    samplePhoto().writeTo(file, Bitmap.CompressFormat.PNG)
    return FileProvider.getUriForFile(context, "${context.packageName}${RecipePhotoStore.AUTHORITY_SUFFIX}", file)
}

const val TRANSCRIPTION = """
{"titulo":"Pastel de elote","porciones":8,"tiempo_preparacion_min":20,"tiempo_coccion_min":50,"categoria":"postre",
 "ingredientes":[{"texto_original":"5 elotes desgranados"},{"texto_original":"1 lata de leche condensada"}],
 "pasos":["Licuar todo.","Hornear 50 minutos."],"notas":"De la abuela Rosa"}
"""
