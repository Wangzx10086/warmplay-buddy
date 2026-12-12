package com.warmplaybuddy

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BuddyColors = lightColorScheme(
    primary = Color(0xFF6654A8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE6FF),
    onPrimaryContainer = Color(0xFF33245F),
    secondary = Color(0xFF548D79),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF2E8),
    onSecondaryContainer = Color(0xFF183F34),
    tertiary = Color(0xFFD87F6B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE7DF),
    onTertiaryContainer = Color(0xFF57291F),
    background = Color(0xFFFBF7F2),
    onBackground = Color(0xFF352D3D),
    surface = Color(0xFFFFFDF9),
    onSurface = Color(0xFF352D3D),
    surfaceVariant = Color(0xFFF1ECF7),
    onSurfaceVariant = Color(0xFF665D70),
    outline = Color(0xFFD8D0DF),
    error = Color(0xFFB34E5B)
)

private val DefaultTypography = Typography()
private val BuddyTypography = DefaultTypography.copy(
    headlineMedium = DefaultTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp),
    titleLarge = DefaultTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 21.sp),
    titleMedium = DefaultTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = DefaultTypography.bodyLarge.copy(lineHeight = 25.sp),
    bodyMedium = DefaultTypography.bodyMedium.copy(lineHeight = 22.sp)
)

private val BuddyShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun WarmplayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BuddyColors,
        typography = BuddyTypography,
        shapes = BuddyShapes,
        content = content
    )
}
