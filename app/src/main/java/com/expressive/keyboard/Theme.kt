package com.expressive.keyboard

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.*
import androidx.core.view.WindowInsetsControllerCompat

internal val DarkFallback = darkColorScheme(
    primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B), onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC), onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458), onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8), onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48), onTertiaryContainer = Color(0xFFFFD8E4),
    surfaceBright = Color(0xFF3B383E), surfaceDim = Color(0xFF141218),
    surfaceContainerLowest = Color(0xFF0F0D13), surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26), surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    onSurface = Color(0xFFE6E0E9), onSurfaceVariant = Color(0xFFCAC4D0), outlineVariant = Color(0xFF49454F)
)

internal val LightFallback = lightColorScheme(
    primary = Color(0xFF6750A4), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF), onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF7D5260), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E4), onTertiaryContainer = Color(0xFF31111D),
    surfaceBright = Color(0xFFFEF7FF), surfaceDim = Color(0xFFDED8E1),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF3EDF7), surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
    onSurface = Color(0xFF1D1B20), onSurfaceVariant = Color(0xFF49454F), outlineVariant = Color(0xFFCAC4D0)
)

/** HSL-тон с той же логикой, что у тональных палитр Material: оттенок фиксирован, меняется светлота. */
private fun tone(h: Float, s: Float, l: Float): Color =
    Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

/** Схема Material 3 из одного «зерна» — когда Monet недоступен или выбран свой цвет. */
fun seedColorScheme(seed: Color, dark: Boolean): ColorScheme {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val h = hsl[0]
    val s = hsl[1].coerceIn(0.25f, 0.9f)
    val th = h + 60f
    val n = 0.10f
    return if (!dark) lightColorScheme(
        primary = tone(h, s, 0.40f), onPrimary = Color.White,
        primaryContainer = tone(h, s * 0.95f, 0.88f), onPrimaryContainer = tone(h, s, 0.12f),
        inversePrimary = tone(h, s, 0.80f),
        secondary = tone(h, s * 0.3f, 0.40f), onSecondary = Color.White,
        secondaryContainer = tone(h, s * 0.45f, 0.88f), onSecondaryContainer = tone(h, s * 0.4f, 0.12f),
        tertiary = tone(th, s * 0.55f, 0.40f), onTertiary = Color.White,
        tertiaryContainer = tone(th, s * 0.6f, 0.88f), onTertiaryContainer = tone(th, s * 0.6f, 0.12f),
        background = tone(h, n, 0.975f), onBackground = tone(h, n, 0.11f),
        surface = tone(h, n, 0.975f), onSurface = tone(h, n, 0.11f),
        surfaceVariant = tone(h, n * 1.6f, 0.90f), onSurfaceVariant = tone(h, n * 1.6f, 0.30f),
        surfaceTint = tone(h, s, 0.40f),
        inverseSurface = tone(h, n, 0.19f), inverseOnSurface = tone(h, n, 0.95f),
        outline = tone(h, n, 0.50f), outlineVariant = tone(h, n, 0.80f),
        surfaceBright = tone(h, n, 0.985f), surfaceDim = tone(h, n, 0.86f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = tone(h, n * 1.4f, 0.955f),
        surfaceContainer = tone(h, n * 1.6f, 0.935f), surfaceContainerHigh = tone(h, n * 1.6f, 0.915f),
        surfaceContainerHighest = tone(h, n * 1.6f, 0.895f)
    ) else darkColorScheme(
        primary = tone(h, s * 0.85f, 0.80f), onPrimary = tone(h, s, 0.20f),
        primaryContainer = tone(h, s * 0.8f, 0.30f), onPrimaryContainer = tone(h, s * 0.9f, 0.90f),
        inversePrimary = tone(h, s, 0.40f),
        secondary = tone(h, s * 0.3f, 0.80f), onSecondary = tone(h, s * 0.3f, 0.20f),
        secondaryContainer = tone(h, s * 0.3f, 0.28f), onSecondaryContainer = tone(h, s * 0.35f, 0.90f),
        tertiary = tone(th, s * 0.5f, 0.80f), onTertiary = tone(th, s * 0.5f, 0.20f),
        tertiaryContainer = tone(th, s * 0.45f, 0.30f), onTertiaryContainer = tone(th, s * 0.5f, 0.90f),
        background = tone(h, n, 0.065f), onBackground = tone(h, n, 0.90f),
        surface = tone(h, n, 0.065f), onSurface = tone(h, n, 0.90f),
        surfaceVariant = tone(h, n * 1.5f, 0.28f), onSurfaceVariant = tone(h, n * 1.5f, 0.80f),
        surfaceTint = tone(h, s * 0.85f, 0.80f),
        inverseSurface = tone(h, n, 0.90f), inverseOnSurface = tone(h, n, 0.19f),
        outline = tone(h, n, 0.58f), outlineVariant = tone(h, n, 0.30f),
        surfaceBright = tone(h, n, 0.235f), surfaceDim = tone(h, n, 0.065f),
        surfaceContainerLowest = tone(h, n, 0.04f), surfaceContainerLow = tone(h, n * 1.3f, 0.10f),
        surfaceContainer = tone(h, n * 1.4f, 0.12f), surfaceContainerHigh = tone(h, n * 1.4f, 0.165f),
        surfaceContainerHighest = tone(h, n * 1.4f, 0.21f)
    )
}

fun resolveColorScheme(context: Context, dark: Boolean, amoled: Boolean, settings: KeyboardSettings = KeyboardSettings()): ColorScheme {
    val base = when {
        settings.colorSource == "SEED" -> seedColorScheme(Color(settings.seedColor), dark)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkFallback
        else -> LightFallback
    }
    return if (!amoled) base else base.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF08080A),
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color(0xFF1A1A20),
        surfaceContainerHighest = Color(0xFF24242C),
        surfaceBright = Color(0xFF26262E)
    )
}

