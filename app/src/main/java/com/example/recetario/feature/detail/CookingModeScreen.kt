package com.example.recetario.feature.detail

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recetario.R
import com.example.recetario.core.ui.EmptyState
import com.example.recetario.core.ui.IndexCard
import com.example.recetario.core.ui.PaperSurface
import com.example.recetario.core.ui.RecetarioPreviews
import com.example.recetario.core.ui.RuledLine
import com.example.recetario.core.ui.SHORT_ANIMATION_MS
import com.example.recetario.feature.list.CenteredMessage
import com.example.recetario.ui.theme.CookingIngredientTextStyle
import com.example.recetario.ui.theme.CookingStepLargeTextStyle
import com.example.recetario.ui.theme.CookingStepTextStyle
import com.example.recetario.ui.theme.HandwrittenLargeNumberTextStyle
import com.example.recetario.ui.theme.RecetarioTheme
import com.example.recetario.ui.theme.spacing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch

private const val INGREDIENTS_WEIGHT = 0.4f
private val SideBySideMinWidth = 720.dp
private val CookingButtonMinHeight = 72.dp

@Composable
fun CookingModeScreen(recipeId: Long, servings: Int?, onClose: () -> Unit) {
    val viewModel = hiltViewModel<CookingModeViewModel, CookingModeViewModel.Factory>(
        creationCallback = { factory -> factory.create(recipeId, servings) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CookingModeContent(state = state, onClose = onClose)
}

@Composable
fun CookingModeContent(state: CookingUiState, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier.keepScreenOn(), containerColor = Color.Transparent) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Row(
                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cooking_close))
                }
                if (state is CookingUiState.Content) {
                    Text(
                        text = state.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            when (state) {
                CookingUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                CookingUiState.NotFound -> CenteredMessage {
                    EmptyState(R.drawable.illustration_other, stringResource(R.string.detail_not_found))
                }
                is CookingUiState.Content -> if (state.steps.isEmpty()) {
                    CenteredMessage {
                        EmptyState(R.drawable.illustration_dinner, stringResource(R.string.cooking_no_steps))
                    }
                } else {
                    CookingSteps(steps = state.steps, onFinish = onClose)
                }
            }
        }
    }
}

@Composable
private fun CookingSteps(steps: List<CookingStep>, onFinish: () -> Unit) {
    val pagerState = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val current = pagerState.currentPage
    val last = current == steps.lastIndex
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
        ) {
            Text(
                text = stringResource(R.string.cooking_step_counter, current + 1, steps.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            LinearProgressIndicator(
                progress = { (current + 1f) / steps.size },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            CookingStepPage(step = steps[page], number = page + 1)
        }
        Row(
            modifier = Modifier.padding(MaterialTheme.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
        ) {
            FilledTonalButton(
                onClick = { scope.launch { pagerState.animateScrollToPage(current - 1, animationSpec = tween(SHORT_ANIMATION_MS)) } },
                enabled = current > 0,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = CookingButtonMinHeight),
            ) {
                Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = null)
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Text(stringResource(R.string.cooking_previous), style = MaterialTheme.typography.titleMedium)
            }
            Button(
                onClick = {
                    if (last) {
                        onFinish()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(current + 1, animationSpec = tween(SHORT_ANIMATION_MS)) }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = CookingButtonMinHeight),
            ) {
                Text(
                    text = stringResource(if (last) R.string.cooking_finish else R.string.cooking_next),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.width(MaterialTheme.spacing.xs))
                Icon(painterResource(if (last) R.drawable.ic_check else R.drawable.ic_chevron_right), contentDescription = null)
            }
        }
    }
}

@Composable
private fun CookingStepPage(step: CookingStep, number: Int) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= SideBySideMinWidth) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MaterialTheme.spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepText(step.text, number, Modifier.weight(1f))
                if (step.ingredients.isNotEmpty()) {
                    StepIngredients(step.ingredients, Modifier.weight(INGREDIENTS_WEIGHT))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(MaterialTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg, Alignment.CenterVertically),
            ) {
                StepNumber(number)
                Text(step.text, style = CookingStepTextStyle)
                if (step.ingredients.isNotEmpty()) StepIngredients(step.ingredients)
            }
        }
    }
}

@Composable
private fun StepNumber(number: Int) {
    Text(
        text = number.toString(),
        style = HandwrittenLargeNumberTextStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clearAndSetSemantics {},
    )
}

@Composable
private fun StepText(text: String, number: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm, Alignment.CenterVertically),
        ) {
            StepNumber(number)
            Text(text, style = CookingStepLargeTextStyle)
        }
    }
}

@Composable
private fun StepIngredients(ingredients: List<String>, modifier: Modifier = Modifier) {
    IndexCard(title = stringResource(R.string.cooking_ingredients), modifier = modifier) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            ingredients.forEach { ingredient ->
                Text(
                    text = ingredient,
                    style = CookingIngredientTextStyle,
                    modifier = Modifier.padding(vertical = MaterialTheme.spacing.xs),
                )
                RuledLine()
            }
        }
    }
}

@RecetarioPreviews
@Composable
private fun CookingModePreview() {
    RecetarioTheme {
        PaperSurface {
            CookingModeContent(
                state = CookingUiState.Content(
                    name = "Pastel de elote de la abuela Rosa",
                    steps = persistentListOf(
                        CookingStep(
                            "Licuar los elotes con la leche y el aceite hasta que quede una mezcla tersa.",
                            persistentListOf("5 elotes desgranados", "1 lata de leche condensada", "1/2 taza de aceite"),
                        ),
                        CookingStep("Hornear a 180 °C por 50 minutos.", persistentListOf()),
                    ),
                ),
                onClose = {},
            )
        }
    }
}
