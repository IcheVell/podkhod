package ru.nsu.podkhod.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(
    primary = Color(0xFF235644),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFEFE6),
    onPrimaryContainer = Color(0xFF143D30),
    secondary = Color(0xFF4F6342),
    secondaryContainer = Color(0xFFE0ECCB),
    onSecondaryContainer = Color(0xFF252F1E),
    background = Color(0xFFF6F7F1),
    onBackground = Color(0xFF18261D),
    surface = Color(0xFFFBFCF8),
    onSurface = Color(0xFF18261D),
    surfaceVariant = Color(0xFFE8EDE5),
    onSurfaceVariant = Color(0xFF49574E),
    outline = Color(0xFF6D7A70),
    outlineVariant = Color(0xFFCCD7CF),
    surfaceContainer = Color(0xFFF1F4ED),
    surfaceContainerHigh = Color(0xFFEAF0E8),
)

private val dark = darkColorScheme(
    primary = Color(0xFFA5D7BB),
    onPrimary = Color(0xFF0F3829),
    primaryContainer = Color(0xFF254838),
    onPrimaryContainer = Color(0xFFC7EFDA),
    secondary = Color(0xFFC3D6AF),
    secondaryContainer = Color(0xFF3A4B31),
    onSecondaryContainer = Color(0xFFE0ECCB),
    background = Color(0xFF141B16),
    onBackground = Color(0xFFE5EEE6),
    surface = Color(0xFF19221A),
    onSurface = Color(0xFFE5EEE6),
    surfaceVariant = Color(0xFF344238),
    onSurfaceVariant = Color(0xFFBCCBC0),
    outline = Color(0xFF86978B),
    outlineVariant = Color(0xFF3F4E43),
    surfaceContainer = Color(0xFF212C23),
    surfaceContainerHigh = Color(0xFF28342B),
)

@Composable
internal fun PodkhodTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
