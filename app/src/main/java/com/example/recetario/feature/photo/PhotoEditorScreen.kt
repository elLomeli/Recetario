package com.example.recetario.feature.photo

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.image.GeminiApp
import com.example.recetario.core.image.domain.GeminiImagePrompt
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.feature.list.CenteredMessage
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.coroutines.launch

private val SideBySideMinWidth = 840.dp
private val ControlsMaxWidth = 420.dp
private val PreviewMinHeight = 240.dp
private val ProgressStrokeWidth = 2.dp
private const val PREVIEW_WEIGHT = 1.4f

@Composable
fun PhotoEditorScreen(recipeId: Long, onClose: () -> Unit) {
    val viewModel = hiltViewModel<PhotoEditorViewModel, PhotoEditorViewModel.Factory>(
        creationCallback = { factory -> factory.create(recipeId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var geminiMissing by rememberSaveable { mutableStateOf(false) }
    val promptLabel = stringResource(R.string.gemini_prompt_label)
    val problemMessages = photoProblemMessages()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                PhotoEditorEffect.Saved, PhotoEditorEffect.Restored -> currentOnClose()
                is PhotoEditorEffect.ShareToGemini -> {
                    GeminiApp.copyToClipboard(context, promptLabel, GeminiImagePrompt.ENHANCE)
                    if (!GeminiApp.shareImage(context, effect.image, GeminiImagePrompt.ENHANCE)) geminiMissing = true
                }
                is PhotoEditorEffect.Failed -> launch { snackbarHostState.showSnackbar(problemMessages.getValue(effect.problem)) }
            }
        }
    }
    PhotoEditorContent(
        state = state,
        actions = viewModel,
        onClose = onClose,
        onEnhanceWithGemini = {
            if (GeminiApp.isInstalled(context)) viewModel.onEnhanceWithGemini() else geminiMissing = true
        },
        snackbarHostState = snackbarHostState,
    )
    if (geminiMissing) GeminiMissingDialog(onDismiss = { geminiMissing = false })
}

