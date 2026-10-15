package com.example.recetario.feature.detail

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Size
import com.example.recetario.R
import com.example.recetario.ui.theme.spacing
import java.io.File
import kotlinx.collections.immutable.ImmutableList

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val FULL_RESOLUTION_ZOOM = 1.5f

@Composable
fun ScanViewer(pages: ImmutableList<File>, initialPage: Int, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Box {
                ScanPager(pages = pages, initialPage = initialPage, modifier = Modifier.fillMaxSize())
                FilledTonalIconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .safeDrawingPadding()
                        .padding(MaterialTheme.spacing.xs),
                ) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close))
                }
            }
        }
    }
}

@Composable
fun ScanPager(pages: ImmutableList<File>, modifier: Modifier = Modifier, initialPage: Int = 0) {
    val pagerState = rememberPagerState(initialPage = initialPage.coerceIn(pages.indices)) { pages.size }
    var zoomed by remember { mutableStateOf(false) }
    Box(modifier = modifier.clipToBounds()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !zoomed,
            key = { pages[it].name },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            ZoomableScanPage(
                file = pages[page],
                description = stringResource(R.string.detail_scan_page, page + 1, pages.size),
                onZoomChange = { if (page == pagerState.currentPage) zoomed = it },
            )
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(MaterialTheme.spacing.md),
        ) {
            Text(
                text = stringResource(R.string.detail_scan_page, pagerState.currentPage + 1, pages.size),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.xs),
            )
        }
    }
}

@Composable
private fun ZoomableScanPage(file: File, description: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(MIN_ZOOM) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var reducedKey by remember(file) { mutableStateOf<MemoryCache.Key?>(null) }

    fun update(newScale: Float, newOffset: Offset) {
        val maxX = size.width * (newScale - 1f) / 2f
        val maxY = size.height * (newScale - 1f) / 2f
        scale = newScale
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
        onZoomChange(newScale > MIN_ZOOM)
    }

    val transformState = rememberTransformableState { centroid, zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val fromCenter = centroid - Offset(size.width / 2f, size.height / 2f)
        update(newScale, fromCenter + panChange - (fromCenter - offset) * (newScale / scale))
    }
    val fullResolution = scale > FULL_RESOLUTION_ZOOM
    val context = LocalPlatformContext.current
    val request = remember(file, fullResolution) {
        ImageRequest.Builder(context)
            .data(file)
            .apply { if (fullResolution) size(Size.ORIGINAL).placeholderMemoryCacheKey(reducedKey) }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = description,
        contentScale = ContentScale.Fit,
        onSuccess = { if (!fullResolution) reducedKey = it.result.memoryCacheKey },
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(file) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > MIN_ZOOM) {
                            update(MIN_ZOOM, Offset.Zero)
                        } else {
                            val fromCenter = tap - Offset(size.width / 2f, size.height / 2f)
                            update(DOUBLE_TAP_ZOOM, fromCenter * (MIN_ZOOM - DOUBLE_TAP_ZOOM))
                        }
                    },
                )
            }
            .transformable(state = transformState, canPan = { scale > MIN_ZOOM })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
}
