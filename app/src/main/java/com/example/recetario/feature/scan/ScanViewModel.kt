package com.example.recetario.feature.scan

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.ScanRepository
import com.example.recetario.core.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScanDialog { Privacy, LowStorage }

@Immutable
data class ScanUiState(val dialog: ScanDialog? = null, val importing: Boolean = false)

sealed interface ScanEffect {
    data object LaunchScanner : ScanEffect
    data object Enqueued : ScanEffect
    data object SaveFailed : ScanEffect
    data object ScannerUnavailable : ScanEffect
}

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val scans: ScanRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    private val state = MutableStateFlow(ScanUiState())
    private val effectChannel = Channel<ScanEffect>(Channel.BUFFERED)

    val uiState: StateFlow<ScanUiState> = state.asStateFlow()
    val effects: Flow<ScanEffect> = effectChannel.receiveAsFlow()

    fun onScanRequested() {
        if (state.value.importing) return
        viewModelScope.launch {
            val dialog = when {
                !preferences.preferences.first().privacyNoticeAccepted -> ScanDialog.Privacy
                !scans.hasRoomForScan() -> ScanDialog.LowStorage
                else -> null
            }
            state.update { it.copy(dialog = dialog) }
            if (dialog == null) effectChannel.send(ScanEffect.LaunchScanner)
        }
    }

    fun onPrivacyAccepted() {
        viewModelScope.launch {
            preferences.setPrivacyNoticeAccepted(true)
            onScanRequested()
        }
    }

    fun onDialogDismissed() = state.update { it.copy(dialog = null) }

    fun onPagesScanned(pages: List<Uri>) {
        if (pages.isEmpty() || state.value.importing) return
        state.update { it.copy(importing = true) }
        viewModelScope.launch {
            try {
                scans.enqueue(pages)
                effectChannel.send(ScanEffect.Enqueued)
            } catch (e: IOException) {
                effectChannel.send(ScanEffect.SaveFailed)
            } finally {
                state.update { it.copy(importing = false) }
            }
        }
    }

    fun onScannerUnavailable() {
        effectChannel.trySend(ScanEffect.ScannerUnavailable)
    }
}
