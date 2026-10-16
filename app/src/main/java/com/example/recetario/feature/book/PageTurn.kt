package com.example.recetario.feature.book

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recetario.feature.book.domain.BookPage
import com.example.recetario.feature.book.domain.BookPlan
import com.example.recetario.feature.book.domain.PageCurl
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val TURN_MS = 650
private const val TURN_THRESHOLD = 0.3f
private const val HALF_TURN = 0.5f
private const val STRIPS = 48
private const val CURL_RADIUS = 0.14f
private const val FRONT_SHADE = 0.28f
private const val BACK_SHADE = 0.18f
private const val CAST_SHADOW = 0.3f
private const val SHADOW_WIDTH = 0.08f
private const val LIFT_SCALE = 0.25f
private const val MIN_STRIP = 0.1f
private const val SEAM = 0.5f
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
    val front = rememberGraphicsLayer()
    val back = rememberGraphicsLayer()
    val paper = MaterialTheme.colorScheme.surfaceBright
    fun closed(spread: Int) = if (plan.spread(spread).left == null) 1f else 0f
    val closedness = if (target == null) closed(from) else closed(from) + (closed(target) - closed(from)) * progress
    Box(
        modifier = modifier
            .size(pageWidth * 2, pageHeight)
            .graphicsLayer { translationX = -pageWidth.toPx() / 2 * closedness },
    ) {
        val content = { spread: Int, side: PageSide ->
            if (side == PageSide.Left) plan.spread(spread).left else plan.spread(spread).right
        }
        val index = { spread: Int, side: PageSide -> if (side == PageSide.Left) spread * 2 - 1 else spread * 2 }
        val half = @Composable { spread: Int, side: PageSide ->
            content(spread, side)?.let { shown ->
                Box(Modifier.place(side, pageWidth, pageHeight).shadow(PageElevation)) { page(index(spread, side), shown, side) }
            }
        }
        val hidden = @Composable { spread: Int, side: PageSide, layer: GraphicsLayer ->
            content(spread, side)?.let { shown ->
                Box(Modifier.place(side, pageWidth, pageHeight).recordInto(layer)) { page(index(spread, side), shown, side) }
            }
        }
        if (target == null) {
            half(from, PageSide.Left)
            half(from, PageSide.Right)
        } else {
            val forward = target > from
            val leafSide = if (forward) PageSide.Right else PageSide.Left
            val backSide = if (forward) PageSide.Left else PageSide.Right
            half(if (forward) from else target, PageSide.Left)
            half(if (forward) target else from, PageSide.Right)
            hidden(from, leafSide, front)
            hidden(target, backSide, back)
            CurlingLeaf(
                front = front,
                back = back.takeIf { content(target, backSide) != null },
                paper = paper,
                toLeft = forward,
                spine = pageWidth,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                progress = progress,
            )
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
    val front = rememberGraphicsLayer()
    val paper = MaterialTheme.colorScheme.surfaceBright
    Box(modifier.size(pageWidth, pageHeight)) {
        val single = @Composable { index: Int, extra: Modifier ->
            plan.pages.getOrNull(index)?.let { content ->
                Box(Modifier.size(pageWidth, pageHeight).then(extra)) { page(index, content, PageSide.Single) }
            }
        }
        if (target == null) {
            single(from, Modifier.shadow(PageElevation))
        } else {
            val forward = target > from
            single(if (forward) target else from, Modifier.shadow(PageElevation))
            single(if (forward) from else target, Modifier.recordInto(front))
            CurlingLeaf(
                front = front,
                back = null,
                paper = paper,
                toLeft = true,
                spine = 0.dp,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                progress = if (forward) progress else 1f - progress,
            )
        }
    }
}

private fun Modifier.place(side: PageSide, pageWidth: Dp, pageHeight: Dp): Modifier =
    offset(x = if (side == PageSide.Left) 0.dp else pageWidth).size(pageWidth, pageHeight)

private fun Modifier.recordInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
}

@Composable
private fun CurlingLeaf(
    front: GraphicsLayer,
    back: GraphicsLayer?,
    paper: Color,
    toLeft: Boolean,
    spine: Dp,
    pageWidth: Dp,
    pageHeight: Dp,
    progress: Float,
) {
    Canvas(Modifier.size(pageWidth * 2, pageHeight)) {
        val width = pageWidth.toPx()
        val height = size.height
        val spineX = spine.toPx()
        val curl = PageCurl(width, progress, width * CURL_RADIUS)
        val direction = if (toLeft) 1f else -1f
        fun screen(x: Float) = spineX + direction * x
        val strips = (0 until STRIPS).map { i ->
            val u0 = width * i / STRIPS
            val u1 = width * (i + 1) / STRIPS
            Triple(u0 to u1, curl.at(u0), curl.at(u1))
        }
        val (fronts, backs) = strips.partition { (_, a, b) -> (a.angle + b.angle) / 2 < PI.toFloat() / 2 }
        fronts.forEach { (range, a, b) ->
            val (u0, u1) = range
            val source = if (toLeft) u0 to u1 else (width - u0) to (width - u1)
            strip(front, null, source, screen(a.x) to screen(b.x), height, (a.lift + b.lift) / 2 / width)
            shade(screen(a.x), screen(b.x), height, FRONT_SHADE * sin((a.angle + b.angle) / 2))
        }
        val edge = screen(curl.farthest)
        val shadowWidth = width * SHADOW_WIDTH
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = CAST_SHADOW * curl.shadow), Color.Transparent),
                startX = edge,
                endX = edge + direction * shadowWidth,
            ),
            topLeft = Offset(minOf(edge, edge + direction * shadowWidth), 0f),
            size = Size(shadowWidth, height),
        )
        backs.forEach { (range, a, b) ->
            val (u0, u1) = range
            val source = if (toLeft) (width - u0) to (width - u1) else u0 to u1
            strip(back, paper, source, screen(a.x) to screen(b.x), height, (a.lift + b.lift) / 2 / width)
            val bend = ((a.angle + b.angle) / 2 - PI.toFloat() / 2) / (PI.toFloat() / 2)
            shade(screen(a.x), screen(b.x), height, BACK_SHADE * (1f - bend.coerceIn(0f, 1f)))
        }
    }
}

private fun DrawScope.strip(
    layer: GraphicsLayer?,
    paper: Color?,
    source: Pair<Float, Float>,
    target: Pair<Float, Float>,
    height: Float,
    lift: Float,
) {
    val (s0, s1) = source
    val (x0, x1) = target
    if (abs(x1 - x0) < MIN_STRIP) return
    val left = minOf(x0, x1)
    val right = maxOf(x0, x1)
    val scale = (x1 - x0) / (s1 - s0)
    val stretch = 1f + LIFT_SCALE * lift
    clipRect(left - SEAM, 0f, right + SEAM, height) {
        if (layer == null) {
            drawRect(paper ?: Color.White, topLeft = Offset(left, 0f), size = Size(right - left, height))
        } else {
            translate(left = x0 - scale * s0) {
                scale(scaleX = scale, scaleY = stretch, pivot = Offset(0f, height / 2)) { drawLayer(layer) }
            }
        }
    }
}

private fun DrawScope.shade(x0: Float, x1: Float, height: Float, alpha: Float) {
    if (alpha <= 0f) return
    drawRect(Color.Black.copy(alpha = alpha), topLeft = Offset(minOf(x0, x1), 0f), size = Size(abs(x1 - x0), height))
}
