package fr.jellypilot.app.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    Dark,
    Light,
    System,
}

private val DarkColors =
    darkColorScheme(
        primary = JellyVioletBright,
        onPrimary = Color(0xFF1B0056),
        primaryContainer = Color(0xFF4A31B8),
        onPrimaryContainer = Color(0xFFE9E0FF),
        secondary = JellyCyan,
        onSecondary = Color(0xFF00293B),
        secondaryContainer = Color(0xFF00465F),
        onSecondaryContainer = Color(0xFFC6EEFF),
        tertiary = JellyPink,
        onTertiary = Color(0xFF3B0035),
        background = OledBlack,
        onBackground = OnDark,
        surface = SurfaceBase,
        onSurface = OnDark,
        surfaceVariant = SurfaceHighest,
        onSurfaceVariant = OnDarkMuted,
        surfaceContainerLowest = SurfaceLowest,
        surfaceContainerLow = SurfaceLow,
        surfaceContainer = SurfaceBase,
        surfaceContainerHigh = SurfaceHigh,
        surfaceContainerHighest = SurfaceHighest,
        outline = OutlineDark,
        outlineVariant = OutlineVariantDark,
        error = ErrorDark,
        onError = Color(0xFF3B0009),
        errorContainer = Color(0xFF5A101C),
        onErrorContainer = Color(0xFFFFDADD),
        scrim = Color.Black,
    )

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF5B3BE8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE6DEFF),
        onPrimaryContainer = Color(0xFF1B0056),
        secondary = Color(0xFF0076A3),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFC6EEFF),
        onSecondaryContainer = Color(0xFF00293B),
        tertiary = Color(0xFF9C3B8C),
        onTertiary = Color.White,
        background = LightBackground,
        onBackground = OnLight,
        surface = LightSurface,
        onSurface = OnLight,
        surfaceVariant = LightSurfaceHigh,
        onSurfaceVariant = OnLightMuted,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF9FF),
        surfaceContainer = Color(0xFFF4F1FB),
        surfaceContainerHigh = Color(0xFFEEEAF7),
        surfaceContainerHighest = Color(0xFFE8E3F2),
        outline = OutlineLight,
        outlineVariant = Color(0xFFE2DCEF),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        scrim = Color.Black,
    )

@Composable
fun JellyPilotTheme(
    themeMode: ThemeMode = ThemeMode.Dark,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark =
        when (themeMode) {
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
            ThemeMode.System -> isSystemInDarkTheme()
        }
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colors =
        when {
            dynamicColor && supportsDynamic && dark -> dynamicDarkColorScheme(context)
            dynamicColor && supportsDynamic -> dynamicLightColorScheme(context)
            dark -> DarkColors
            else -> LightColors
        }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as android.app.Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = JellyPilotTypography,
        shapes = JellyPilotShapes,
        content = content,
    )
}
