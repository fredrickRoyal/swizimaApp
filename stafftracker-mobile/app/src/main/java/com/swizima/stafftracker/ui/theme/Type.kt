package com.swizima.stafftracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle

val StandardFontFamily: FontFamily = FontFamily.SansSerif

private val DefaultTypography = Typography()

val Typography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = StandardFontFamily, fontStyle = FontStyle.Normal)
)
