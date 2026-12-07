package com.offlinesmstracking.sos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AppColors {
    val Background = Color(0xFFFFFBF8)
    val CardSurface = Color(0xFFF3E5E0)
    val CardDivider = Color(0xFFDCD0CB)
    val NavBarBackground = Color(0xFFF7EBE7)
    val NavIndicator = Color(0xFFFCE0D8)
    val PrimaryBrown = Color(0xFF854C3C)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryText = Color(0xFF221916)
    val SecondaryText = Color(0xFF5A4A45)
    val GrantedBg = Color(0xFFE6F5E9)
    val GrantedGreen = Color(0xFF266D36)
    val MissingBg = Color(0xFFFCE8E6)
    val MissingRed = Color(0xFFB3261E)
    val RadioSelectedBg = Color(0xFFFCE0D8)
    val DeleteRed = Color(0xFFB3261E)
    val OutlineMuted = Color(0xFF8C7B75)
}

private val WarmEarthyColorScheme = lightColorScheme(
    primary = AppColors.PrimaryBrown,
    onPrimary = AppColors.OnPrimary,
    primaryContainer = AppColors.NavIndicator,
    onPrimaryContainer = AppColors.PrimaryText,
    secondary = AppColors.SecondaryText,
    onSecondary = Color.White,
    secondaryContainer = AppColors.NavIndicator,
    onSecondaryContainer = AppColors.PrimaryText,
    background = AppColors.Background,
    onBackground = AppColors.PrimaryText,
    surface = AppColors.Background,
    onSurface = AppColors.PrimaryText,
    surfaceVariant = AppColors.CardSurface,
    onSurfaceVariant = AppColors.SecondaryText,
    outline = AppColors.OutlineMuted,
    error = AppColors.DeleteRed,
    onError = Color.White,
)

@Composable
fun OfflineSmsTrackingTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = WarmEarthyColorScheme,
        content = content,
    )
}
