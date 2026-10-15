package com.example.recetario.feature.book

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recetario.feature.book.domain.BookPage
import com.example.recetario.feature.book.domain.BookPlan
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val TURN_MS = 650
private const val TURN_THRESHOLD = 0.3f
private const val HALF_TURN = 0.5f
private const val FLAT = 180f
private const val EDGE_ON = 90f
private const val CAMERA_DISTANCE = 18f
private const val LEAF_SHADE = 0.3f
private val PageElevation = 6.dp

@Stable
class PageTurnState(initialSpread: Int) {

    var spread by mutableIntStateOf(initialSpread)
        private set
    var target by mutableStateOf<Int?>(null)
        private set
    val progress = Animatable(0f)
    private var dragging = false
    private var dragged = 0f

    val busy: Boolean
        get() = target != null

    fun settle(count: Int) {
        if (target == null && spread >= count) spread = (count - 1).coerceAtLeast(0)
    }

    suspend fun turnTo(index: Int, count: Int) {
        if (target != null || index == spread || index !in 0 until count) return
        target = index
        progress.snapTo(0f)
        finish()
    }

    suspend fun dragBy(delta: Float, width: Float, count: Int) {
        if (target != null && !dragging) return
        dragged += delta
        if (target == null) {
            val next = when {
                dragged < 0 && spread < count - 1 -> spread + 1
                dragged > 0 && spread > 0 -> spread - 1
                else -> return
            }
            dragging = true
            target = next
        }
        val forward = (target ?: return) > spread
        val distance = if (forward) -dragged else dragged
        progress.snapTo((distance / width).coerceIn(0f, 1f))
    }

    suspend fun release() {
        dragged = 0f
        if (!dragging) return
        dragging = false
        if (progress.value > TURN_THRESHOLD) {
            finish()
        } else {
            progress.animateTo(0f, tween(TURN_MS / 2))
            target = null
        }
    }

    private suspend fun finish() {
        progress.animateTo(1f, tween((TURN_MS * (1f - progress.value)).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
        spread = target ?: spread
        target = null
        progress.snapTo(0f)
    }

    companion object {
        val Saver: Saver<PageTurnState, Int> = Saver(save = { it.target ?: it.spread }, restore = { PageTurnState(it) })
    }
}

@Composable
fun rememberPageTurnState(): PageTurnState = rememberSaveable(saver = PageTurnState.Saver) { PageTurnState(0) }

@Composable
fun FlippingBook(
    plan: BookPlan,
    state: PageTurnState,
    pageWidth: Dp,
    pageHeight: Dp,
    page: @Composable (index: Int, page: BookPage, side: PageSide) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val count = plan.spreadCount
    val gestures = Modifier.pointerInput(state, count, plan.twoUp) {
        val width = if (plan.twoUp) size.width * HALF_TURN else size.width.toFloat()
        detectHorizontalDragGestures(
            onDragEnd = { scope.launch { state.release() } },
            onDragCancel = { scope.launch { state.release() } },
        ) { change, amount ->
            change.consume()
            scope.launch { state.dragBy(amount, width, count) }
        }
    }
    if (plan.twoUp) {
        TwoPages(plan, state, pageWidth, pageHeight, page, modifier.then(gestures))
    } else {
        OnePage(plan, state, pageWidth, pageHeight, page, modifier.then(gestures))
    }
}

@Composable
private fun TwoPages(
    plan: BookPlan,
    state: PageTurnState,
    pageWidth: Dp,
    pageHeight: Dp,
    page: @Composable (index: Int, page: BookPage, side: PageSide) -> Unit,
    modifier: Modifier,
) {
    val from = state.spread
    val target = state.target
    val progress = state.progress.value
    fun closed(spread: Int) = if (plan.spread(spread).left == null) 1f else 0f
    val closedness = if (target == null) closed(from) else closed(from) + (closed(target) - closed(from)) * progress
    Box(
        modifier = modifier
            .size(pageWidth * 2, pageHeight)
            .graphicsLayer { translationX = -pageWidth.toPx() / 2 * closedness },
    ) {
        val half = @Composable { spread: Int, side: PageSide ->
            val index = if (side == PageSide.Left) spread * 2 - 1 else spread * 2
            val content = if (side == PageSide.Left) plan.spread(spread).left else plan.spread(spread).right
            if (content != null) {
                Box(Modifier.half(side, pageWidth, pageHeight)) { page(index, content, side) }
            }
        }
        val leaf = @Composable { spread: Int, side: PageSide, rotation: Float, shade: Float ->
            val index = if (side == PageSide.Left) spread * 2 - 1 else spread * 2
            val content = if (side == PageSide.Left) plan.spread(spread).left else plan.spread(spread).right
            if (content != null) {
                Box(Modifier.half(side, pageWidth, pageHeight).leaf(side, rotation, shade)) { page(index, content, side) }
            }
        }
        if (target == null) {
            half(from, PageSide.Left)
            half(from, PageSide.Right)
        } else {
            val shade = LEAF_SHADE * sin(PI * progress).toFloat()
            if (target > from) {
                half(from, PageSide.Left)
                half(target, PageSide.Right)
                if (progress < HALF_TURN) {
                    leaf(from, PageSide.Right, -FLAT * progress, shade)
                } else {
                    leaf(target, PageSide.Left, FLAT * (1f - progress), shade)
                }
            } else {
                half(target, PageSide.Left)
                half(from, PageSide.Right)
                if (progress < HALF_TURN) {
                    leaf(from, PageSide.Left, FLAT * progress, shade)
                } else {
                    leaf(target, PageSide.Right, -FLAT * (1f - progress), shade)
                }
            }
        }
    }
}

@Composable
private fun OnePage(
    plan: BookPlan,
    state: PageTurnState,
    pageWidth: Dp,
    pageHeight: Dp,
    page: @Composable (index: Int, page: BookPage, side: PageSide) -> Unit,
    modifier: Modifier,
) {
    val from = state.spread
    val target = state.target
    val progress = state.progress.value
    Box(modifier.size(pageWidth, pageHeight)) {
        val single = @Composable { index: Int, extra: Modifier ->
            plan.pages.getOrNull(index)?.let { content ->
                Box(Modifier.size(pageWidth, pageHeight).shadow(PageElevation).then(extra)) {
                    page(index, content, PageSide.Single)
                }
            }
        }
        if (target == null) {
            single(from, Modifier)
        } else {
            val shade = LEAF_SHADE * progress
            if (target > from) {
                single(target, Modifier)
                single(from, Modifier.leaf(PageSide.Right, -EDGE_ON * progress, shade))
            } else {
                single(from, Modifier)
                single(target, Modifier.leaf(PageSide.Right, -EDGE_ON * (1f - progress), LEAF_SHADE * (1f - progress)))
            }
        }
    }
}

private fun Modifier.half(side: PageSide, pageWidth: Dp, pageHeight: Dp): Modifier =
    offset(x = if (side == PageSide.Left) 0.dp else pageWidth)
        .size(pageWidth, pageHeight)
        .shadow(PageElevation)

private fun Modifier.leaf(side: PageSide, rotation: Float, shade: Float): Modifier = this
    .graphicsLayer {
        rotationY = rotation
        transformOrigin = TransformOrigin(if (side == PageSide.Left) 1f else 0f, HALF_TURN)
        cameraDistance = CAMERA_DISTANCE * density
    }
    .drawWithContent {
        drawContent()
        if (abs(shade) > 0f) drawRect(Color.Black.copy(alpha = shade))
    }
