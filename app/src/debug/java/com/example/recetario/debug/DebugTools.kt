package com.example.recetario.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.recetario.R
import com.example.recetario.ui.theme.spacing

private enum class DebugTool { None, DesignCatalog, TranscriptionPoc }

@Composable
fun DebugTools(modifier: Modifier = Modifier) {
    var tool by rememberSaveable { mutableStateOf(DebugTool.None) }
    when (tool) {
        DebugTool.None -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Button(onClick = { tool = DebugTool.DesignCatalog }) {
                Text(stringResource(R.string.debug_open_design_catalog))
            }
            Button(onClick = { tool = DebugTool.TranscriptionPoc }) {
                Text(stringResource(R.string.debug_open_transcription_poc))
            }
        }
        DebugTool.DesignCatalog -> DesignCatalogScreen(onBack = { tool = DebugTool.None }, modifier = modifier)
        DebugTool.TranscriptionPoc -> TranscriptionPocScreen(onBack = { tool = DebugTool.None }, modifier = modifier)
    }
}
