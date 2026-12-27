package com.danielitocode.facturador.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = LightPrimary, onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer, onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary, onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer, onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary, onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer, onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground, onBackground = LightOnBackground,
    surface = LightSurface, onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant, onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline, outlineVariant = LightOutlineVariant,
    error = LightError, onError = LightOnError,
    errorContainer = LightErrorContainer, onErrorContainer = LightOnErrorContainer,
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary, onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer, onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary, onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer, onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary, onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer, onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground, onBackground = DarkOnBackground,
    surface = DarkSurface, onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant, onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline, outlineVariant = DarkOutlineVariant,
    error = DarkError, onError = DarkOnError,
    errorContainer = DarkErrorContainer, onErrorContainer = DarkOnErrorContainer,
)

/** Colores extra de marca que Material 3 no trae. */
@Immutable
data class SoluxExtraColors(
    val sun: Color,
    val sunOrange: Color,
    val leaf: Color,
    val success: Color,
    val onSuccess: Color,
    val brandGradient: Brush,   // verde profundo → lima (la "S")
    val sunGradient: Brush,     // amarillo → naranja (el sol)
)

private val LightExtra = SoluxExtraColors(
    sun = SoluxSunYellow, sunOrange = SoluxSunOrange, leaf = SoluxGreenLime,
    success = Color(0xFF2E7D32), onSuccess = Color.White,
    brandGradient = Brush.linearGradient(listOf(SoluxGreenDeep, SoluxGreenLime)),
    sunGradient = Brush.verticalGradient(listOf(SoluxSunYellow, SoluxSunOrange)),
)

private val DarkExtra = SoluxExtraColors(
    sun = SoluxSunYellow, sunOrange = SoluxSunOrange, leaf = Color(0xFF9ACD4A),
    success = Color(0xFF86D97D), onSuccess = Color(0xFF00390F),
    brandGradient = Brush.linearGradient(listOf(Color(0xFF0A5124), SoluxGreenLime)),
    sunGradient = Brush.verticalGradient(listOf(SoluxSunYellow, SoluxSunOrange)),
)

val LocalSoluxColors = staticCompositionLocalOf { LightExtra }


/** Acceso: SoluxTheme.extra.sun, SoluxTheme.extra.brandGradient, etc. */
object SoluxTheme {
    val extra: SoluxExtraColors
        @Composable get() = LocalSoluxColors.current
}

@Composable
fun FacturadorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val extra = if (darkTheme) DarkExtra else LightExtra

    CompositionLocalProvider(LocalSoluxColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography,
            shapes = facturadorShapes,
            motionScheme = MotionScheme.expressive(),
            content = content
        )
    }

}