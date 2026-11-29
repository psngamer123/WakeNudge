package com.riyadm.wakenudge.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.riyadm.wakenudge.domain.model.ExpressiveTheme
import com.riyadm.wakenudge.domain.model.ThemeMode

/**
 * WakeNudge's Material You & Expressive 3 theme: wallpaper-derived dynamic colour on Android 12+ when using the
 * default palette, or one of the vibrant Expressive 3 presets, with light, dark and pure-black AMOLED variants.
 */
@Composable
fun WakeNudgeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    expressiveTheme: ExpressiveTheme = ExpressiveTheme.DEFAULT,
    dynamicColor: Boolean = true,
    haptics: Boolean = true,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val context = LocalContext.current
    val useDynamic = expressiveTheme == ExpressiveTheme.DEFAULT && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var scheme: ColorScheme = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        else -> expressiveColorScheme(expressiveTheme, dark)
    }
    if (themeMode == ThemeMode.AMOLED) scheme = scheme.amoled()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(
        LocalWakeHaptics provides rememberWakeHaptics(haptics),
        com.riyadm.wakenudge.ui.components.LocalReduceMotionOverride provides reduceMotion,
    ) {
        MaterialTheme(colorScheme = scheme, typography = WakeTypography, shapes = WakeShapes, content = content)
    }
}
