package com.beehepbe.apkeditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FD8C4), onPrimary = Color(0xFF00201B),
    primaryContainer = Color(0xFF00423A), onPrimaryContainer = Color(0xFF9FF2E3),
    secondary = Color(0xFF8CB4FF), onSecondary = Color(0xFF00214D),
    secondaryContainer = Color(0xFF1E3358), onSecondaryContainer = Color(0xFFD6E3FF),
    tertiary = Color(0xFFF2C46D), onTertiary = Color(0xFF3F2E00),
    tertiaryContainer = Color(0xFF4A3A00), onTertiaryContainer = Color(0xFFFFDE9A),
    background = Color(0xFF0A0F1C), onBackground = Color(0xFFE4E8F2),
    surface = Color(0xFF0F1627), onSurface = Color(0xFFE4E8F2),
    surfaceVariant = Color(0xFF1A2338), onSurfaceVariant = Color(0xFFA9B3C9),
    surfaceContainerLow = Color(0xFF121A2E), surfaceContainer = Color(0xFF16203A),
    surfaceContainerHigh = Color(0xFF1B2644), surfaceContainerHighest = Color(0xFF212D4E),
    outline = Color(0xFF6B7794), outlineVariant = Color(0xFF2A3552),
    error = Color(0xFFFF8A80), errorContainer = Color(0xFF5C1A1A), onErrorContainer = Color(0xFFFFB4AB)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF00796B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC4F2EA), onPrimaryContainer = Color(0xFF00201B),
    secondary = Color(0xFF2F5FC4), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE6FF), onSecondaryContainer = Color(0xFF001B4D),
    tertiary = Color(0xFF8A6100), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE7B0), onTertiaryContainer = Color(0xFF3A2A00),
    background = Color(0xFFF4F6FB), onBackground = Color(0xFF151B2B),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF151B2B),
    surfaceVariant = Color(0xFFE6EAF4), onSurfaceVariant = Color(0xFF4A5368),
    surfaceContainerLow = Color(0xFFF8F9FD), surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEEF1F8), surfaceContainerHighest = Color(0xFFE6EAF4),
    outline = Color(0xFF8A94AC), outlineVariant = Color(0xFFD4DAE8),
    error = Color(0xFFBA1A1A), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002)
)

@Composable
fun ProTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

@Composable
fun heroBrush(): Brush = Brush.linearGradient(
    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
)

/** Premium kart: ýumşak fon + inçe çerçe */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border, content = content)
    } else {
        Card(modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border, content = content)
    }
}
