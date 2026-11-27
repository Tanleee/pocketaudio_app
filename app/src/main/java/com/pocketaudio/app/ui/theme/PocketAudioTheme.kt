package com.pocketaudio.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val PocketBackground = Color(0xFF262624)
val PocketSurface = Color(0xFF30302E)
val PocketSurfaceElevated = Color(0xFF373734)
val PocketBorder = Color(0xFF3D3D3A)
val PocketTextPrimary = Color(0xFFF5F4EF)
val PocketTextSecondary = Color(0xFFA8A69E)
val PocketAmber = Color(0xFFFBBF24)
val PocketAmberSecondary = Color(0xFFFCD34D)
val PocketAmberContainer = Color(0xFF453714)
val PocketGood = Color(0xFF34D399)
val PocketGoodContainer = Color(0xFF15382B)
val PocketError = Color(0xFFFB7185)
val PocketErrorContainer = Color(0xFF421C23)

private val PocketAudioDarkColorScheme = darkColorScheme(
    primary = PocketAmber,
    onPrimary = Color(0xFF1F1A0C),
    primaryContainer = PocketAmberContainer,
    onPrimaryContainer = PocketAmberSecondary,
    secondary = PocketAmberSecondary,
    onSecondary = Color(0xFF1F1A0C),
    secondaryContainer = PocketSurfaceElevated,
    onSecondaryContainer = PocketTextPrimary,
    tertiary = PocketGood,
    onTertiary = Color(0xFF0A241A),
    background = PocketBackground,
    onBackground = PocketTextPrimary,
    surface = PocketSurface,
    onSurface = PocketTextPrimary,
    surfaceVariant = PocketSurfaceElevated,
    onSurfaceVariant = PocketTextSecondary,
    outline = PocketBorder,
    outlineVariant = PocketBorder,
    error = PocketError,
    onError = Color(0xFF2B080F),
    errorContainer = PocketErrorContainer,
    onErrorContainer = PocketError
)

val PocketAudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val PocketAudioTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        color = PocketTextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = PocketTextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = PocketTextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        color = PocketTextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = PocketTextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = PocketTextSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = PocketTextPrimary
    )
)

@Composable
fun PocketAudioTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = PocketAudioDarkColorScheme,
        shapes = PocketAudioShapes,
        typography = PocketAudioTypography,
        content = content
    )
}
