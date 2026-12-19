// app/src/main/java/com/example/ui/theme/Theme.kt
package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.data.prefs.AccentColorOption
import com.example.core.data.prefs.AppLanguage
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.PersianStrings

private fun buildColorScheme(
    darkTheme: Boolean,
    accent: AccentColorOption,
): ColorScheme = if (darkTheme) {
    val primary = Color(accent.primaryDark)
    val onPrimary = Color(accent.onPrimaryDark)
    val container = Color(accent.containerDark)
    val onContainer = Color(accent.onContainerDark)
    darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = primary.copy(alpha = 0.85f),
        onSecondary = onPrimary,
        secondaryContainer = SurfaceVariantDark,
        onSecondaryContainer = OnSurfaceDark,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = container,
        onTertiaryContainer = onContainer,
        background = SurfaceDark,
        onBackground = OnSurfaceDark,
        surface = SurfaceDark,
        onSurface = OnSurfaceDark,
        surfaceContainerLow = SurfaceContainerLowDark,
        surfaceVariant = SurfaceVariantDark,
        onSurfaceVariant = OnSurfaceVariantDark,
        outline = OutlineDark,
        outlineVariant = OutlineDark.copy(alpha = 0.6f),
    )
} else {
    val primary = Color(accent.primaryLight)
    val onPrimary = Color(accent.onPrimaryLight)
    val container = Color(accent.containerLight)
    val onContainer = Color(accent.onContainerLight)
    lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = primary.copy(alpha = 0.85f),
        onSecondary = onPrimary,
        secondaryContainer = SurfaceVariantLight,
        onSecondaryContainer = OnSurfaceLight,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = container,
        onTertiaryContainer = onContainer,
        background = SurfaceLight,
        onBackground = OnSurfaceLight,
        surface = SurfaceLight,
        onSurface = OnSurfaceLight,
        surfaceContainerLow = SurfaceContainerLowLight,
        surfaceVariant = SurfaceVariantLight,
        onSurfaceVariant = OnSurfaceVariantLight,
        outline = OutlineLight,
        outlineVariant = OutlineLight.copy(alpha = 0.6f),
    )
}

@Composable
fun HamAvaTheme(
    darkTheme: Boolean = true,
    accentColor: AccentColorOption = AccentColorOption.TEAL,
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit,
) {
    val colorScheme = buildColorScheme(darkTheme = darkTheme, accent = accentColor)
    val layoutDirection = if (language == AppLanguage.FA) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = if (language == AppLanguage.FA) PersianStrings else EnglishStrings

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppStrings provides strings,
        LocalAppLanguage provides language,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typographyFor(language),
            content = content,
        )
    }
}
