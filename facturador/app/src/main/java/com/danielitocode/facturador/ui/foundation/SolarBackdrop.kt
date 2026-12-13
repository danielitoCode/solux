package com.danielitocode.facturador.ui.foundation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.danielitocode.facturador.ui.theme.SoluxTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds



/** Resplandor solar (amarillo) arriba y destello de hoja (verde) abajo; "respira" lentamente. */
@Composable
fun SoluxBackdrop(modifier: Modifier = Modifier) {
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

    Canvas(modifier.fillMaxSize()) {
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


/** Botón píldora con degradado de marca y rebote al pulsar. */
@Composable
fun SoluxPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "pill-press",
    )
    val background: Brush = if (enabled) {
        SoluxTheme.extra.brandGradient
    } else {
        SolidColor(scheme.onSurface.copy(alpha = 0.12f))
    }
    val contentColor = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f)

    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = CircleShape,
                ambientColor = scheme.primary,
                spotColor = scheme.primary,
            )
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
            )
        }
    }
}

/**
 * Entrada escalonada: fade + subida con overshoot (spring), retrasada por índice.
 *
 * @param enabled false para que el elemento aparezca ya en su sitio (p. ej. ítems de una
 *  lista que entran al hacer scroll, donde repetir la entrada molesta).
 */
@Composable
fun SoluxStaggered(
    index: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(!enabled) }
    LaunchedEffect(Unit) {
        if (!shown) {
            delay((80L + index * 70L).milliseconds)
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "stagger$index",
    )
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.coerceIn(0f, 1f)
            translationY = (1f - progress) * 40.dp.toPx()
        },
    ) {
        content()
    }
}