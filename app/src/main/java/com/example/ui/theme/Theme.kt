package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.graphics.Color

private val ImmersiveColorScheme = darkColorScheme(
  primary = WarmOrange,
  secondary = GoldAccent,
  tertiary = GlassWhite,
  background = DeepDarkViolet,
  surface = DeepDarkViolet,
  onPrimary = Color.White,
  onSecondary = DeepDarkViolet,
  onBackground = TextLight,
  onSurface = TextLight
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force dark/immersive mode by default
  dynamicColor: Boolean = false, // Disable dynamic system colors to preserve DurgaVerse custom palette
  content: @Composable () -> Unit,
) {
  val colorScheme = ImmersiveColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
