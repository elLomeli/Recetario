package com.example.recetario.feature.photo

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.recetario.R
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

private val PageMaxWidth = 640.dp
private val SharedImageHeight = 220.dp

@Composable
fun ShareImageScreen(image: Uri, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val viewModel = hiltViewModel<ShareImageViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val problemMessages = photoProblemMessages()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ShareImageEffect.Done -> currentOnDone(effect.recipeName)
                is ShareImageEffect.Failed -> launch { snackbarHostState.showSnackbar(problemMessages.getValue(effect.problem)) }
            }
        }
    }
    ShareImageContent(
        state = state,
        image = image,
        onUse = { viewModel.onConfirm(it, image) },
        onChooseOther = viewModel::onChooseOther,
        onQueryChange = viewModel::onQueryChange,
        onRecipeSelected = viewModel::onRecipeSelected,
        onDismissConfirmation = viewModel::onDismissConfirmation,
        onCancel = onCancel,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun ShareImageContent(
    state: ShareImageUiState,
    image: Any?,
    onUse: (RecipeChoice) -> Unit,
    onChooseOther: () -> Unit,
    onQueryChange: (String) -> Unit,
    onRecipeSelected: (RecipeChoice) -> Unit,
    onDismissConfirmation: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = PageMaxWidth)
                    .fillMaxWidth()
                    .padding(MaterialTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
            ) {
                Text(
                    text = stringResource(R.string.share_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                PhotoPrint(modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    AsyncImage(
                        model = image,
                        contentDescription = stringResource(R.string.share_image_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(SharedImageHeight),
                    )
                }
                val suggested = state.suggested
                when {
                    state.loading || state.saving -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    suggested != null && !state.choosingOther -> {
                        Text(stringResource(R.string.share_use_for, suggested.name), style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                        ) {
                            Button(onClick = { onUse(suggested) }) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                                Text(stringResource(R.string.share_use))
                            }
                            OutlinedButton(onClick = onChooseOther) { Text(stringResource(R.string.share_choose_other)) }
                            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                        }
                    }
                    else -> RecipePicker(state, onQueryChange, onRecipeSelected, onCancel)
                }
            }
        }
    }
    state.confirming?.let { choice ->
        AlertDialog(
            onDismissRequest = onDismissConfirmation,
            title = { Text(stringResource(R.string.share_use_for, choice.name)) },
            text = { Text(stringResource(R.string.share_replace_note)) },
            confirmButton = { TextButton(onClick = { onUse(choice) }) { Text(stringResource(R.string.share_use)) } },
            dismissButton = { TextButton(onClick = onDismissConfirmation) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun RecipePicker(
    state: ShareImageUiState,
    onQueryChange: (String) -> Unit,
    onRecipeSelected: (RecipeChoice) -> Unit,
    onCancel: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
        Text(stringResource(R.string.share_pick_recipe), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.recipes.isEmpty()) {
            Text(stringResource(R.string.share_no_recipes), style = MaterialTheme.typography.bodyLarge)
        }
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(state.recipes, key = { it.id }) { choice ->
                ListItem(
                    headlineContent = { Text(choice.name) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_menu_book), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onRecipeSelected(choice) },
                )
            }
        }
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.action_cancel)) }
    }
}

@RecetarioPreviews
@Composable
private fun ShareImageSuggestedPreview() {
    RecetarioTheme {
        PaperSurface {
            ShareImageContent(
                state = ShareImageUiState(loading = false, suggested = RecipeChoice(1, "Flan napolitano")),
                image = null,
                onUse = {},
                onChooseOther = {},
                onQueryChange = {},
                onRecipeSelected = {},
                onDismissConfirmation = {},
                onCancel = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun ShareImagePickerPreview() {
    RecetarioTheme {
        PaperSurface {
            ShareImageContent(
                state = ShareImageUiState(
                    loading = false,
                    recipes = persistentListOf(RecipeChoice(1, "Flan napolitano"), RecipeChoice(2, "Mole poblano")),
                ),
                image = null,
                onUse = {},
                onChooseOther = {},
                onQueryChange = {},
                onRecipeSelected = {},
                onDismissConfirmation = {},
                onCancel = {},
            )
        }
    }
}