@Composable
fun PhotoEditorContent(
    state: PhotoEditorUiState,
    actions: PhotoEditorActions,
    onClose: () -> Unit,
    onEnhanceWithGemini: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmingRestore by rememberSaveable { mutableStateOf(false) }
    val askBeforeClosing = state.hasChanges && !state.saving
    BackHandler(enabled = askBeforeClosing) { confirmingDiscard = true }
    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .fillMaxSize(),
        ) {
            EditorHeader(
                saving = state.saving,
                canSave = state.preview != null,
                onClose = { if (askBeforeClosing) confirmingDiscard = true else onClose() },
                onSave = actions::onSave,
            )
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.notFound -> CenteredMessage {
                    EmptyState(
                        illustration = R.drawable.illustration_other,
                        message = stringResource(R.string.photo_editor_missing),
                        actionLabel = stringResource(R.string.action_back),
                        actionIcon = R.drawable.ic_arrow_back,
                        onAction = onClose,
                    )
                }
                else -> EditorBody(
                    state = state,
                    actions = actions,
                    onEnhanceWithGemini = onEnhanceWithGemini,
                    onRestore = { confirmingRestore = true },
                )
            }
        }
    }
    if (confirmingDiscard) {
        AlertDialog(
            onDismissRequest = { confirmingDiscard = false },
            title = { Text(stringResource(R.string.photo_discard_title)) },
            text = { Text(stringResource(R.string.photo_discard_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDiscard = false
                        onClose()
                    },
                ) { Text(stringResource(R.string.edit_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDiscard = false }) { Text(stringResource(R.string.edit_keep_editing)) }
            },
        )
    }
    if (confirmingRestore) {
        AlertDialog(
            onDismissRequest = { confirmingRestore = false },
            title = { Text(stringResource(R.string.photo_restore_title)) },
            text = { Text(stringResource(R.string.photo_restore_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingRestore = false
                        actions.onRestoreOriginal()
                    },
                ) { Text(stringResource(R.string.photo_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingRestore = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EditorHeader(saving: Boolean, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = MaterialTheme.spacing.xs, end = MaterialTheme.spacing.md, top = MaterialTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close))
        }
        Text(
            text = stringResource(R.string.photo_editor_title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Button(onClick = onSave, enabled = canSave && !saving) {
            if (saving) {
                CircularProgressIndicator(strokeWidth = ProgressStrokeWidth, modifier = Modifier.size(ButtonDefaults.IconSize))
            } else {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            }
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(R.string.action_save))
        }
    }
}

@Composable
private fun EditorBody(
    state: PhotoEditorUiState,
    actions: PhotoEditorActions,
    onEnhanceWithGemini: () -> Unit,
    onRestore: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= SideBySideMinWidth) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MaterialTheme.spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                ComparablePreview(state, Modifier.weight(PREVIEW_WEIGHT).fillMaxSize())
                Controls(
                    state = state,
                    actions = actions,
                    onEnhanceWithGemini = onEnhanceWithGemini,
                    onRestore = onRestore,
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(MaterialTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg),
            ) {
                ComparablePreview(state, Modifier.fillMaxWidth().heightIn(min = PreviewMinHeight))
                Controls(state, actions, onEnhanceWithGemini, onRestore)
            }
        }
    }
}

@Composable
private fun ComparablePreview(state: PhotoEditorUiState, modifier: Modifier = Modifier) {
    var comparing by remember { mutableStateOf(false) }
    val comparingDescription = stringResource(R.string.photo_compare_hint)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
        PhotoPrint(modifier = Modifier.weight(1f, fill = false)) {
            val bitmap = if (comparing) state.original else state.preview ?: state.original
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = comparingDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    comparing = true
                                    tryAwaitRelease()
                                    comparing = false
                                },
                            )
                        },
                )
            }
        }
        Text(
            text = stringResource(if (comparing) R.string.photo_showing_original else R.string.photo_compare_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun Controls(
    state: PhotoEditorUiState,
    actions: PhotoEditorActions,
    onEnhanceWithGemini: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val adjustments = state.adjustments
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        FilledTonalButton(onClick = actions::onAutoEnhance, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_auto_fix_high), contentDescription = null)
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(R.string.photo_auto))
        }
        AdjustmentSlider(R.string.photo_brightness, adjustments.brightness, actions::onBrightnessChange)
        AdjustmentSlider(R.string.photo_contrast, adjustments.contrast, actions::onContrastChange)
        AdjustmentSlider(R.string.photo_warmth, adjustments.warmth, actions::onWarmthChange)
        AdjustmentSlider(R.string.photo_saturation, adjustments.saturation, actions::onSaturationChange)
        AdjustmentSlider(R.string.photo_sharpness, adjustments.sharpness, actions::onSharpnessChange, range = 0f..1f)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = actions::onRotate) {
                Icon(painterResource(R.drawable.ic_rotate_right), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.photo_rotate))
            }
            FilterChip(
                selected = adjustments.cropToFourThree,
                onClick = { actions.onCropChange(!adjustments.cropToFourThree) },
                label = { Text(stringResource(R.string.photo_crop)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_crop),
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                },
            )
            TextButton(onClick = actions::onReset) {
                Icon(painterResource(R.drawable.ic_undo), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.photo_reset))
            }
        }
        if (adjustments.cropToFourThree) {
            AdjustmentSlider(R.string.photo_crop_position, adjustments.cropPosition, actions::onCropPositionChange, range = 0f..1f)
        }
        OutlinedButton(onClick = onEnhanceWithGemini, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_auto_awesome), contentDescription = null)
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(R.string.photo_enhance_gemini))
        }
        if (state.hasOriginal) {
            TextButton(onClick = onRestore, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.ic_restore), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.photo_restore))
            }
        }
    }
}

@Composable
private fun AdjustmentSlider(
    @StringRes label: Int,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = -1f..1f,
) {
    val text = stringResource(label)
    Column {
        Text(text, style = MaterialTheme.typography.labelLarge)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = text },
        )
    }
}

@RecetarioPreviews
@Composable
private fun PhotoEditorPreview() {
    RecetarioTheme {
        PaperSurface {
            PhotoEditorContent(
                state = PhotoEditorUiState(loading = false, hasOriginal = true),
                actions = object : PhotoEditorActions {},
                onClose = {},
                onEnhanceWithGemini = {},
            )
        }
    }
}
