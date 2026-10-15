package com.example.recetario.feature.settings

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.backup.BackupClient
import com.example.recetario.core.backup.BackupEntry
import com.example.recetario.core.backup.BackupManager
import com.example.recetario.core.backup.BackupScheduler
import com.example.recetario.core.backup.DriveAuthorizer
import com.example.recetario.core.backup.domain.InvalidBackupException
import com.example.recetario.core.data.BackupStatus
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class BackupActivity(
    val connecting: Boolean = false,
    val restoring: Boolean = false,
    val loadingBackups: Boolean = false,
    val backups: ImmutableList<BackupEntry>? = null,
    val confirming: BackupEntry? = null,
)

@Immutable
data class SettingsUiState(
    val readsToday: Int = 0,
    val geminiLimit: LimitState = LimitState.Available,
    val dynamicColor: Boolean = false,
    val backup: BackupStatus = BackupStatus(),
    val backingUp: Boolean = false,
    val activity: BackupActivity = BackupActivity(),
)

@Stable
interface SettingsActions {
    fun onDynamicColorChange(enabled: Boolean) {}
    fun onConnect() {}
    fun onBackUpNow() {}
    fun onShowBackups() {}
    fun onDismissBackups() {}
    fun onBackupChosen(entry: BackupEntry) {}
    fun onDismissConfirmation() {}
    fun onRestoreConfirmed() {}
}

sealed interface SettingsEffect {
    data class LaunchConsent(val request: IntentSender) : SettingsEffect
    data object Connected : SettingsEffect
    data object ConnectFailed : SettingsEffect
    data object BackupsUnavailable : SettingsEffect
    data class Restored(val recipes: Int) : SettingsEffect
    data object InvalidBackup : SettingsEffect
    data object RestoreFailed : SettingsEffect
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val authorizer: DriveAuthorizer,
    private val client: BackupClient,
    private val manager: BackupManager,
    private val scheduler: BackupScheduler,
    quotaMonitor: QuotaMonitor,
    clock: Clock,
) : ViewModel(), SettingsActions {

    private val activity = MutableStateFlow(BackupActivity())
    private val effectChannel = Channel<SettingsEffect>(Channel.BUFFERED)

    val effects: Flow<SettingsEffect> = effectChannel.receiveAsFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferences.preferences,
        quotaMonitor.state,
        scheduler.running,
        activity,
    ) { prefs, limits, running, current ->
        SettingsUiState(
            readsToday = prefs.dailyUsage.readsOn(QuotaResetCalculator.geminiQuotaDay(clock.instant())),
            geminiLimit = limits.gemini,
            dynamicColor = prefs.dynamicColor,
            backup = prefs.backup,
            backingUp = running,
            activity = current,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    override fun onDynamicColorChange(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    override fun onConnect() {
        if (activity.value.connecting) return
        activity.update { it.copy(connecting = true) }
        viewModelScope.launch {
            try {
                val result = authorizer.authorize()
                val consent = result.pendingIntent?.intentSender
                if (result.hasResolution() && consent != null) {
                    effectChannel.send(SettingsEffect.LaunchConsent(consent))
                } else {
                    finishConnecting()
                }
            } catch (e: IOException) {
                connectFailed()
            }
        }
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            activity.update { it.copy(connecting = false) }
            return
        }
        viewModelScope.launch {
            try {
                authorizer.resultFrom(data)
                finishConnecting()
            } catch (e: IOException) {
                connectFailed()
            }
        }
    }

    override fun onBackUpNow() = scheduler.backUpNow()

    override fun onShowBackups() {
        if (activity.value.loadingBackups) return
        activity.update { it.copy(loadingBackups = true) }
        viewModelScope.launch {
            try {
                val backups = manager.backups().toImmutableList()
                activity.update { it.copy(loadingBackups = false, backups = backups) }
            } catch (e: IOException) {
                activity.update { it.copy(loadingBackups = false) }
                effectChannel.send(SettingsEffect.BackupsUnavailable)
            }
        }
    }

    override fun onDismissBackups() = activity.update { it.copy(backups = null, confirming = null) }

    override fun onBackupChosen(entry: BackupEntry) = activity.update { it.copy(confirming = entry) }

    override fun onDismissConfirmation() = activity.update { it.copy(confirming = null) }

    override fun onRestoreConfirmed() {
        val entry = activity.value.confirming ?: return
        activity.update { it.copy(backups = null, confirming = null, restoring = true) }
        viewModelScope.launch {
            val effect = try {
                SettingsEffect.Restored(manager.restore(entry))
            } catch (e: InvalidBackupException) {
                SettingsEffect.InvalidBackup
            } catch (e: IOException) {
                SettingsEffect.RestoreFailed
            } finally {
                activity.update { it.copy(restoring = false) }
            }
            effectChannel.send(effect)
        }
    }

    private suspend fun finishConnecting() {
        try {
            preferences.setDriveAccount(client.accountEmail())
            scheduler.scheduleDaily()
            scheduler.backUpNow()
            effectChannel.send(SettingsEffect.Connected)
        } finally {
            activity.update { it.copy(connecting = false) }
        }
    }

    private suspend fun connectFailed() {
        activity.update { it.copy(connecting = false) }
        effectChannel.send(SettingsEffect.ConnectFailed)
    }
}
