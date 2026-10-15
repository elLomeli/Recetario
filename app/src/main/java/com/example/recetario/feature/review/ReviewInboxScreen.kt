package com.example.recetario.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.recetario.R
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.GeminiLimitBanner
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.OfflineBanner
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.quotaResetText
import com.example.recetario.feature.list.CenteredMessage
import com.example.recetario.feature.scan.ScanHost
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

private val CardMinWidth = 380.dp
private val ThumbnailWidth = 88.dp
private val ThumbnailHeight = 116.dp
private val FabClearance = 88.dp
private const val REVIEW_STAGE = 2
private const val READ_STAGE = 1

@Composable
fun ReviewInboxScreen(
    onReview: (Long) -> Unit,
    onAddPhoto: (Long) -> Unit,
    savedRecipeId: Long?,
    onSavedRecipeShown: () -> Unit,
) {
    val viewModel = hiltViewModel<ReviewInboxViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.recipe_saved)
    val addPhotoLabel = stringResource(R.string.photo_add)
    val currentOnAddPhoto by rememberUpdatedState(onAddPhoto)
    val scope = rememberCoroutineScope()
    LaunchedEffect(savedRecipeId) {
        val recipeId = savedRecipeId ?: return@LaunchedEffect
        onSavedRecipeShown()
        scope.launch {
            val result = snackbarHostState.showSnackbar(savedMessage, addPhotoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) currentOnAddPhoto(recipeId)
        }
    }
    ScanHost(snackbarHostState) { startScan ->
        ReviewInboxContent(
            state = state,
            onScan = startScan,
            onReview = onReview,
            onRetry = viewModel::onRetry,
            onDiscard = viewModel::onDiscard,
            snackbarHostState = snackbarHostState,
        )
    }
}

