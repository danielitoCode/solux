package com.danielitocode.facturador.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

// Tus duraciones: 80/140/200/280/320 ms, sin rebote teatral
object FacturadorMotion {
    const val Instant = 80
    const val Fast = 140
    const val Base = 200
    const val Slow = 280
    const val Page = 320

    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val InOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val Emphasized = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
}