package com.example.recetario.feature.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.recetario.core.ai.domain.TranscriptionParser
import com.example.recetario.core.ui.PhotoPrint
import com.example.recetario.feature.detail.ScanPager
import com.example.recetario.feature.detail.ScanViewer
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.ReorderableColumn
import com.example.recetario.core.ui.cardStock
import com.example.recetario.core.ui.labelRes
import com.example.recetario.core.ui.CenteredMessage
import com.example.recetario.ui.theme.HandwrittenNumberTextStyle
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.launch

private const val LINES_WEIGHT = 1.2f
private val TwoColumnMinWidth = 840.dp
private val SideBySideMinWidth = 900.dp
private val PageMaxWidth = 1200.dp
private val NumberFieldMinWidth = 140.dp
private val DraggedElevation = 6.dp
private val ProgressStrokeWidth = 2.dp

@Composable
fun EditRecipeScreen(
    recipeId: Long?,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
    scanJobId: Long? = null,
    cookbookId: Long? = null,
) {
    val viewModel = hiltViewModel<EditRecipeViewModel, EditRecipeViewModel.Factory>(
        creationCallback = { factory -> factory.create(recipeId, scanJobId, cookbookId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ingredientRemoved = stringResource(R.string.edit_ingredient_removed)
    val stepRemoved = stringResource(R.string.edit_step_removed)
    val undo = stringResource(R.string.action_undo)
    val saveFailed = stringResource(R.string.edit_save_failed)
    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is EditRecipeEffect.Saved -> currentOnSaved(effect.recipeId)
                is EditRecipeEffect.LineRemoved -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch {
                        val result = snackbarHostState.showSnackbar(
                            message = if (effect.kind == LineKind.Ingredient) ingredientRemoved else stepRemoved,
                            actionLabel = undo,
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.onUndoRemoveLine()
                    }
                }
                EditRecipeEffect.SaveFailed -> launch { snackbarHostState.showSnackbar(saveFailed) }
            }
        }
    }
    EditRecipeContent(
        state = state,
        actions = viewModel,
        onSave = viewModel::onSave,
        onClose = onClose,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun EditRecipeContent(
    state: EditRecipeUiState,
    actions: RecipeFormActions,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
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
                .imePadding()
                .fillMaxSize(),
        ) {
            EditHeader(
                title = when {
                    state.isReview -> R.string.review_title
                    state.isNew -> R.string.action_new_recipe
                    else -> R.string.edit_title_edit
                },
                saving = state.saving,
                canSave = !state.loading && !state.notFound,
                onClose = { if (askBeforeClosing) confirmingDiscard = true else onClose() },
                onSave = onSave,
            )
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.notFound -> CenteredMessage {
                    EmptyState(
                        illustration = R.drawable.illustration_other,
                        message = stringResource(R.string.detail_not_found),
                        actionLabel = stringResource(R.string.action_back),
                        actionIcon = R.drawable.ic_arrow_back,
                        onAction = onClose,
                    )
                }
                state.scanPages.isNotEmpty() -> ReviewBody(state, actions)
                else -> RecipeFormContent(form = state.form, errors = state.errors, focus = state.focus, actions = actions)
            }
        }
    }
    if (confirmingDiscard) {
        AlertDialog(
            onDismissRequest = { confirmingDiscard = false },
            title = { Text(stringResource(R.string.edit_discard_title)) },
            text = { Text(stringResource(R.string.edit_discard_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDiscard = false
                        onClose()
                    },
                ) {
                    Text(stringResource(R.string.edit_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDiscard = false }) { Text(stringResource(R.string.edit_keep_editing)) }
            },
        )
    }
}

@Composable
private fun EditHeader(@StringRes title: Int, saving: Boolean, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MaterialTheme.spacing.xs,
                end = MaterialTheme.spacing.md,
                top = MaterialTheme.spacing.xxs,
                bottom = MaterialTheme.spacing.xxs,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
    ) {
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close))
        }
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Button(onClick = onSave, enabled = canSave && !saving) {
            if (saving) {
                CircularProgressIndicator(
                    strokeWidth = ProgressStrokeWidth,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
            } else {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            }
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(R.string.action_save))
        }
    }
}

