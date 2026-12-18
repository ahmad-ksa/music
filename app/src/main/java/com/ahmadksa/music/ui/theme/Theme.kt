package com.ahmadksa.music.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ahmadksa.music.R
import com.ahmadksa.music.data.AppSettings
import com.ahmadksa.music.data.ColorSource
import com.ahmadksa.music.data.ThemeMode
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.rememberDynamicColorScheme

val BrandSeed = Color(0xFFE4572E)

@OptIn(ExperimentalTextApi::class)
private fun alexandria(weight: FontWeight) = Font(
    R.font.alexandria,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** One family with matching Arabic and Latin letters, so mixed titles look like one line. */
val Alexandria = FontFamily(
    alexandria(FontWeight.Normal),
    alexandria(FontWeight.Medium),
    alexandria(FontWeight.SemiBold),
    alexandria(FontWeight.Bold),
    alexandria(FontWeight.ExtraBold),
)

private fun appTypography(): Typography {
    val base = Typography()
    fun TextStyle.text() = copy(fontFamily = Alexandria)

    // Arabic letters reach further below the line than the default line height allows for.
    fun TextStyle.strong(weight: FontWeight) =
        copy(fontFamily = Alexandria, fontWeight = weight, lineHeight = maxOf(lineHeight.value, fontSize.value * 1.5f).sp)
    return base.copy(
        displayLarge = base.displayLarge.strong(FontWeight.Bold),
        displayMedium = base.displayMedium.strong(FontWeight.Bold),
        displaySmall = base.displaySmall.strong(FontWeight.Bold),
        headlineLarge = base.headlineLarge.strong(FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.strong(FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.strong(FontWeight.SemiBold),
        titleLarge = base.titleLarge.strong(FontWeight.SemiBold),
        titleMedium = base.titleMedium.text(),
        titleSmall = base.titleSmall.text(),
        bodyLarge = base.bodyLarge.text(),
        bodyMedium = base.bodyMedium.text(),
        bodySmall = base.bodySmall.text(),
        labelLarge = base.labelLarge.text(),
        labelMedium = base.labelMedium.text(),
        labelSmall = base.labelSmall.text(),
        displayLargeEmphasized = base.displayLargeEmphasized.strong(FontWeight.ExtraBold),
        displayMediumEmphasized = base.displayMediumEmphasized.strong(FontWeight.ExtraBold),
        displaySmallEmphasized = base.displaySmallEmphasized.strong(FontWeight.ExtraBold),
        headlineLargeEmphasized = base.headlineLargeEmphasized.strong(FontWeight.Bold),
        headlineMediumEmphasized = base.headlineMediumEmphasized.strong(FontWeight.Bold),
        headlineSmallEmphasized = base.headlineSmallEmphasized.strong(FontWeight.Bold),
        titleLargeEmphasized = base.titleLargeEmphasized.strong(FontWeight.Bold),
        titleMediumEmphasized = base.titleMediumEmphasized.strong(FontWeight.SemiBold),
        titleSmallEmphasized = base.titleSmallEmphasized.strong(FontWeight.SemiBold),
        bodyLargeEmphasized = base.bodyLargeEmphasized.strong(FontWeight.Medium),
        bodyMediumEmphasized = base.bodyMediumEmphasized.strong(FontWeight.Medium),
        bodySmallEmphasized = base.bodySmallEmphasized.strong(FontWeight.Medium),
        labelLargeEmphasized = base.labelLargeEmphasized.strong(FontWeight.SemiBold),
        labelMediumEmphasized = base.labelMediumEmphasized.strong(FontWeight.SemiBold),
        labelSmallEmphasized = base.labelSmallEmphasized.strong(FontWeight.SemiBold),
    )
}

@Composable
fun AppSettings.isDark(): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** @param artworkSeed colour taken from the current cover, or null when nothing is playing. */
@Composable
fun NaghamTheme(settings: AppSettings, artworkSeed: Color?, content: @Composable () -> Unit) {
    val dark = settings.isDark()
    val context = LocalContext.current
    val useWallpaper = settings.colorSource == ColorSource.WALLPAPER && Build.VERSION.SDK_INT >= 31
    val seed = if (settings.colorSource == ColorSource.ARTWORK) artworkSeed ?: BrandSeed else BrandSeed
    val seeded = rememberDynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        isAmoled = settings.amoled && dark,
        style = PaletteStyle.TonalSpot,
    )
    val target = if (useWallpaper) {
        remember(dark, settings.amoled) {
            val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (dark && settings.amoled) scheme.copy(background = Color.Black, surface = Color.Black) else scheme
        }
    } else {
        seeded
    }
    MaterialExpressiveTheme(
        colorScheme = target.animated(),
        motionScheme = MotionScheme.expressive(),
        typography = remember { appTypography() },
        content = content,
    )
}

/** Blends between palettes when the song changes instead of switching at once. */
@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun animate(color: Color): Color {
        val value by animateColorAsState(color, tween(600), label = "scheme")
        return value
    }
    return copy(
        primary = animate(primary),
        onPrimary = animate(onPrimary),
        primaryContainer = animate(primaryContainer),
        onPrimaryContainer = animate(onPrimaryContainer),
        secondary = animate(secondary),
        onSecondary = animate(onSecondary),
        secondaryContainer = animate(secondaryContainer),
        onSecondaryContainer = animate(onSecondaryContainer),
        tertiary = animate(tertiary),
        onTertiary = animate(onTertiary),
        tertiaryContainer = animate(tertiaryContainer),
        onTertiaryContainer = animate(onTertiaryContainer),
        background = animate(background),
        onBackground = animate(onBackground),
        surface = animate(surface),
        onSurface = animate(onSurface),
        surfaceVariant = animate(surfaceVariant),
        onSurfaceVariant = animate(onSurfaceVariant),
        surfaceContainerLowest = animate(surfaceContainerLowest),
        surfaceContainerLow = animate(surfaceContainerLow),
        surfaceContainer = animate(surfaceContainer),
        surfaceContainerHigh = animate(surfaceContainerHigh),
        surfaceContainerHighest = animate(surfaceContainerHighest),
        outline = animate(outline),
        outlineVariant = animate(outlineVariant),
    )
}
