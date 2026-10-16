package com.example.recetario.core.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.recetario.R
import com.example.recetario.ui.theme.spacing
import kotlin.random.Random

private const val GRAIN_SIZE = 192
private const val GRAIN_SEED = 20261012L
private const val GRAIN_MAX_ALPHA = 16
private const val FIBER_ALPHA = 32
private const val FIBER_CHANCE = 0.015f
private const val LIGHT_SPECK = 0x5A4632
private const val DARK_SPECK = 0xFFF3E0
private const val DARK_LUMINANCE = 0.5f

private val DarkPaper = Color(0xFF241C14)

private val RedRuleThickness = 2.dp
private val RuledLineThickness = 1.dp
private val CardStockElevation = 2.dp
private val OrnamentWidth = 160.dp
private val OrnamentHeight = 20.dp

private val lightGrain: ImageBitmap by lazy { paperGrain(LIGHT_SPECK) }
private val darkGrain: ImageBitmap by lazy { paperGrain(DARK_SPECK) }

private fun paperGrain(speck: Int): ImageBitmap {
    val random = Random(GRAIN_SEED)
    val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE) {
        val alpha = if (random.nextFloat() < FIBER_CHANCE) FIBER_ALPHA else random.nextInt(GRAIN_MAX_ALPHA)
        (alpha shl 24) or speck
    }
    return Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
}

val ColorScheme.isDark: Boolean
    get() = background.luminance() < DARK_LUMINANCE

val ColorScheme.cardStock: Color
    get() = if (isDark) surfaceContainerHighest else surfaceContainerLowest

private val ColorScheme.paper: Color
    get() = if (isDark) DarkPaper else background

@Composable
fun PaperSurface(modifier: Modifier = Modifier, color: Color? = null, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val paper = color ?: colors.paper
    val dark = colors.isDark
    val grain = remember(dark) {
        ShaderBrush(ImageShader(if (dark) darkGrain else lightGrain, TileMode.Repeated, TileMode.Repeated))
    }
    Box(
        modifier = modifier.drawBehind {
            drawRect(paper)
            drawRect(grain)
        },
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            content()
        }
    }
}

@Composable
fun RedRule(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = RedRuleThickness, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun RuledLine(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = RuledLineThickness, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun Ornament(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(
        painter = painterResource(R.drawable.ornament_divider),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(OrnamentWidth, OrnamentHeight),
    )
}

@Composable
fun IndexCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.cardStock,
        shadowElevation = CardStockElevation,
    ) {
        Column(modifier = Modifier.padding(MaterialTheme.spacing.md)) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                RedRule(modifier = Modifier.padding(top = MaterialTheme.spacing.xs))
            }
            content()
        }
    }
}

@Composable
fun PhotoPrint(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.cardStock,
        shadowElevation = CardStockElevation,
    ) {
        Box(modifier = Modifier.padding(MaterialTheme.spacing.xs)) {
            content()
        }
    }
}
