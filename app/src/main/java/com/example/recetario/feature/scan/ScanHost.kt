package com.example.recetario.feature.scan

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch

private const val MAX_PAGES_PER_RECIPE = 10

@Composable
fun ScanHost(snackbarHostState: SnackbarHostState, content: @Composable (startScan: () -> Unit) -> Unit) {
    val viewModel = hiltViewModel<ScanViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val scanner = remember {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(MAX_PAGES_PER_RECIPE)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build(),
        )
    }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            viewModel.onPagesScanned(pages.map { it.imageUri })
        }
    }
    val enqueued = stringResource(R.string.scan_enqueued)
    val scanAnother = stringResource(R.string.scan_another)
    val saveFailed = stringResource(R.string.scan_save_failed)
    val unavailable = stringResource(R.string.scan_unavailable)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ScanEffect.LaunchScanner -> if (activity == null) {
                    viewModel.onScannerUnavailable()
                } else {
                    scanner.getStartScanIntent(activity)
                        .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                        .addOnFailureListener { viewModel.onScannerUnavailable() }
                }
                ScanEffect.Enqueued -> launch {
                    val result = snackbarHostState.showSnackbar(enqueued, scanAnother, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.onScanRequested()
                }
                ScanEffect.SaveFailed -> launch { snackbarHostState.showSnackbar(saveFailed) }
                ScanEffect.ScannerUnavailable -> launch { snackbarHostState.showSnackbar(unavailable) }
            }
        }
    }
    content(viewModel::onScanRequested)
    when (state.dialog) {
        ScanDialog.Privacy -> PrivacyNoticeDialog(onAccept = viewModel::onPrivacyAccepted, onDismiss = viewModel::onDialogDismissed)
        ScanDialog.LowStorage -> AlertDialog(
            onDismissRequest = viewModel::onDialogDismissed,
            icon = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
            title = { Text(stringResource(R.string.storage_low_title)) },
            text = { Text(stringResource(R.string.storage_low_body)) },
            confirmButton = { TextButton(onClick = viewModel::onDialogDismissed) { Text(stringResource(R.string.action_understood)) } },
        )
        null -> Unit
    }
}

@Composable
fun PrivacyNoticeDialog(onDismiss: () -> Unit, onAccept: (() -> Unit)? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null) },
        title = { Text(stringResource(R.string.privacy_title)) },
        text = { Text(stringResource(R.string.privacy_body)) },
        confirmButton = {
            if (onAccept == null) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_understood)) }
            } else {
                TextButton(onClick = onAccept) { Text(stringResource(R.string.privacy_accept)) }
            }
        },
        dismissButton = if (onAccept == null) {
            null
        } else {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
        },
    )
}
