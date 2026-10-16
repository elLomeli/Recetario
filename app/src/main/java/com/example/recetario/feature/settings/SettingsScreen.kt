package com.example.recetario.feature.settings

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.backup.BackupEntry
import com.example.recetario.core.data.BackupProblem
import com.example.recetario.core.data.BackupStatus
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.ui.GeminiLimitBanner
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.InfoBanner
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.feature.scan.PrivacyNoticeDialog
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

private val PageMaxWidth = 720.dp
private val SmallProgress = 20.dp

@Composable
fun SettingsScreen() {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsentResult(result.resultCode, result.data)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            val message = when (effect) {
                is SettingsEffect.LaunchConsent -> {
                    consent.launch(IntentSenderRequest.Builder(effect.request).build())
                    null
                }
                SettingsEffect.Connected -> resources.getString(R.string.backup_connected)
                SettingsEffect.ConnectFailed -> resources.getString(R.string.backup_connect_failed)
                SettingsEffect.BackupsUnavailable -> resources.getString(R.string.backup_list_failed)
                is SettingsEffect.Restored ->
                    resources.getQuantityString(R.plurals.backup_restored, effect.recipes, effect.recipes)
                SettingsEffect.InvalidBackup -> resources.getString(R.string.backup_invalid)
                SettingsEffect.RestoreFailed -> resources.getString(R.string.backup_restore_failed)
            }
            if (message != null) launch { snackbarHostState.showSnackbar(message) }
        }
    }
    SettingsContent(state = state, actions = viewModel, snackbarHostState = snackbarHostState)
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var showingPrivacy by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = PageMaxWidth)
                    .fillMaxWidth()
                    .padding(MaterialTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                UsageCard(state)
                BackupCard(state, actions)
                IndexCard(title = stringResource(R.string.settings_scan_title), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showingPrivacy = true },
                        modifier = Modifier.padding(top = MaterialTheme.spacing.sm),
                    ) {
                        Icon(painterResource(R.drawable.ic_info), contentDescription = null)
                        Spacer(Modifier.width(MaterialTheme.spacing.xs))
                        Text(stringResource(R.string.settings_privacy_action))
                    }
                }
                AppearanceCard(state.dynamicColor, actions::onDynamicColorChange)
            }
        }
    }
    if (showingPrivacy) PrivacyNoticeDialog(onDismiss = { showingPrivacy = false })
    BackupDialogs(state.activity.backups, state.activity.confirming, actions)
}

