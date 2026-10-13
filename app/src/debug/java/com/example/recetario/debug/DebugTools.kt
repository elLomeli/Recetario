package com.example.recetario.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.ui.theme.spacing

private enum class DebugTool { None, DesignCatalog, TranscriptionPoc }

@Composable
fun DebugToolsButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_tune), contentDescription = stringResource(R.string.debug_open_tools))
    }
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                DebugTools(onClose = { open = false })
            }
        }
    }
}

@Composable
private fun DebugTools(onClose: () -> Unit) {
    var tool by rememberSaveable { mutableStateOf(DebugTool.None) }
    when (tool) {
        DebugTool.None -> Column(
            modifier = Modifier.padding(MaterialTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Text(stringResource(R.string.debug_open_tools), style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { tool = DebugTool.DesignCatalog }) {
                Text(stringResource(R.string.debug_open_design_catalog))
            }
            Button(onClick = { tool = DebugTool.TranscriptionPoc }) {
                Text(stringResource(R.string.debug_open_transcription_poc))
            }
            SampleRecipesButton()
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        }
        DebugTool.DesignCatalog -> DesignCatalogScreen(onBack = { tool = DebugTool.None })
        DebugTool.TranscriptionPoc -> TranscriptionPocScreen(onBack = { tool = DebugTool.None })
    }
}

@Composable
private fun SampleRecipesButton() {
    val viewModel = hiltViewModel<SampleRecipesViewModel>()
    val result by viewModel.result.collectAsStateWithLifecycle()
    Button(onClick = viewModel::load) { Text(stringResource(R.string.debug_load_samples)) }
    OutlinedButton(onClick = viewModel::remove) { Text(stringResource(R.string.debug_remove_samples)) }
    when (val message = result) {
        is SampleMessage.Loaded -> Text(stringResource(R.string.debug_samples_loaded, message.count))
        is SampleMessage.Removed -> Text(stringResource(R.string.debug_samples_removed, message.count))
        null -> Unit
    }
}
