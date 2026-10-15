package com.example.recetario.feature.scan

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.recetario.MainDispatcherRule
import com.example.recetario.core.data.FakeScanRepository
import com.example.recetario.core.data.UserPreferencesRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val scans = FakeScanRepository()
    private lateinit var preferences: UserPreferencesRepository

    private fun TestScope.viewModel(): ScanViewModel {
        preferences = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(folder.root, "test.preferences_pb") },
            ),
        )
        return ScanViewModel(scans, preferences)
    }

    private suspend fun ScanViewModel.awaitDialog(): ScanDialog? = uiState.first { it.dialog != null }.dialog

    @Test
    fun theFirstScanShowsThePrivacyNoticeBeforeOpeningTheScanner() = runTest {
        val viewModel = viewModel()

        viewModel.onScanRequested()

        assertEquals(ScanDialog.Privacy, viewModel.awaitDialog())
    }

    @Test
    fun acceptingThePrivacyNoticeIsRememberedAndOpensTheScanner() = runTest {
        val viewModel = viewModel()
        viewModel.onScanRequested()
        viewModel.awaitDialog()

        viewModel.onPrivacyAccepted()

        assertEquals(ScanEffect.LaunchScanner, viewModel.effects.first())
        assertNull(viewModel.uiState.value.dialog)
        assertTrue(preferences.preferences.first().privacyNoticeAccepted)
    }

    @Test
    fun lowStorageWarnsBeforeScanning() = runTest {
        val viewModel = viewModel()
        preferences.setPrivacyNoticeAccepted(true)
        scans.hasRoom = false

        viewModel.onScanRequested()

        assertEquals(ScanDialog.LowStorage, viewModel.awaitDialog())
    }

    @Test
    fun anAcceptedNoticeGoesStraightToTheScanner() = runTest {
        val viewModel = viewModel()
        preferences.setPrivacyNoticeAccepted(true)

        viewModel.onScanRequested()

        assertEquals(ScanEffect.LaunchScanner, viewModel.effects.first())
        assertNull(viewModel.uiState.value.dialog)
    }
}