@Composable
private fun ReviewBody(state: EditRecipeUiState, actions: RecipeFormActions) {
    var viewingScan by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideBySide = maxWidth >= SideBySideMinWidth
        Column(modifier = Modifier.fillMaxSize()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (state.uncertainWords > 0) {
                        pluralStringResource(R.plurals.review_uncertain_words, state.uncertainWords, state.uncertainWords)
                    } else {
                        stringResource(R.string.review_check_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!sideBySide) {
                    OutlinedButton(onClick = { viewingScan = true }) {
                        Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null)
                        Spacer(Modifier.width(MaterialTheme.spacing.xs))
                        Text(stringResource(R.string.review_view_scan))
                    }
                }
            }
            if (sideBySide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    PhotoPrint(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = MaterialTheme.spacing.lg, bottom = MaterialTheme.spacing.lg),
                    ) {
                        ScanPager(pages = state.scanPages, modifier = Modifier.fillMaxSize())
                    }
                    RecipeFormContent(
                        form = state.form,
                        errors = state.errors,
                        focus = state.focus,
                        actions = actions,
                        modifier = Modifier.weight(LINES_WEIGHT),
                    )
                }
            } else {
                RecipeFormContent(form = state.form, errors = state.errors, focus = state.focus, actions = actions)
            }
        }
    }
    if (viewingScan) ScanViewer(pages = state.scanPages, initialPage = 0, onDismiss = { viewingScan = false })
}

@Composable
fun RecipeFormContent(
    form: RecipeForm,
    errors: ImmutableMap<FormField, FieldError>,
    focus: FormField?,
    actions: RecipeFormActions,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= TwoColumnMinWidth
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val page = Modifier
                .widthIn(max = PageMaxWidth)
                .fillMaxWidth()
                .padding(
                    start = MaterialTheme.spacing.lg,
                    end = MaterialTheme.spacing.lg,
                    top = MaterialTheme.spacing.sm,
                    bottom = MaterialTheme.spacing.xxl,
                )
            val sections = Arrangement.spacedBy(MaterialTheme.spacing.lg)
            if (twoColumns) {
                Row(modifier = page, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xl)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = sections) {
                        GeneralFields(form, errors, focus, actions)
                        StoryFields(form, errors, focus, actions)
                    }
                    Column(modifier = Modifier.weight(LINES_WEIGHT), verticalArrangement = sections) {
                        LinesCard(LineKind.Ingredient, form.ingredients, errors, focus, actions)
                        LinesCard(LineKind.Step, form.steps, errors, focus, actions)
                    }
                }
            } else {
                Column(modifier = page, verticalArrangement = sections) {
                    GeneralFields(form, errors, focus, actions)
                    LinesCard(LineKind.Ingredient, form.ingredients, errors, focus, actions)
                    LinesCard(LineKind.Step, form.steps, errors, focus, actions)
                    StoryFields(form, errors, focus, actions)
                }
            }
        }
    }
}

@Composable
private fun GeneralFields(
    form: RecipeForm,
    errors: ImmutableMap<FormField, FieldError>,
    focus: FormField?,
    actions: RecipeFormActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
        val nameError = errors[FormField.Name]
        OutlinedTextField(
            value = form.name,
            onValueChange = actions::onNameChange,
            label = { Text(stringResource(R.string.edit_name_label)) },
            textStyle = MaterialTheme.typography.titleLarge,
            visualTransformation = rememberUncertainHighlight(),
            singleLine = true,
            isError = nameError != null,
            supportingText = nameError?.let { { Text(errorMessage(it, maxLength = RecipeValidator.MAX_NAME_LENGTH)) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(rememberFieldFocus(FormField.Name, focus, actions)),
        )
        CategoryPicker(selected = form.category, onSelect = actions::onCategorySelected)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val numberModifier = Modifier
                .weight(1f)
                .widthIn(min = NumberFieldMinWidth)
            NumberField(
                value = form.servings,
                onValueChange = actions::onServingsChange,
                label = R.string.edit_servings_label,
                error = errors[FormField.Servings],
                range = RecipeValidator.servingsRange,
                focusRequester = rememberFieldFocus(FormField.Servings, focus, actions),
                modifier = numberModifier,
            )
            NumberField(
                value = form.prepMinutes,
                onValueChange = actions::onPrepMinutesChange,
                label = R.string.edit_prep_label,
                error = errors[FormField.PrepMinutes],
                range = RecipeValidator.minutesRange,
                focusRequester = rememberFieldFocus(FormField.PrepMinutes, focus, actions),
                modifier = numberModifier,
                suffix = R.string.edit_minutes_suffix,
            )
            NumberField(
                value = form.cookMinutes,
                onValueChange = actions::onCookMinutesChange,
                label = R.string.edit_cook_label,
                error = errors[FormField.CookMinutes],
                range = RecipeValidator.minutesRange,
                focusRequester = rememberFieldFocus(FormField.CookMinutes, focus, actions),
                modifier = numberModifier,
                suffix = R.string.edit_minutes_suffix,
            )
        }
    }
}

