package com.example.recetario.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.core.backup.BackupEntry
import com.example.recetario.core.data.BackupProblem
import com.example.recetario.core.data.BackupStatus
import com.example.recetario.ui.theme.RecetarioTheme
import java.time.LocalDate
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val connected = BackupStatus(account = "cocina@example.com")
    private val entry = BackupEntry("remote-1", LocalDate.of(2026, 10, 14))

    private class RecordingActions : SettingsActions {
        val calls = mutableListOf<String>()

        override fun onConnect() {
            calls += "connect"
        }

        override fun onBackUpNow() {
            calls += "backup"
        }

        override fun onShowBackups() {
            calls += "list"
        }

        override fun onBackupChosen(entry: BackupEntry) {
            calls += "chose ${entry.id}"
        }

        override fun onRestoreConfirmed() {
            calls += "restore"
        }
    }

    private val actions = RecordingActions()

    private fun show(state: SettingsUiState) {
        compose.setContent { RecetarioTheme { SettingsContent(state = state, actions = actions) } }
    }

    @Test
    fun withoutAnAccountTheBackupInvitesToConnectDrive() {
        show(SettingsUiState())

        compose.onNodeWithText(context.getString(R.string.backup_connect)).performScrollTo().performClick()

        assertEquals(listOf("connect"), actions.calls)
    }

    @Test
    fun aConnectedAccountShowsTheAccountAndCanBackUpNow() {
        show(SettingsUiState(backup = connected))

        compose.onNodeWithText(context.getString(R.string.backup_account, "cocina@example.com")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.backup_never)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.backup_now)).performScrollTo().performClick()

        assertEquals(listOf("backup"), actions.calls)
    }

    @Test
    fun aFullDriveExplainsTheBackupIsPaused() {
        show(SettingsUiState(backup = connected.copy(problem = BackupProblem.StorageFull, neededBytes = 52_000_000)))

        compose.onNodeWithText(context.getString(R.string.backup_full_title)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tus recetas siguen seguras", substring = true).assertIsDisplayed()
    }

    @Test
    fun buttonsWaitWhileABackupIsRunning() {
        show(SettingsUiState(backup = connected, backingUp = true))

        compose.onNodeWithText(context.getString(R.string.backup_running)).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.backup_now)) and hasClickAction()).assertIsNotEnabled()
        compose.onNode(hasText(context.getString(R.string.backup_restore)) and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun restoringAsksWhichBackupAndThenForConfirmation() {
        show(SettingsUiState(backup = connected, activity = BackupActivity(backups = persistentListOf(entry))))

        compose.onNode(hasText("2026", substring = true) and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf("chose remote-1"), actions.calls)
    }

    @Test
    fun theRestoreConfirmationWarnsBeforeReplacing() {
        show(SettingsUiState(backup = connected, activity = BackupActivity(confirming = entry)))

        compose.onNodeWithText(context.getString(R.string.backup_restore_title)).assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.backup_restore)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf("restore"), actions.calls)
    }
}
