package uz.darkmora.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private fun darkScheme(palette: DarkMoraColors) = darkColorScheme(
    primary = PrimaryBlue,
    secondary = AccentViolet,
    tertiary = PrimaryGlow,
    background = palette.bgPrimary,
    surface = palette.bgSurface,
    onPrimary = DarkPalette.textPrimary,
    onSecondary = DarkPalette.textPrimary,
    onBackground = DarkPalette.textPrimary,
    onSurface = DarkPalette.textPrimary
)

private fun lightScheme() = lightColorScheme(
    primary = PrimaryBlue,
    secondary = AccentViolet,
    tertiary = PrimaryBlue,
    background = LightPalette.bgPrimary,
    surface = LightPalette.bgSurface,
    onPrimary = LightPalette.bgSurface,
    onSecondary = LightPalette.bgSurface,
    onBackground = LightPalette.textPrimary,
    onSurface = LightPalette.textPrimary
)

@Composable
fun DarkMoraTheme(
    isDarkTheme: Boolean = AppThemeState.isDark,
    content: @Composable () -> Unit
) {
    val palette = CurrentPalette
    val colorScheme = if (isDarkTheme) darkScheme(palette) else lightScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val topBarColor = palette.bgPrimary.toArgb()
                val bottomNavColor = palette.navBarBg.toArgb()
                window.statusBarColor = topBarColor
                window.navigationBarColor = bottomNavColor
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDarkTheme
                    isAppearanceLightNavigationBars = !isDarkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
