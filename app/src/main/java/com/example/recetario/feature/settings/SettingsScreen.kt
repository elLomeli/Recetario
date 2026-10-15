package com.example.recetario.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.ui.GeminiLimitBanner
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.feature.scan.PrivacyNoticeDialog
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing

private val PageMaxWidth = 720.dp

@Composable
fun SettingsScreen() {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(state = state, onDynamicColorChange = viewModel::onDynamicColorChange)
}

@Composable
fun SettingsContent(state: SettingsUiState, onDynamicColorChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var showingPrivacy by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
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
            IndexCard(title = stringResource(R.string.settings_appearance_title), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MaterialTheme.spacing.sm)
                        .toggleable(value = state.dynamicColor, role = Role.Switch, onValueChange = onDynamicColorChange),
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
                    Switch(checked = state.dynamicColor, onCheckedChange = null)
                }
            }
        }
    }
    if (showingPrivacy) PrivacyNoticeDialog(onDismiss = { showingPrivacy = false })
}

@RecetarioPreviews
@Composable
private fun SettingsPreview() {
    RecetarioTheme {
        PaperSurface {
            SettingsContent(state = SettingsUiState(readsToday = 3), onDynamicColorChange = {})
        }
    }
}