@Composable
private fun UsageCard(state: SettingsUiState) {
    IndexCard(title = stringResource(R.string.settings_usage_title), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(top = MaterialTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            Text(
                text = pluralStringResource(R.plurals.settings_reads_today, state.readsToday, state.readsToday),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (state.geminiLimit is LimitState.Available) {
                Text(stringResource(R.string.settings_gemini_available), style = MaterialTheme.typography.bodyLarge)
            } else {
                GeminiLimitBanner(state.geminiLimit)
            }
            Text(
                text = stringResource(R.string.settings_usage_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupCard(state: SettingsUiState, actions: SettingsActions) {
    val backup = state.backup
    val activity = state.activity
    IndexCard(title = stringResource(R.string.backup_title), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(top = MaterialTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
        ) {
            if (backup.account == null) {
                Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = actions::onConnect, enabled = !activity.connecting) {
                    Icon(painterResource(R.drawable.ic_backup), contentDescription = null)
                    Spacer(Modifier.width(MaterialTheme.spacing.xs))
                    Text(stringResource(R.string.backup_connect))
                }
                return@Column
            }
            Text(stringResource(R.string.backup_account, backup.account), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = backup.lastBackupAt?.let { stringResource(R.string.backup_last, it.localDateTime()) }
                    ?: stringResource(R.string.backup_never),
                style = MaterialTheme.typography.bodyLarge,
            )
            BackupProblemBanner(backup, onReconnect = actions::onConnect)
            when {
                activity.restoring -> Progress(R.string.backup_restoring)
                state.backingUp -> Progress(R.string.backup_running)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                val busy = state.backingUp || activity.restoring
                Button(onClick = actions::onBackUpNow, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_backup), contentDescription = null)
                    Spacer(Modifier.width(MaterialTheme.spacing.xs))
                    Text(stringResource(R.string.backup_now))
                }
                OutlinedButton(onClick = actions::onShowBackups, enabled = !activity.restoring && !activity.loadingBackups) {
                    Icon(painterResource(R.drawable.ic_restore), contentDescription = null)
                    Spacer(Modifier.width(MaterialTheme.spacing.xs))
                    Text(stringResource(R.string.backup_restore))
                }
            }
            Text(
                text = stringResource(R.string.backup_schedule_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupProblemBanner(backup: BackupStatus, onReconnect: () -> Unit) {
    val context = LocalContext.current
    when (backup.problem) {
        BackupProblem.StorageFull -> InfoBanner(
            title = stringResource(R.string.backup_full_title),
            message = backup.neededBytes?.let {
                stringResource(R.string.backup_full_body_size, Formatter.formatShortFileSize(context, it))
            } ?: stringResource(R.string.backup_full_body),
            icon = R.drawable.ic_cloud_off,
        )
        BackupProblem.NeedsConsent -> InfoBanner(
            title = stringResource(R.string.backup_consent_title),
            message = stringResource(R.string.backup_consent_body),
            icon = R.drawable.ic_info,
            actionLabel = stringResource(R.string.backup_connect),
            onAction = onReconnect,
        )
        BackupProblem.Failed -> InfoBanner(
            title = stringResource(R.string.backup_failed_title),
            message = stringResource(R.string.backup_failed_body),
            icon = R.drawable.ic_cloud_off,
        )
        null -> Unit
    }
}

@Composable
private fun Progress(label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        CircularProgressIndicator(modifier = Modifier.size(SmallProgress))
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun BackupDialogs(backups: List<BackupEntry>?, confirming: BackupEntry?, actions: SettingsActions) {
    if (confirming != null) {
        AlertDialog(
            onDismissRequest = actions::onDismissConfirmation,
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = { Text(stringResource(R.string.backup_restore_body, confirming.date.longDate())) },
            confirmButton = { TextButton(onClick = actions::onRestoreConfirmed) { Text(stringResource(R.string.backup_restore)) } },
            dismissButton = { TextButton(onClick = actions::onDismissConfirmation) { Text(stringResource(R.string.action_cancel)) } },
        )
        return
    }
    if (backups == null) return
    AlertDialog(
        onDismissRequest = actions::onDismissBackups,
        title = { Text(stringResource(R.string.backup_choose_title)) },
        text = {
            if (backups.isEmpty()) {
                Text(stringResource(R.string.backup_none))
            } else {
                Column {
                    backups.forEach { entry ->
                        ListItem(
                            headlineContent = { Text(entry.date.longDate()) },
                            leadingContent = { Icon(painterResource(R.drawable.ic_backup), contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { actions.onBackupChosen(entry) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions::onDismissBackups) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun AppearanceCard(dynamicColor: Boolean, onDynamicColorChange: (Boolean) -> Unit) {
    IndexCard(title = stringResource(R.string.settings_appearance_title), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MaterialTheme.spacing.sm)
                .toggleable(value = dynamicColor, role = Role.Switch, onValueChange = onDynamicColorChange),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_dynamic_color), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.settings_dynamic_color_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = dynamicColor, onCheckedChange = null)
        }
    }
}

private fun Instant.localDateTime(): String =
    atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

private fun LocalDate.longDate(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

@RecetarioPreviews
@Composable
private fun SettingsPreview() {
    RecetarioTheme {
        PaperSurface {
            SettingsContent(
                state = SettingsUiState(
                    readsToday = 3,
                    backup = BackupStatus(
                        account = "cocina@example.com",
                        lastBackupAt = Instant.EPOCH,
                        problem = BackupProblem.StorageFull,
                        neededBytes = 52_000_000,
                    ),
                ),
                actions = object : SettingsActions {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun SettingsNotConnectedPreview() {
    RecetarioTheme {
        PaperSurface {
            SettingsContent(
                state = SettingsUiState(
                    activity = BackupActivity(backups = persistentListOf(BackupEntry("1", LocalDate.of(2026, 10, 14)))),
                ),
                actions = object : SettingsActions {},
            )
        }
    }
}
