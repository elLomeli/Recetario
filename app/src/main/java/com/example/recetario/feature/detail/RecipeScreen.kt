package com.example.recetario.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.feature.photo.RecipePhotoHost
import com.example.recetario.ui.theme.spacing
import kotlinx.coroutines.launch

@Composable
fun RecipeScreen(
    recipeId: Long,
    onClose: () -> Unit,
    onCook: (recipeId: Long, servings: Int?) -> Unit,
    onEdit: (Long) -> Unit,
    onEditPhoto: (Long) -> Unit,
    modifier: Modifier = Modifier,
    openPhotos: Boolean = false,
    onPhotosOpened: () -> Unit = {},
    savedRecipeId: Long? = null,
    onSavedRecipeShown: () -> Unit = {},
) {
    val viewModel = hiltViewModel<RecipeDetailViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cookbooks by viewModel.cookbooks.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var choosingCookbooks by rememberSaveable { mutableStateOf(false) }
    val deletedMessage = stringResource(R.string.deleted_message)
    val undoLabel = stringResource(R.string.action_undo)
    val savedMessage = stringResource(R.string.recipe_saved)

    LaunchedEffect(recipeId) { viewModel.select(recipeId) }
    LaunchedEffect(savedRecipeId) {
        if (savedRecipeId == null) return@LaunchedEffect
        onSavedRecipeShown()
        scope.launch { snackbarHostState.showSnackbar(savedMessage) }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RecipeDetailEffect.Deleted -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = deletedMessage,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onUndoDelete(effect.recipeId)
                    } else {
                        viewModel.onDeletionMessageDismissed(effect.recipeId)
                        onClose()
                    }
                }
            }
        }
    }

    RecipePhotoHost(snackbarHostState, onEditPhoto) { showPhotos ->
        LaunchedEffect(openPhotos) {
            if (!openPhotos) return@LaunchedEffect
            onPhotosOpened()
            showPhotos(recipeId)
        }
        Scaffold(
            modifier = modifier,
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            RecipeDetailPane(
                state = state,
                showBack = true,
                onBack = onClose,
                onIncreaseServings = viewModel::onIncreaseServings,
                onDecreaseServings = viewModel::onDecreaseServings,
                onIngredientToggled = viewModel::onIngredientToggled,
                onFavoriteToggled = viewModel::onFavoriteToggled,
                onDeleteConfirmed = viewModel::onDeleteConfirmed,
                onCook = { recipe -> onCook(recipe.id, recipe.servings) },
                onEdit = { recipe -> onEdit(recipe.id) },
                onImageClick = { recipe -> showPhotos(recipe.id) },
                onCookbooks = { choosingCookbooks = true },
                modifier = Modifier.padding(padding),
            )
        }
    }
    val recipe = (state as? RecipeDetailUiState.Content)?.recipe
    if (choosingCookbooks && recipe != null) {
        CookbooksDialog(
            cookbooks = cookbooks,
            selected = recipe.cookbookIds,
            onDismiss = { choosingCookbooks = false },
            onConfirm = {
                viewModel.onCookbooksChanged(it)
                choosingCookbooks = false
            },
        )
    }
}

@Composable
private fun CookbooksDialog(
    cookbooks: List<Cookbook>,
    selected: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(selected.toList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cookbooks_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xxs)) {
                Text(
                    text = stringResource(R.string.cookbooks_dialog_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                cookbooks.forEach { book ->
                    val checked = book.id in chosen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = checked, role = Role.Checkbox) {
                                chosen = if (checked) chosen - book.id else chosen + book.id
                            }
                            .padding(vertical = MaterialTheme.spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(book.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = MaterialTheme.spacing.sm))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen.toSet()) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
