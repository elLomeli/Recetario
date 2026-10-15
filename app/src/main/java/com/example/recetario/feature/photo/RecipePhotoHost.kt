package com.example.recetario.feature.photo

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.image.GeminiApp
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.ui.theme.HandwrittenNumberTextStyle
import com.example.recetario.ui.theme.spacing
import kotlinx.coroutines.launch

private val SheetMaxWidth = 640.dp

@Composable
fun RecipePhotoHost(
    snackbarHostState: SnackbarHostState,
    onEditPhoto: (Long) -> Unit,
    content: @Composable (openPhotos: (Long) -> Unit) -> Unit,
) {
    val viewModel = hiltViewModel<RecipePhotoViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var geminiMissing by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onPhotoTaken)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), viewModel::onPhotoPicked)
    val savedMessage = stringResource(R.string.photo_saved)
    val restoredMessage = stringResource(R.string.photo_restored)
    val promptLabel = stringResource(R.string.gemini_prompt_label)
    val problemMessages = photoProblemMessages()
    val currentOnEditPhoto by rememberUpdatedState(onEditPhoto)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PhotoEffect.LaunchCamera -> camera.launch(effect.target)
                PhotoEffect.LaunchPicker -> picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                is PhotoEffect.OpenGemini -> {
                    GeminiApp.copyToClipboard(context, promptLabel, effect.prompt)
                    if (!GeminiApp.open(context)) geminiMissing = true
                }
                is PhotoEffect.EditPhoto -> currentOnEditPhoto(effect.recipeId)
                PhotoEffect.Saved -> launch { snackbarHostState.showSnackbar(savedMessage) }
                PhotoEffect.Restored -> launch { snackbarHostState.showSnackbar(restoredMessage) }
                is PhotoEffect.Failed -> launch { snackbarHostState.showSnackbar(problemMessages.getValue(effect.problem)) }
            }
        }
    }
    content(viewModel::open)
    state.sheet?.let { sheet ->
        PhotoOptionsSheet(
            sheet = sheet,
            onDismiss = viewModel::onDismissSheet,
            onTakePhoto = viewModel::onTakePhoto,
            onPickFromGallery = viewModel::onPickFromGallery,
            onCreateWithGemini = {
                if (GeminiApp.isInstalled(context)) viewModel.onCreateWithGemini() else geminiMissing = true
            },
            onEdit = viewModel::onEditPhoto,
            onRestore = viewModel::onRestoreOriginal,
        )
    }
    state.prompt?.let { prompt ->
        GeminiPromptSheet(
            prompt = prompt.text,
            onPromptChange = viewModel::onPromptChange,
            onConfirm = viewModel::onCopyAndOpenGemini,
            onDismiss = viewModel::onDismissPrompt,
        )
    }
    if (geminiMissing) GeminiMissingDialog(onDismiss = { geminiMissing = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoOptionsSheet(
    sheet: PhotoSheet,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onCreateWithGemini: () -> Unit,
    onEdit: () -> Unit,
    onRestore: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetMaxWidth = SheetMaxWidth) {
        Column(modifier = Modifier.navigationBarsPadding().padding(bottom = MaterialTheme.spacing.md)) {
            Text(
                text = stringResource(R.string.photo_sheet_title, sheet.recipeName),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.sm)
                    .semantics { heading() },
            )
            SheetOption(R.drawable.ic_photo_camera, R.string.photo_take, onTakePhoto)
            SheetOption(R.drawable.ic_photo_library, R.string.photo_pick, onPickFromGallery)
            SheetOption(R.drawable.ic_auto_awesome, R.string.photo_create_gemini, onCreateWithGemini)
            if (sheet.hasImage) SheetOption(R.drawable.ic_tune, R.string.photo_edit, onEdit)
            if (sheet.hasOriginal) SheetOption(R.drawable.ic_restore, R.string.photo_restore, onRestore)
        }
    }
}

@Composable
private fun SheetOption(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = MaterialTheme.spacing.xs),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeminiPromptSheet(prompt: String, onPromptChange: (String) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetMaxWidth = SheetMaxWidth) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MaterialTheme.spacing.lg)
                .padding(bottom = MaterialTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        ) {
            Text(
                text = stringResource(R.string.gemini_create_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            GuideStep(1, R.string.gemini_step_review)
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                label = { Text(stringResource(R.string.gemini_prompt_label)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            GuideStep(2, R.string.gemini_step_paste)
            GuideStep(3, R.string.gemini_step_share)
            Button(onClick = onConfirm, enabled = prompt.isNotBlank(), modifier = Modifier.align(Alignment.End)) {
                Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.gemini_copy_and_open))
            }
        }
    }
}

@Composable
private fun GuideStep(number: Int, @StringRes text: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        Text(
            text = number.toString(),
            style = HandwrittenNumberTextStyle,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = MaterialTheme.spacing.xl),
        )
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun GeminiMissingDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_auto_awesome), contentDescription = null) },
        title = { Text(stringResource(R.string.gemini_missing_title)) },
        text = { Text(stringResource(R.string.gemini_missing_body)) },
        confirmButton = {
            TextButton(
                onClick = {
                    GeminiApp.openStore(context)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.gemini_open_store)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_understood)) } },
    )
}

@Composable
fun photoProblemMessages(): Map<ImageProblem?, String> = mapOf(
    ImageProblem.Unsupported to stringResource(R.string.photo_error_unsupported),
    ImageProblem.TooLarge to stringResource(R.string.photo_error_too_large),
    ImageProblem.Corrupt to stringResource(R.string.photo_error_corrupt),
    ImageProblem.NoSpace to stringResource(R.string.photo_error_no_space),
    null to stringResource(R.string.photo_error_generic),
)
