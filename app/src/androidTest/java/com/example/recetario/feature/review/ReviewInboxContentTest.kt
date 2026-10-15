package com.example.recetario.feature.review

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.quota.LimitState
import com.example.recetario.ui.theme.RecetarioTheme
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewInboxContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val reviewed = mutableListOf<Long>()
    private val retried = mutableListOf<Long>()
    private val discarded = mutableListOf<Long>()
    private var scans = 0

    private fun item(id: Long, state: ScanJobState, title: String? = null, error: ScanError? = null) =
        InboxItem(id, state, error, title, null, 1, null, Instant.EPOCH)

    private fun show(state: ReviewInboxUiState) {
        compose.setContent {
            RecetarioTheme {
                ReviewInboxContent(
                    state = state,
                    onScan = { scans++ },
                    onReview = { reviewed += it },
                    onRetry = { retried += it },
                    onDiscard = { discarded += it },
                )
            }
        }
    }

    @Test
    fun aReadyScanOpensTheReview() {
        show(ReviewInboxUiState(loading = false, items = persistentListOf(item(7, ScanJobState.ReadyForReview, "Flan"))))

        compose.onNodeWithText("Flan").assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.inbox_review)) and hasClickAction()).performClick()

        assertEquals(listOf(7L), reviewed)
    }

    @Test
    fun aFailedScanExplainsWhatHappenedAndCanBeRetried() {
        show(
            ReviewInboxUiState(
                loading = false,
                items = persistentListOf(item(3, ScanJobState.Error, error = ScanError.DeviceNotVerified)),
            ),
        )

        compose.onNodeWithText(context.getString(R.string.ai_error_device_not_verified)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_retry)).performClick()

        assertEquals(listOf(3L), retried)
    }

    @Test
    fun discardingAsksForConfirmationFirst() {
        show(ReviewInboxUiState(loading = false, items = persistentListOf(item(5, ScanJobState.Pending))))

        compose.onNodeWithText(context.getString(R.string.inbox_discard)).performClick()
        assertEquals(emptyList<Long>(), discarded)

        compose.onNodeWithText(context.getString(R.string.inbox_discard_title)).assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.edit_discard_confirm)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf(5L), discarded)
    }

    @Test
    fun theDailyLimitShowsWhenReadingResumesAndThatNothingWasLost() {
        val resetsAt = ZonedDateTime.now(ZoneId.systemDefault()).plusDays(1).withHour(1).withMinute(0)
        show(
            ReviewInboxUiState(
                loading = false,
                items = persistentListOf(item(1, ScanJobState.WaitingQuota)),
                geminiLimit = LimitState.Reached(resetsAt),
            ),
        )

        compose.onNodeWithText(context.getString(R.string.quota_gemini_daily_title)).assertIsDisplayed()
        compose.onNodeWithText("No se perdió nada", substring = true).assertIsDisplayed()
    }

    @Test
    fun beingOfflineIsMentionedWithoutBlockingTheTray() {
        show(ReviewInboxUiState(loading = false, online = false, items = persistentListOf(item(1, ScanJobState.Pending))))

        compose.onNodeWithText(context.getString(R.string.offline_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.inbox_status_offline)).assertIsDisplayed()
    }

    @Test
    fun anEmptyTrayInvitesToScan() {
        show(ReviewInboxUiState(loading = false))

        compose.onNodeWithText(context.getString(R.string.action_scan_recipe)).performClick()

        assertEquals(1, scans)
    }
}
