package com.danielitocode.facturador.features.auth.ui.screen

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.danielitocode.facturador.R
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Gate visual de sesión: Lottie + marca mientras se valida.
 * No muestra formulario de login.
 *
 * [onReady] solo cuando:
 *  - pasó [minDisplayMs], y
 *  - [isCheckingSession] es false (sesión resuelta: válida o no).
 */
@Composable
fun SplashScreen(
    isCheckingSession: Boolean,
    onReady: () -> Unit,
    modifier: Modifier = Modifier,
    minDisplayMs: Long = 1_400L,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(
            if (dark) R.raw.solux_splash_dark else R.raw.solux_splash_light
        )
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = 1,
        isPlaying = true,
        speed = 1.35f,
    )

    var minElapsed by remember(minDisplayMs) { mutableStateOf(false) }
    LaunchedEffect(minDisplayMs) {
        minElapsed = false
        delay(minDisplayMs.milliseconds)
        minElapsed = true
    }
    LaunchedEffect(isCheckingSession, minElapsed) {
        if (!isCheckingSession && minElapsed) {
            onReady()
        }
    }

    val titleAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "title-alpha",
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Box(
                modifier = Modifier.size(width = 260.dp, height = 190.dp),
                contentAlignment = Alignment.Center,
            ) {
                LottieAnimation(
                    composition = composition,
                    progress = { progress },
                    modifier = Modifier.requiredSize(260.dp),
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Solux",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = titleAlpha),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Aplicación facturadora",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = 0.9f },
            )
        }
    }
}
