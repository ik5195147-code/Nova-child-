package com.novaguard.child.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NovaColors {
    val Navy900 = Color(0xFF050A18)
    val Navy800 = Color(0xFF0A1226)
    val Surface = Color(0xFF0F1B33)
    val SurfaceVariant = Color(0xFF16254A)
    val Outline = Color(0xFF223457)
    val Blue = Color(0xFF2F80FF)
    val Cyan = Color(0xFF22D3EE)
    val TextPrimary = Color(0xFFE6EEFF)
    val TextSecondary = Color(0xFF93A4C3)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

object NovaGradients {
    val background: Brush = Brush.verticalGradient(listOf(NovaColors.Navy900, NovaColors.Navy800))
    val accent: Brush = Brush.horizontalGradient(listOf(NovaColors.Blue, NovaColors.Cyan))
}