@Composable
fun ReviewInboxContent(
    state: ReviewInboxUiState,
    onScan: () -> Unit,
    onReview: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onDiscard: (Long) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var discarding by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.items.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onScan,
                    icon = { Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null) },
                    text = { Text(stringResource(R.string.action_scan_recipe)) },
                    shape = CircleShape,
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Text(
                text = stringResource(R.string.nav_review),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.md)
                    .semantics { heading() },
            )
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.items.isEmpty() -> Column {
                    Notices(state)
                    CenteredMessage {
                        EmptyState(
                            illustration = R.drawable.illustration_other,
                            message = stringResource(R.string.inbox_empty_message),
                            actionLabel = stringResource(R.string.action_scan_recipe),
                            actionIcon = R.drawable.ic_document_scanner,
                            onAction = onScan,
                        )
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(CardMinWidth),
                    contentPadding = PaddingValues(
                        start = MaterialTheme.spacing.lg,
                        end = MaterialTheme.spacing.lg,
                        bottom = FabClearance,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "notices") { Notices(state) }
                    items(state.items, key = { it.id }, contentType = { it.state }) { item ->
                        InboxCard(
                            item = item,
                            online = state.online,
                            onReview = { onReview(item.id) },
                            onRetry = { onRetry(item.id) },
                            onDiscard = { discarding = item.id },
                        )
                    }
                }
            }
        }
    }
    discarding?.let { id ->
        AlertDialog(
            onDismissRequest = { discarding = null },
            title = { Text(stringResource(R.string.inbox_discard_title)) },
            text = { Text(stringResource(R.string.inbox_discard_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        discarding = null
                        onDiscard(id)
                    },
                ) { Text(stringResource(R.string.edit_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { discarding = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun Notices(state: ReviewInboxUiState) {
    val showOffline = !state.online && state.items.any { it.state != ScanJobState.ReadyForReview }
    if (state.geminiLimit is LimitState.Available && !showOffline) return
    Column(
        modifier = Modifier.padding(bottom = MaterialTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        GeminiLimitBanner(state.geminiLimit)
        if (showOffline) OfflineBanner()
    }
}

@Composable
private fun InboxCard(item: InboxItem, online: Boolean, onReview: () -> Unit, onRetry: () -> Unit, onDiscard: () -> Unit) {
    IndexCard(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
            PhotoPrint {
                AsyncImage(
                    model = item.firstPage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(ThumbnailWidth, ThumbnailHeight),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            ) {
                Text(
                    text = item.title ?: stringResource(R.string.inbox_untitled, item.createdAt.localDate()),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(R.plurals.scan_pages_count, item.pageCount, item.pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StageIndicator(current = if (item.state == ScanJobState.ReadyForReview) REVIEW_STAGE else READ_STAGE)
                Text(text = statusText(item, online), style = MaterialTheme.typography.bodyMedium)
                if (item.state == ScanJobState.Processing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MaterialTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDiscard) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.inbox_discard))
            }
            when (item.state) {
                ScanJobState.Error -> OutlinedButton(onClick = onRetry) {
                    Icon(painterResource(R.drawable.ic_sync), contentDescription = null)
                    Spacer(Modifier.width(MaterialTheme.spacing.xs))
                    Text(stringResource(R.string.action_retry))
                }
                ScanJobState.ReadyForReview -> Button(onClick = onReview) {
                    Icon(painterResource(R.drawable.ic_edit_note), contentDescription = null)
                    Spacer(Modifier.width(MaterialTheme.spacing.xs))
                    Text(stringResource(R.string.inbox_review))
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun StageIndicator(current: Int) {
    val stages = listOf(R.string.scan_stage_scan, R.string.scan_stage_read, R.string.scan_stage_review)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        stages.forEachIndexed { index, label ->
            val done = index < current
            val active = index == current
            if (done) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = stringResource(R.string.scan_stage_done),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(MaterialTheme.spacing.md),
                )
            }
            Text(
                text = stringResource(label),
                style = if (active) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                color = when {
                    active -> MaterialTheme.colorScheme.primary
                    done -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.outline
                },
            )
            if (index < stages.lastIndex) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(MaterialTheme.spacing.md),
                )
            }
        }
    }
}

@Composable
private fun statusText(item: InboxItem, online: Boolean): String = when (item.state) {
    ScanJobState.Pending -> stringResource(if (online) R.string.inbox_status_pending else R.string.inbox_status_offline)
    ScanJobState.Processing -> stringResource(R.string.inbox_status_processing)
    ScanJobState.WaitingQuota -> item.retryAt?.let {
        stringResource(R.string.inbox_status_waiting_quota, quotaResetText(it.atZone(ZoneId.systemDefault())))
    } ?: stringResource(R.string.inbox_status_pending)
    ScanJobState.ReadyForReview -> stringResource(R.string.inbox_status_ready)
    ScanJobState.Error -> stringResource(
        when (item.error) {
            ScanError.DeviceNotVerified -> R.string.ai_error_device_not_verified
            ScanError.NotConfigured -> R.string.ai_error_not_configured
            ScanError.NoFreeTier -> R.string.quota_gemini_no_free_tier
            ScanError.Rejected -> R.string.ai_error_rejected
            ScanError.PagesMissing -> R.string.scan_error_pages_missing
            ScanError.Unreadable, null -> R.string.scan_error_unreadable
        },
    )
}

private fun Instant.localDate(): String =
    atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

private val previewItems = persistentListOf(
    InboxItem(1, ScanJobState.ReadyForReview, null, "Pastel de elote de la abuela Rosa", null, 2, null, Instant.EPOCH),
    InboxItem(2, ScanJobState.Processing, null, null, null, 1, null, Instant.EPOCH),
    InboxItem(3, ScanJobState.Error, ScanError.Rejected, null, null, 3, null, Instant.EPOCH),
)

@RecetarioPreviews
@Composable
private fun ReviewInboxPreview() {
    RecetarioTheme {
        PaperSurface {
            ReviewInboxContent(
                state = ReviewInboxUiState(
                    loading = false,
                    items = previewItems,
                    geminiLimit = LimitState.Reached(null),
                ),
                onScan = {},
                onReview = {},
                onRetry = {},
                onDiscard = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun EmptyInboxPreview() {
    RecetarioTheme {
        PaperSurface {
            ReviewInboxContent(
                state = ReviewInboxUiState(loading = false, online = false),
                onScan = {},
                onReview = {},
                onRetry = {},
                onDiscard = {},
            )
        }
    }
}
