package com.danielitocode.facturador.features.auth.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.auth.ui.model.LoginUiState
import com.danielitocode.facturador.features.auth.ui.viewmodel.AuthViewModel
import com.danielitocode.facturador.ui.theme.FacturadorTheme
import org.koin.androidx.compose.koinViewModel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.LocalIndication
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.LottieAnimation
import com.danielitocode.facturador.R
import com.danielitocode.facturador.ui.theme.SoluxTheme
import kotlinx.coroutines.delay


@Composable
fun LoginRoute(
    viewModel: AuthViewModel = koinViewModel(),
    onAuthenticated: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.isAuthenticated) {
        onAuthenticated()
    }

    LoginScreen(
        state = state,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
        onSubmit = viewModel::submitLogin
    )
}


/**
 * Login de SOLUX Operativa.
 *
 * Motion:
 *  - Logo Lottie (misma animación del splash, continuidad splash → login).
 *  - Entrada escalonada con springs (opacity + translationY con overshoot).
 *  - Campos: escala + color de icono por foco (spring).
 *  - Error: sacudida física (spring subamortiguado con velocidad inicial) + háptico.
 *  - Botón: press-scale con rebote y morph pill → círculo al cargar.
 *  - Fondo: resplandor "solar" que respira.
 *
 * @param animateLogo false si ya venías del splash y no quieres repetir la animación.
 */
@Composable
fun LoginScreen(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    animateLogo: Boolean = true,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            SolarBackdrop()

            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                val minHeight = maxHeight
                Column(
                    Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minHeight)
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BrandHeader(animateLogo = animateLogo)

                        Spacer(Modifier.height(4.dp))

                        AnimatedContent(
                            targetState = state.isCheckingSession,
                            transitionSpec = {
                                (fadeIn(spring(stiffness = Spring.StiffnessLow)) +
                                        scaleIn(
                                            initialScale = 0.94f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessLow,
                                            ),
                                        )) togetherWith fadeOut(tween(120))
                            },
                            label = "session-vs-form",
                        ) { checking ->
                            if (checking) {
                                SessionChecking()
                            } else {
                                LoginForm(
                                    state = state,
                                    onEmailChange = onEmailChange,
                                    onPasswordChange = onPasswordChange,
                                    onTogglePasswordVisibility = onTogglePasswordVisibility,
                                    onSubmit = onSubmit,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ───────────────────────── Header ───────────────────────── */

@Composable
private fun BrandHeader(animateLogo: Boolean) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(
        if(dark) R.raw.solux_splash_dark else R.raw.solux_splash_light
    ))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = 1,
        isPlaying = animateLogo,
        speed = 1.4f,
    )

    // El canvas del Lottie es cuadrado; recortamos el aire vertical sobrante.
    Box(
        modifier = Modifier.size(width = 260.dp, height = 190.dp),
        contentAlignment = Alignment.Center,
    ) {
        LottieAnimation(
            composition = composition,
            progress = { if (animateLogo) progress else 1f },
            modifier = Modifier.requiredSize(260.dp),
        )
    }
}

/* ───────────────────────── Verificando sesión ───────────────────────── */

@Composable
private fun SessionChecking() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BouncingDots()
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Verificando sesión…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Tres puntos con los colores de marca (verde, sol, lima) que rebotan en cascada. */
@Composable
private fun BouncingDots() {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        SoluxTheme.extra.sun,
        SoluxTheme.extra.leaf,
    )
    val transition = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEachIndexed { index, color ->
            val lift by transition.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 1100
                        0f at 0 using FastOutSlowInEasing
                        -14f at 250 using FastOutSlowInEasing
                        0f at 500
                        0f at 1100
                    },
                    initialStartOffset = StartOffset(index * 140),
                ),
                label = "dot$index",
            )
            Box(
                Modifier
                    .size(12.dp)
                    .graphicsLayer { translationY = lift.dp.toPx() }
                    .background(color, CircleShape),
            )
        }
    }
}

/* ───────────────────────── Formulario ───────────────────────── */

