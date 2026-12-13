package com.danielitocode.facturador.ui.foundation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.danielitocode.facturador.ui.theme.SoluxTheme

/**
 * Fondo de marca compartido (login + app):
 * resplandor solar superior + acento hoja inferior, con respiración sutil.
 * Se adapta a light/dark vía alpha y SoluxTheme.extra.
 */
@Composable
fun SolarBackdrop(modifier: Modifier = Modifier) {
    val extra = SoluxTheme.extra
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val breathe by rememberInfiniteTransition(label = "backdrop").animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(4600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val sunRadius = size.width * 0.95f * breathe
        val sunCenter = Offset(size.width * 0.5f, -size.height * 0.04f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    extra.sun.copy(alpha = if (dark) 0.14f else 0.30f),
                    Color.Transparent,
                ),
                center = sunCenter,
                radius = sunRadius,
            ),
            radius = sunRadius,
            center = sunCenter,
        )

        val leafRadius = size.width * 0.8f * (2f - breathe)
        val leafCenter = Offset(size.width, size.height)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    extra.leaf.copy(alpha = if (dark) 0.12f else 0.18f),
                    Color.Transparent,
                ),
                center = leafCenter,
                radius = leafRadius,
            ),
            radius = leafRadius,
            center = leafCenter,
        )
    }
}
