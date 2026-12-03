package com.wakequest.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Duolingo-inspired energetic palette: warm amber "sunrise" primary + violet accent for rewards.
val SunriseAmber = Color(0xFFFFA726)
val SunriseAmberDark = Color(0xFFF57C00)
val DeepNight = Color(0xFF1A1B2E)
val RewardViolet = Color(0xFF7C4DFF)
val StreakFlame = Color(0xFFFF5252)
val SuccessGreen = Color(0xFF2ECC71)

private val LightColors = lightColorScheme(
    primary = SunriseAmberDark,
    onPrimary = Color.White,
    secondary = RewardViolet,
    onSecondary = Color.White,
    tertiary = StreakFlame,
    background = Color(0xFFFFFBF5),
    surface = Color.White,
    error = StreakFlame
)

private val DarkColors = darkColorScheme(
    primary = SunriseAmber,
    onPrimary = Color(0xFF3E2200),
    secondary = RewardViolet,
    onSecondary = Color.White,
    tertiary = StreakFlame,
    background = DeepNight,
    surface = Color(0xFF24253F),
    error = StreakFlame
)

@Composable
fun AsleepTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AsleepTypography,
        content = content
    )
}