internal fun typographyWith(f: FontFamily): Typography {
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.copy(fontFamily = f),
        displayMedium = t.displayMedium.copy(fontFamily = f),
        displaySmall = t.displaySmall.copy(fontFamily = f),
        headlineLarge = t.headlineLarge.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        titleSmall = t.titleSmall.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        bodyLarge = t.bodyLarge.copy(fontFamily = f),
        bodyMedium = t.bodyMedium.copy(fontFamily = f),
        bodySmall = t.bodySmall.copy(fontFamily = f),
        labelLarge = t.labelLarge.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        labelMedium = t.labelMedium.copy(fontFamily = f, fontWeight = FontWeight.Bold),
        labelSmall = t.labelSmall.copy(fontFamily = f)
    )
}

val LocalKeyWeight = staticCompositionLocalOf { FontWeight.Bold }

@Composable
fun ExpressiveTheme(settings: KeyboardSettings, appUi: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        "DARK", "AMOLED" -> true
        "LIGHT" -> false
        else -> systemDark
    }
    val configuration = LocalConfiguration.current
    val scheme = remember(dark, settings.themeMode, settings.colorSource, settings.seedColor, configuration) {
        resolveColorScheme(context, dark, settings.themeMode == "AMOLED", settings)
    }
    val font = remember(settings.fontStyle) { FontRepository.resolve(settings) }
    // экран настроек не берёт свой/моно/serif шрифт клавиатуры: с ним заголовки и кнопки расползаются
    val uiFont = remember(font, appUi, settings.fontStyle) {
        if (appUi && settings.fontStyle != "ROUNDED" && settings.fontStyle != "SYSTEM") FontRepository.resolve(KeyboardSettings()) else font
    }
    val typography = remember(uiFont) { typographyWith(uiFont) }
    if (appUi) {
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val insets = WindowInsetsControllerCompat(window, view)
            insets.isAppearanceLightStatusBars = !dark
            insets.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalKeyFont provides font, LocalKeyWeight provides FontWeight(settings.fontWeight)) {
        // настоящая тема M3 Expressive: пружинные анимации MotionScheme.expressive() у всех компонентов material3
        MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = typography, content = content)
    }
}