@Composable
private fun LoginForm(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val error = state.errorMessage

    // Sacudida física: un spring subamortiguado lanzado con velocidad inicial.
    val shake = remember { Animatable(0f) }
    LaunchedEffect(error, state.isLoading) {
        if (error != null && !state.isLoading) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.18f, stiffness = Spring.StiffnessMedium),
                initialVelocity = 3600f,
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Staggered(index = 0) {
            Text(
                text = "OPERATIVA",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 6.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Staggered(index = 1) {
            Text(
                text = "Acceso del equipo. Sin registro público.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(28.dp))

        Staggered(index = 2, modifier = Modifier.widthIn(max = 440.dp)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = shake.value },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                shadowElevation = 6.dp,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Staggered(index = 3) {
                        SoluxField(
                            value = state.email,
                            onValueChange = onEmailChange,
                            label = "Email",
                            leadingIcon = Icons.Filled.Email,
                            enabled = !state.isLoading,
                            isError = error != null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Staggered(index = 4) {
                        SoluxField(
                            value = state.password,
                            onValueChange = onPasswordChange,
                            label = "Contraseña",
                            leadingIcon = Icons.Filled.Lock,
                            enabled = !state.isLoading,
                            isError = error != null,
                            visualTransformation = if (state.isPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = onTogglePasswordVisibility) {
                                    AnimatedContent(
                                        targetState = state.isPasswordVisible,
                                        transitionSpec = {
                                            (scaleIn(
                                                spring(
                                                    Spring.DampingRatioMediumBouncy,
                                                    Spring.StiffnessMedium,
                                                ),
                                            ) + fadeIn()) togetherWith (scaleOut() + fadeOut())
                                        },
                                        label = "eye",
                                    ) { visible ->
                                        Icon(
                                            imageVector = if (visible) {
                                                Icons.Filled.VisibilityOff
                                            } else {
                                                Icons.Filled.Visibility
                                            },
                                            contentDescription = if (visible) {
                                                "Ocultar contraseña"
                                            } else {
                                                "Mostrar contraseña"
                                            },
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (state.canSubmit) onSubmit() },
                            ),
                        )
                    }

                    ErrorBanner(message = error)

                    Spacer(Modifier.height(22.dp))

                    Staggered(index = 5) {
                        SubmitButton(
                            enabled = state.canSubmit,
                            isLoading = state.isLoading,
                            onClick = onSubmit,
                        )
                    }
                }
            }
        }
    }
}

/* ───────────────────────── Piezas ───────────────────────── */

@Composable
private fun ErrorBanner(message: String?) {
    // Recordamos el último texto para que no desaparezca antes de terminar la animación de salida.
    var lastMessage by remember { mutableStateOf("") }
    if (message != null) lastMessage = message

    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically(
            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        ) + fadeIn(),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
    ) {
        Row(
            modifier = Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = lastMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun SoluxField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    leadingIcon: ImageVector,
    enabled: Boolean,
    isError: Boolean,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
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
        leadingIcon = { Icon(leadingIcon, contentDescription = null, tint = iconTint) },
        trailingIcon = trailingIcon,
        singleLine = true,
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

/**
 * Botón píldora con degradado de marca.
 *  - Press: se encoge con spring rebotón.
 *  - Loading: la píldora se contrae a círculo (spring) y muestra el progreso.
 */
@Composable
private fun SubmitButton(
    enabled: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "press",
    )

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val fullWidth = maxWidth
        val width by animateDpAsState(
            targetValue = if (isLoading) 56.dp else fullWidth,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
            label = "morph",
        )
        val active = enabled || isLoading
        val background: Brush = if (active) {
            SoluxTheme.extra.brandGradient
        } else {
            SolidColor(scheme.onSurface.copy(alpha = 0.12f))
        }
        val contentColor by animateColorAsState(
            targetValue = if (active) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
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
                    ambientColor = scheme.primary,
                    spotColor = scheme.primary,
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
                        color = scheme.onPrimary,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Entrar",
                            style = MaterialTheme.typography.titleMedium,
                            color = contentColor,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/* ───────────────────────── Motion helpers ───────────────────────── */

/** Entrada escalonada: fade + subida con overshoot (spring), retrasada por índice. */
@Composable
private fun Staggered(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(80L + index * 70L)
        shown = true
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

/** Resplandor solar (amarillo) arriba y destello de hoja (verde) abajo; "respira" lentamente. */
@Composable
private fun SolarBackdrop() {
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

    Canvas(Modifier.fillMaxSize()) {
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

@Preview(showBackground = true)
@Composable
private fun LoginScreenPreview() {
    FacturadorTheme(dynamicColor = false) {
        LoginScreen(
            state = LoginUiState(isCheckingSession = false),
            onEmailChange = {},
            onPasswordChange = {},
            onTogglePasswordVisibility = {},
            onSubmit = {}
        )
    }
}
