package com.swizima.stafftracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Density

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyPrimaryContainer,
    onPrimaryContainer = Color.White,
    secondary = EmeraldGreen,
    onSecondary = Color.White,
    secondaryContainer = EmeraldGreenLight,
    onSecondaryContainer = EmeraldGreenDark,
    background = AppBackground,
    surface = SurfaceWhite,
    onSurface = TextPrimaryNavy,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondarySlate
)

@Composable
fun StaffTrackerTheme(
    content: @Composable () -> Unit
) {
    val currentDensity = LocalDensity.current
    val standardDensity = Density(
        density = currentDensity.density,
        fontScale = 1f
    )

    CompositionLocalProvider(LocalDensity provides standardDensity) {
        MaterialTheme(
            colorScheme = LightColorScheme,
            typography = Typography
        ) {
            ProvideTextStyle(
                value = TextStyle(
                    fontFamily = StandardFontFamily,
                    fontStyle = FontStyle.Normal
                ),
                content = content
            )
        }
    }
}