@Composable
private fun CategoryPicker(selected: RecipeCategory, onSelect: (RecipeCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
        Text(stringResource(R.string.edit_category_label), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
            modifier = Modifier.selectableGroup(),
        ) {
            RecipeCategory.entries.forEach { category ->
                val isSelected = category == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(category) },
                    label = { Text(stringResource(category.labelRes)) },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    error: FieldError?,
    range: IntRange,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    @StringRes suffix: Int? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        suffix = suffix?.let { { Text(stringResource(it)) } },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(errorMessage(it, range = range)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier.focusRequester(focusRequester),
    )
}

@Composable
private fun StoryFields(
    form: RecipeForm,
    errors: ImmutableMap<FormField, FieldError>,
    focus: FormField?,
    actions: RecipeFormActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
        val originError = errors[FormField.Origin]
        OutlinedTextField(
            value = form.origin,
            onValueChange = actions::onOriginChange,
            label = { Text(stringResource(R.string.edit_origin_label)) },
            placeholder = { Text(stringResource(R.string.edit_origin_placeholder)) },
            visualTransformation = rememberUncertainHighlight(),
            singleLine = true,
            isError = originError != null,
            supportingText = originError?.let { { Text(errorMessage(it, maxLength = RecipeValidator.MAX_ORIGIN_LENGTH)) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(rememberFieldFocus(FormField.Origin, focus, actions)),
        )
        val notesError = errors[FormField.Notes]
        OutlinedTextField(
            value = form.notes,
            onValueChange = actions::onNotesChange,
            label = { Text(stringResource(R.string.edit_notes_label)) },
            visualTransformation = rememberUncertainHighlight(),
            minLines = 4,
            isError = notesError != null,
            supportingText = notesError?.let { { Text(errorMessage(it, maxLength = RecipeValidator.MAX_NOTES_LENGTH)) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(rememberFieldFocus(FormField.Notes, focus, actions)),
        )
    }
}

@Composable
private fun LinesCard(
    kind: LineKind,
    lines: ImmutableList<FormLine>,
    errors: ImmutableMap<FormField, FieldError>,
    focus: FormField?,
    actions: RecipeFormActions,
) {
    val ingredient = kind == LineKind.Ingredient
    IndexCard(
        title = stringResource(if (ingredient) R.string.detail_ingredients else R.string.detail_steps),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ReorderableColumn(
            items = lines,
            keyOf = FormLine::id,
            onMove = { from, to -> actions.onMoveLine(kind, from, to) },
            modifier = Modifier.padding(top = MaterialTheme.spacing.xs),
        ) { index, line, dragHandle, dragging ->
            LineRow(
                kind = kind,
                index = index,
                lastIndex = lines.lastIndex,
                line = line,
                error = errors[FormField.Line(line.id)],
                focusRequester = rememberFieldFocus(FormField.Line(line.id), focus, actions),
                actions = actions,
                dragHandle = dragHandle,
                dragging = dragging,
            )
        }
        TextButton(onClick = { actions.onAddLine(kind) }) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Spacer(Modifier.width(MaterialTheme.spacing.xs))
            Text(stringResource(if (ingredient) R.string.edit_add_ingredient else R.string.edit_add_step))
        }
    }
}

@Composable
private fun LineRow(
    kind: LineKind,
    index: Int,
    lastIndex: Int,
    line: FormLine,
    error: FieldError?,
    focusRequester: FocusRequester,
    actions: RecipeFormActions,
    dragging: Boolean,
    modifier: Modifier = Modifier,
    dragHandle: Modifier = Modifier,
) {
    val ingredient = kind == LineKind.Ingredient
    val shape = MaterialTheme.shapes.extraSmall
    val moveUp = stringResource(R.string.edit_move_up)
    val moveDown = stringResource(R.string.edit_move_down)
    val moves = buildList {
        if (index > 0) add(moveAction(moveUp) { actions.onMoveLine(kind, index, index - 1) })
        if (index < lastIndex) add(moveAction(moveDown) { actions.onMoveLine(kind, index, index + 1) })
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (dragging) {
                    Modifier
                        .shadow(DraggedElevation, shape)
                        .background(MaterialTheme.colorScheme.cardStock, shape)
                } else {
                    Modifier
                },
            ),
        verticalAlignment = if (ingredient) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (!ingredient) {
            Text(
                text = (index + 1).toString(),
                style = HandwrittenNumberTextStyle,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = MaterialTheme.spacing.xl)
                    .padding(top = MaterialTheme.spacing.xs),
            )
        }
        DragHandle(modifier = dragHandle)
        TextField(
            value = line.text,
            onValueChange = { actions.onLineChange(kind, line.id, it) },
            placeholder = {
                Text(stringResource(if (ingredient) R.string.edit_ingredient_placeholder else R.string.edit_step_placeholder))
            },
            visualTransformation = rememberUncertainHighlight(),
            singleLine = ingredient,
            minLines = if (ingredient) 1 else 2,
            isError = error != null,
            supportingText = error?.let {
                {
                    Text(
                        errorMessage(
                            it,
                            maxLength = if (ingredient) RecipeValidator.MAX_INGREDIENT_LENGTH else RecipeValidator.MAX_STEP_LENGTH,
                        ),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (ingredient) ImeAction.Next else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onNext = { actions.onLineDone(kind, line.id) }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
            ),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .semantics { customActions = moves },
        )
        IconButton(onClick = { actions.onRemoveLine(kind, line.id) }) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(
                    if (ingredient) R.string.edit_remove_ingredient else R.string.edit_remove_step,
                    index + 1,
                ),
            )
        }
    }
}

@Composable
private fun rememberUncertainHighlight(): VisualTransformation {
    val background = MaterialTheme.colorScheme.tertiaryContainer
    val foreground = MaterialTheme.colorScheme.onTertiaryContainer
    return remember(background, foreground) {
        UncertainWordsHighlight(SpanStyle(background = background, color = foreground))
    }
}

private class UncertainWordsHighlight(private val style: SpanStyle) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val ranges = TranscriptionParser.uncertainWords(text.text).toList()
        if (ranges.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val highlighted = buildAnnotatedString {
            append(text)
            ranges.forEach { addStyle(style, it.first, it.last + 1) }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean = other is UncertainWordsHighlight && other.style == style

    override fun hashCode(): Int = style.hashCode()
}

private fun moveAction(label: String, move: () -> Unit) = CustomAccessibilityAction(label) {
    move()
    true
}

@Composable
private fun DragHandle(modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(MaterialTheme.spacing.xxl)
            .clip(CircleShape)
            .hoverable(interactionSource)
            .indication(interactionSource, ripple())
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_drag_indicator),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberFieldFocus(field: FormField, focus: FormField?, actions: RecipeFormActions): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) {
        if (focus == field) {
            requester.requestFocus()
            actions.onFocusHandled()
        }
    }
    return requester
}

@Composable
private fun errorMessage(error: FieldError, maxLength: Int = 0, range: IntRange = IntRange.EMPTY): String = when (error) {
    FieldError.Required -> stringResource(R.string.edit_error_required)
    FieldError.TooLong -> stringResource(R.string.edit_error_too_long, maxLength)
    FieldError.OutOfRange -> stringResource(R.string.edit_error_range, range.first, range.last)
    FieldError.NotPositive -> stringResource(R.string.edit_error_quantity)
}

private val previewForm = RecipeForm(
    name = "Pastel de elote de la abuela Rosa",
    category = RecipeCategory.Dessert,
    servings = "8",
    prepMinutes = "20",
    cookMinutes = "50",
    origin = "la abuela Rosa",
    notes = "Queda más rico con elote tierno.",
    ingredients = persistentListOf(
        FormLine(1, "5 elotes desgranados"),
        FormLine(2, "1 lata de leche condensada"),
        FormLine(3, "0 tazas de aceite"),
    ),
    steps = persistentListOf(
        FormLine(4, "Licuar los elotes con la leche y el aceite."),
        FormLine(5, "Vaciar en un molde engrasado y hornear a 180 °C por 50 minutos."),
    ),
)

@RecetarioPreviews
@Composable
private fun EditRecipePreview() {
    RecetarioTheme {
        PaperSurface {
            EditRecipeContent(
                state = EditRecipeUiState(
                    isNew = false,
                    loading = false,
                    form = previewForm,
                    errors = persistentMapOf(FormField.Line(3) to FieldError.NotPositive),
                    hasChanges = true,
                ),
                actions = object : RecipeFormActions {},
                onSave = {},
                onClose = {},
            )
        }
    }
}

@RecetarioPreviews
@Composable
private fun NewRecipePreview() {
    RecetarioTheme {
        PaperSurface {
            EditRecipeContent(
                state = EditRecipeUiState(
                    isNew = true,
                    loading = false,
                    errors = persistentMapOf(FormField.Name to FieldError.Required),
                ),
                actions = object : RecipeFormActions {},
                onSave = {},
                onClose = {},
            )
        }
    }
}
