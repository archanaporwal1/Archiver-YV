package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.domain.model.AppThemeAccent

private fun buildAmoledScheme(accent: AppThemeAccent, amoledBlack: Boolean): ColorScheme {
    val (primary, onPrimary, container) = when (accent) {
        AppThemeAccent.EMERALD -> Triple(EmeraldPrimary, EmeraldOnPrimary, EmeraldContainer)
        AppThemeAccent.COBALT -> Triple(CobaltPrimary, CobaltOnPrimary, CobaltContainer)
        AppThemeAccent.AMBER -> Triple(AmberPrimary, AmberOnPrimary, AmberContainer)
        AppThemeAccent.CRIMSON -> Triple(CrimsonPrimary, CrimsonOnPrimary, CrimsonContainer)
    }

    val bg = if (amoledBlack) AmoledBlack else ObsidianSurface
    val surf = if (amoledBlack) AmoledBlack else ObsidianSurface

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = Color.White,
        secondary = YvGold,
        onSecondary = Color(0xFF281E00),
        secondaryContainer = Color(0xFF3A2E0B),
        onSecondaryContainer = YvGold,
        tertiary = CobaltPrimary,
        background = bg,
        onBackground = Color(0xFFF0F4F8),
        surface = surf,
        onSurface = Color(0xFFF0F4F8),
        surfaceVariant = ObsidianContainer,
        onSurfaceVariant = Color(0xFF9AA8B8),
        surfaceContainerLowest = AmoledBlack,
        surfaceContainerLow = ObsidianContainerLow,
        surfaceContainer = ObsidianContainer,
        surfaceContainerHigh = ObsidianContainerHigh,
        surfaceContainerHighest = Color(0xFF232F3D),
        outline = ObsidianOutline,
        outlineVariant = Color(0xFF1F2A36),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF420006)
    )
}

private fun buildLightScheme(accent: AppThemeAccent): ColorScheme {
    val (primary, container, onContainer) = when (accent) {
        AppThemeAccent.EMERALD -> Triple(Color(0xFF007B52), Color(0xFFD2F5E5), Color(0xFF003823))
        AppThemeAccent.COBALT -> Triple(Color(0xFF005EB8), Color(0xFFD6E9FF), Color(0xFF002B57))
        AppThemeAccent.AMBER -> Triple(Color(0xFFA86200), Color(0xFFFFEBC7), Color(0xFF3E2200))
        AppThemeAccent.CRIMSON -> Triple(Color(0xFFB51B3D), Color(0xFFFFD9E0), Color(0xFF540016))
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = Color(0xFF8C670C),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFAF0D4),
        onSecondaryContainer = Color(0xFF3A2A00),
        background = LightBackground,
        onBackground = LightOnSurface,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightContainer,
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF1F5F9),
        surfaceContainer = Color(0xFFE9EEF5),
        surfaceContainerHigh = Color(0xFFE0E7F0),
        surfaceContainerHighest = Color(0xFFD5DEE9),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0)
    )
}

@Composable
fun ArchiverYvTheme(
    accent: AppThemeAccent = AppThemeAccent.EMERALD,
    amoledBlack: Boolean = true,
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> buildAmoledScheme(accent, amoledBlack)
        else -> buildLightScheme(accent)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
