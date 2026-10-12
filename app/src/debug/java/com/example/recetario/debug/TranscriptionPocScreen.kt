package com.example.recetario.debug

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.ai.AiFailure
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.domain.QuotaLimit
import com.example.recetario.ui.theme.spacing
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MAX_SCANNED_PAGES = 10

@Composable
fun TranscriptionPocScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TranscriptionPocViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val scanner = remember {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(MAX_SCANNED_PAGES)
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
    val busy = state.stage != PocStage.Idle
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MaterialTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        Text(stringResource(R.string.poc_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.poc_model, state.modelName))
        Text(appCheckText(state.appCheckStatus))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
            Button(
                enabled = !busy && activity != null,
                onClick = {
                    activity?.let { host ->
                        scanner.getStartScanIntent(host)
                            .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                            .addOnFailureListener { error -> viewModel.onScannerUnavailable(error.message.orEmpty()) }
                    }
                },
            ) { Text(stringResource(R.string.poc_scan)) }
            Button(enabled = !busy, onClick = viewModel::onUseSample) { Text(stringResource(R.string.poc_sample)) }
            OutlinedButton(onClick = viewModel::onCheckAppCheck) { Text(stringResource(R.string.poc_check_app_check)) }
            OutlinedButton(onClick = viewModel::onSimulateDailyLimit) { Text(stringResource(R.string.poc_simulate_daily)) }
            OutlinedButton(onClick = viewModel::onSimulatePerMinuteLimit) { Text(stringResource(R.string.poc_simulate_minute)) }
            TextButton(onClick = viewModel::onClearLimit) { Text(stringResource(R.string.poc_clear_limit)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.poc_back)) }
        }
        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(if (state.stage == PocStage.Preparing) R.string.poc_stage_preparing else R.string.poc_stage_reading))
        }
        GeminiLimitNotice(state)
        state.failure?.let { Text(failureText(it), color = MaterialTheme.colorScheme.tertiary) }
        state.otherError?.let { Text(stringResource(R.string.poc_other_error, it)) }
        state.elapsedSeconds?.let { Text(stringResource(R.string.poc_elapsed, it)) }
        state.parsed?.let { parsed ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(MaterialTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs)) {
                    Text(parsed.title.orEmpty(), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.poc_parsed_meta, parsed.category.orEmpty(), parsed.servings ?: 0.0))
                    parsed.ingredients.forEach { Text(stringResource(R.string.poc_parsed_ingredient, it.originalText.orEmpty())) }
                    parsed.steps.forEachIndexed { index, step -> Text(stringResource(R.string.poc_parsed_step, index + 1, step)) }
                    parsed.notes?.let { Text(stringResource(R.string.poc_parsed_notes, it)) }
                }
            }
        }
        state.parseError?.let { Text(stringResource(R.string.poc_parse_error, it)) }
        state.rawJson?.let {
            Text(stringResource(R.string.poc_raw_json), style = MaterialTheme.typography.titleMedium)
            Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun GeminiLimitNotice(state: PocUiState) {
    val limit = state.geminiLimit as? LimitState.Reached ?: return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(MaterialTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs)) {
            Text(stringResource(R.string.quota_gemini_daily_title), style = MaterialTheme.typography.titleMedium)
            val resetsAt = limit.resetsAt
            if (resetsAt == null) {
                Text(stringResource(R.string.quota_gemini_no_free_tier))
            } else {
                val time = resetsAt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                val moment = if (resetsAt.toLocalDate() == state.today) {
                    stringResource(R.string.quota_reset_today, time)
                } else {
                    stringResource(R.string.quota_reset_tomorrow, time)
                }
                Text(stringResource(R.string.quota_gemini_daily_body, moment))
            }
        }
    }
}

@Composable
private fun appCheckText(status: AppCheckStatus): String = when (status) {
    AppCheckStatus.Unknown -> stringResource(R.string.poc_app_check_unknown)
    is AppCheckStatus.Valid -> stringResource(
        R.string.poc_app_check_valid,
        status.expiresAt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
    )
    is AppCheckStatus.Failed -> stringResource(R.string.poc_app_check_failed, status.reason)
}

@Composable
private fun failureText(failure: AiFailure): String = when (failure) {
    is AiFailure.Quota -> when (val limit = failure.limit) {
        is QuotaLimit.PerMinute -> stringResource(
            R.string.poc_limit_per_minute,
            limit.retryAfter?.inWholeSeconds ?: 0L,
        )
        QuotaLimit.Daily -> stringResource(R.string.poc_limit_daily)
        QuotaLimit.NoFreeTier -> stringResource(R.string.quota_gemini_no_free_tier)
        is QuotaLimit.Unknown -> stringResource(R.string.poc_limit_unknown)
    }
    is AiFailure.DeviceNotVerified -> stringResource(R.string.ai_error_device_not_verified)
    is AiFailure.NotConfigured -> stringResource(R.string.ai_error_not_configured)
    is AiFailure.Rejected -> stringResource(R.string.ai_error_rejected)
    is AiFailure.Temporary -> stringResource(R.string.ai_error_temporary)
    is AiFailure.EmptyResponse -> stringResource(R.string.ai_error_rejected)
} + failure.cause?.message?.let { "\n$it" }.orEmpty()
