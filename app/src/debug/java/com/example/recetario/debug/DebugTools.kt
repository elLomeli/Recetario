package com.example.recetario.debug

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.recetario.R

@Composable
fun DebugTools(modifier: Modifier = Modifier) {
    var showTranscriptionPoc by rememberSaveable { mutableStateOf(false) }
    if (showTranscriptionPoc) {
        TranscriptionPocScreen(onBack = { showTranscriptionPoc = false }, modifier = modifier)
    } else {
        Button(onClick = { showTranscriptionPoc = true }, modifier = modifier) {
            Text(stringResource(R.string.debug_open_transcription_poc))
        }
    }
}
