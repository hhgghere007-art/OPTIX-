package com.nexora.optix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Obsidian = Color(0xFF050608)
private val Graphite = Color(0xFF101318)
private val Raised = Color(0xFF181D24)
private val Cyan = Color(0xFF19D3F3)
private val Violet = Color(0xFFB39DFF)
private val Silver = Color(0xFFE6EAF0)
private val CoolGrey = Color(0xFF9AA4B2)

/** Glass level 0 (solid) to 4 (clearest). Translucency only; the live preview is never blurred. */
val LocalGlass = staticCompositionLocalOf { 2 }

@Composable
fun OptixTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Cyan, onPrimary = Obsidian, secondary = Violet, background = Obsidian,
        onBackground = Silver, surface = Raised, onSurface = Silver,
        surfaceVariant = Graphite, onSurfaceVariant = CoolGrey
    )
    MaterialTheme(colorScheme = colors) {
        // Surface also sets the default text colour to silver on every screen.
        Surface(Modifier.fillMaxSize(), color = Obsidian, contentColor = Silver, content = content)
    }
}

@Composable
fun Modifier.glass(): Modifier {
    val level = LocalGlass.current.coerceIn(0, 4)
    val alpha = listOf(1f, 0.85f, 0.72f, 0.6f, 0.5f)[level]
    val shape = RoundedCornerShape(14.dp)
    val panel = background(Raised.copy(alpha = alpha), shape)
    return if (level == 0) panel else panel.border(
        1.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f * level), Color.White.copy(alpha = 0.03f))),
        shape
    )
}
