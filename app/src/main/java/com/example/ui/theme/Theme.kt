package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ProfessionalDarkColorScheme = darkColorScheme(
    primary = Primary,
    secondary = Secondary,
    background = Background,
    surface = Surface,
    onBackground = OnBackground,
    onSurface = OnSurface,
    outline = Outline
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    // We enforce the custom Professional Polish Dark Theme to match the design style
    MaterialTheme(
        colorScheme = ProfessionalDarkColorScheme,
        typography = Typography,
        content = content
    )
}
