package com.lifetools.tripexpenses

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

internal enum class AppearanceMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

// Forest is the default palette. Android's wallpaper palette is opt-in and requires API 31.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripTheme(useWallpaperColors: Boolean, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialExpressiveTheme(colorScheme = tripColors(LocalContext.current, dark, useWallpaperColors), content = content)
}

internal fun tripColors(context: Context, dark: Boolean, useWallpaperColors: Boolean) =
    when {
        useWallpaperColors && Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        useWallpaperColors && Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkForest
        else -> lightForest
    }

private val lightForest = lightColorScheme(
    primary = Color(0xFF254C37), onPrimary = Color(0xFFF6FFF7),
    primaryContainer = Color(0xFFD9E8D5), onPrimaryContainer = Color(0xFF183825),
    secondary = Color(0xFF56634A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5EAD9), onSecondaryContainer = Color(0xFF2C3928),
    tertiary = Color(0xFF79572F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF2DFC1), onTertiaryContainer = Color(0xFF503714),
    background = Color(0xFFF6F2E9), onBackground = Color(0xFF1F2A21),
    surface = Color(0xFFF6F2E9), onSurface = Color(0xFF1F2A21),
    surfaceVariant = Color(0xFFE3E8DB), onSurfaceVariant = Color(0xFF4E5C4F),
    surfaceContainerLowest = Color(0xFFFFFCF5), surfaceContainerLow = Color(0xFFFAF7EF),
    surfaceContainer = Color(0xFFEDEFE5), surfaceContainerHigh = Color(0xFFE6EADF),
    surfaceContainerHighest = Color(0xFFDEE5D9),
    outline = Color(0xFF68786A), outlineVariant = Color(0xFFCDD5C6),
    inverseSurface = Color(0xFF283930), inverseOnSurface = Color(0xFFEDF5EB),
    inversePrimary = Color(0xFFB4D5B9),
)

private val darkForest = darkColorScheme(
    primary = Color(0xFFB4D5B9), onPrimary = Color(0xFF143322),
    primaryContainer = Color(0xFF294B39), onPrimaryContainer = Color(0xFFDDF2DC),
    secondary = Color(0xFFBECCB2), onSecondary = Color(0xFF2A3928),
    secondaryContainer = Color(0xFF384A39), onSecondaryContainer = Color(0xFFE0EBD6),
    tertiary = Color(0xFFE4C292), onTertiary = Color(0xFF442F13),
    tertiaryContainer = Color(0xFF584021), onTertiaryContainer = Color(0xFFF3DDB6),
    background = Color(0xFF151C17), onBackground = Color(0xFFE7EFE4),
    surface = Color(0xFF151C17), onSurface = Color(0xFFE7EFE4),
    surfaceVariant = Color(0xFF39473D), onSurfaceVariant = Color(0xFFC0CEC1),
    surfaceContainerLowest = Color(0xFF1A241D), surfaceContainerLow = Color(0xFF1C271F),
    surfaceContainer = Color(0xFF233027), surfaceContainerHigh = Color(0xFF2B3A30),
    surfaceContainerHighest = Color(0xFF35473B),
    outline = Color(0xFF879B8C), outlineVariant = Color(0xFF425648),
    inverseSurface = Color(0xFFE3EEE4), inverseOnSurface = Color(0xFF25372C),
    inversePrimary = Color(0xFF24563B),
)
