package com.danielitocode.facturador.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val facturadorShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),   // --radius-field
    medium = RoundedCornerShape(12.dp),  // --radius-btn
    large = RoundedCornerShape(16.dp),   // --radius-card
    extraLarge = RoundedCornerShape(16.dp),
)