package com.danielitocode.facturador.ui.foundation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.danielitocode.facturador.ui.theme.SoluxTheme

@Composable
fun SoluxTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (focused) 1.015f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "field-scale",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isError -> scheme.error
            focused -> scheme.primary
            else -> scheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "field-icon",
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        label = { Text(label) },
        leadingIcon = if (leadingIcon != null) {
            { Icon(leadingIcon, contentDescription = null, tint = iconTint) }
        } else {
            null
        },
        trailingIcon = trailingIcon,
        supportingText = if (supportingText != null) {
            { Text(supportingText) }
        } else {
            null
        },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        enabled = enabled,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outlineVariant,
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface,
            disabledContainerColor = scheme.surface.copy(alpha = 0.6f),
            focusedLabelColor = scheme.primary,
            cursorColor = scheme.primary,
        ),
    )
}

/* ───────────────────────── Botón principal ───────────────────────── */

enum class SoluxTone { Brand, Danger }

/**
 * Botón píldora: press con rebote y morph píldora → círculo mientras [isLoading].
 * [SoluxTone.Danger] usa el color de error (cancelaciones, acciones destructivas).
 */
@Composable
fun SoluxSubmitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    tone: SoluxTone = SoluxTone.Brand,
    leadingIcon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "press",
    )

    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val fullWidth = maxWidth
        val width by animateDpAsState(
            targetValue = if (isLoading) 56.dp else fullWidth,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
            label = "morph",
        )
        val active = enabled || isLoading
        val activeContent = if (tone == SoluxTone.Danger) scheme.onError else scheme.onPrimary
        val glow = if (tone == SoluxTone.Danger) scheme.error else scheme.primary
        val background: Brush = when {
            !active -> SolidColor(scheme.onSurface.copy(alpha = 0.12f))
            tone == SoluxTone.Danger -> SolidColor(scheme.error)
            else -> SoluxTheme.extra.brandGradient
        }
        val contentColor by animateColorAsState(
            targetValue = if (active) activeContent else scheme.onSurface.copy(alpha = 0.38f),
            label = "content-color",
        )

        Box(
            modifier = Modifier
                .width(width)
                .height(56.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = if (active) 10.dp else 0.dp,
                    shape = CircleShape,
                    ambientColor = glow,
                    spotColor = glow,
                )
                .clip(CircleShape)
                .background(background)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled && !isLoading,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = isLoading,
                transitionSpec = {
                    (fadeIn(tween(160, delayMillis = 60)) + scaleIn(initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(100)) + scaleOut(targetScale = 0.7f))
                },
                label = "button-content",
            ) { loading ->
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = activeContent,
                    )
                } else {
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
        }
    }
}

/* ───────────────────────── Tarjeta de panel ───────────────────────── */

/**
 * Contenedor de sección con cabecera (icono, título, subtítulo, acción) y contenido que
 * anima su tamaño con spring cuando cambia.
 */
@Composable
fun SoluxPanelCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    badgeContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    badgeContent: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(badgeContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                action?.invoke()
            }
            content()
        }
    }
}

/* ───────────────────────── Mensajes ───────────────────────── */

/** Banners animados de error y éxito (expanden con spring, no dejan hueco cuando no hay mensaje). */
@Composable
fun SoluxMessageBanner(
    error: String?,
    success: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Banner(
            message = error,
            container = scheme.errorContainer,
            content = scheme.onErrorContainer,
            icon = Icons.Filled.ErrorOutline,
        )
        Banner(
            message = success,
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            icon = Icons.Filled.CheckCircle,
        )
    }
}

@Composable
private fun Banner(
    message: String?,
    container: Color,
    content: Color,
    icon: ImageVector,
) {
    // Recordamos el último texto para que no desaparezca antes de terminar la animación de salida.
    var last by remember { mutableStateOf("") }
    if (message != null) last = message

    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically(
            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        ) + fadeIn(),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
    ) {
        Row(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(container)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Text(
                text = last,
                style = MaterialTheme.typography.bodyMedium,
                color = content,
            )
        }
    }
}

/* ───────────────────────── Chips ───────────────────────── */

/** Chip de selección con check animado y colores de marca configurables. */
@Composable
fun SoluxChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selectedContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContent: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.animateContentSize(
            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        ),
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = selectedContainer,
            selectedLabelColor = selectedContent,
            selectedLeadingIconColor = selectedContent,
        ),
    )
}

/* ───────────────────────── Iconos y acciones ───────────────────────── */

/** Icono grande que entra con pop elástico y luego "flota" suavemente. */
@Composable
fun SoluxHeroIcon(
    icon: ImageVector,
    container: Color,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
    }
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bob-y",
    )

    Box(
        modifier = modifier
            .size(96.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                translationY = bob.dp.toPx()
            }
            .background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(44.dp),
        )
    }
}

/** Botón de refresco: gira mientras [spinning] y se asienta con rebote al terminar. */
@Composable
fun SoluxSpinningRefresh(
    spinning: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Actualizar",
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            while (true) {
                rotation.animateTo(rotation.value + 360f, tween(900, easing = LinearEasing))
            }
        } else {
            val settle = kotlin.math.ceil(rotation.value / 360f) * 360f
            rotation.animateTo(
                targetValue = settle,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
            )
            rotation.snapTo(0f)
        }
    }

    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = contentDescription,
            modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
        )
    }
}

/* ───────────────────────── Skeletons ───────────────────────── */

@Composable
fun rememberSoluxShimmer(): Brush {
    val scheme = MaterialTheme.colorScheme
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -400f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "shimmer-x",
    )
    return Brush.linearGradient(
        colors = listOf(scheme.surfaceContainerHigh, scheme.surface, scheme.surfaceContainerHigh),
        start = Offset(x, 0f),
        end = Offset(x + 400f, 200f),
    )
}

@Composable
fun SoluxSkeletonBar(
    brush: Brush,
    modifier: Modifier = Modifier,
    radius: Dp = 8.dp,
) {
    Box(modifier.background(brush, RoundedCornerShape(radius)))
}

/** Esqueleto genérico para el interior de un panel mientras carga. */
@Composable
fun SoluxPanelSkeleton(lines: Int = 3) {
    val shimmer = rememberSoluxShimmer()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(lines) { index ->
            SoluxSkeletonBar(
                brush = shimmer,
                modifier = Modifier
                    .fillMaxWidth(if (index == lines - 1) 0.5f else 1f)
                    .height(44.dp),
                radius = 14.dp,
            )
        }
    }
}