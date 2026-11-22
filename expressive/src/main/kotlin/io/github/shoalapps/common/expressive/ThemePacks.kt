package io.github.shoalapps.common.expressive

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import io.github.shoalapps.common.plugins.ThemePack

/**
 * A full Material colour scheme from one seed colour, made the way Android makes wallpaper
 * colours (tonal spot), so every pack sits as well with Material 3 as the system's own.
 */
fun seededColorScheme(seed: Color, dark: Boolean): ColorScheme {
    val s = SchemeTonalSpot(Hct.fromInt(seed.toArgb()), dark, 0.0)
    val m = MaterialDynamicColors()
    fun c(d: DynamicColor) = Color(d.getArgb(s))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(m.primary()), onPrimary = c(m.onPrimary()),
        primaryContainer = c(m.primaryContainer()), onPrimaryContainer = c(m.onPrimaryContainer()),
        inversePrimary = c(m.inversePrimary()),
        secondary = c(m.secondary()), onSecondary = c(m.onSecondary()),
        secondaryContainer = c(m.secondaryContainer()), onSecondaryContainer = c(m.onSecondaryContainer()),
        tertiary = c(m.tertiary()), onTertiary = c(m.onTertiary()),
        tertiaryContainer = c(m.tertiaryContainer()), onTertiaryContainer = c(m.onTertiaryContainer()),
        background = c(m.background()), onBackground = c(m.onBackground()),
        surface = c(m.surface()), onSurface = c(m.onSurface()),
        surfaceVariant = c(m.surfaceVariant()), onSurfaceVariant = c(m.onSurfaceVariant()),
        surfaceTint = c(m.surfaceTint()),
        inverseSurface = c(m.inverseSurface()), inverseOnSurface = c(m.inverseOnSurface()),
        error = c(m.error()), onError = c(m.onError()),
        errorContainer = c(m.errorContainer()), onErrorContainer = c(m.onErrorContainer()),
        outline = c(m.outline()), outlineVariant = c(m.outlineVariant()), scrim = c(m.scrim()),
        surfaceBright = c(m.surfaceBright()), surfaceDim = c(m.surfaceDim()),
        surfaceContainer = c(m.surfaceContainer()), surfaceContainerHigh = c(m.surfaceContainerHigh()),
        surfaceContainerHighest = c(m.surfaceContainerHighest()), surfaceContainerLow = c(m.surfaceContainerLow()),
        surfaceContainerLowest = c(m.surfaceContainerLowest()),
    )
}

/**
 * The pack's colour scheme, or null for [ThemePack.APP] (keep the app's own). Abyss in the dark
 * is true black, its containers only just lifted off it, for OLED screens.
 */
fun ThemePack.colorScheme(dark: Boolean): ColorScheme? {
    if (this == ThemePack.APP) return null
    val scheme = seededColorScheme(Color(seed), dark)
    if (this != ThemePack.ABYSS || !dark) return scheme
    return scheme.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080A0F),
        surfaceContainer = Color(0xFF0D1017), surfaceContainerHigh = Color(0xFF141821),
        surfaceContainerHighest = Color(0xFF1B202B),
    )
}

