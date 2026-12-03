package ai.jarvis.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val ChatGptDarkColorScheme = darkColorScheme(
    primary = ChatGptDarkAccent,
    onPrimary = ChatGptDarkBg,
    primaryContainer = ChatGptDarkSurface,
    onPrimaryContainer = ChatGptDarkText,
    secondary = ChatGptDarkAccent,
    onSecondary = ChatGptDarkBg,
    background = ChatGptDarkBg,
    onBackground = ChatGptDarkText,
    surface = ChatGptDarkPanel,
    onSurface = ChatGptDarkText,
    surfaceVariant = ChatGptDarkSurface,
    onSurfaceVariant = ChatGptDarkMuted,
    outline = ChatGptDarkLine
)

private val ChatGptLightColorScheme = lightColorScheme(
    primary = ChatGptLightAccent,
    onPrimary = ChatGptLightBg,
    primaryContainer = ChatGptLightSurface,
    onPrimaryContainer = ChatGptLightText,
    secondary = ChatGptLightAccent,
    onSecondary = ChatGptLightBg,
    background = ChatGptLightBg,
    onBackground = ChatGptLightText,
    surface = ChatGptLightPanel,
    onSurface = ChatGptLightText,
    surfaceVariant = ChatGptLightSurface,
    onSurfaceVariant = ChatGptLightMuted,
    outline = ChatGptLightLine
)

@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ChatGptDarkColorScheme else ChatGptLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val bgColor = if (darkTheme) ChatGptDarkBg else ChatGptLightBg
            window.statusBarColor = bgColor.toArgb()
            window.navigationBarColor = bgColor.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
