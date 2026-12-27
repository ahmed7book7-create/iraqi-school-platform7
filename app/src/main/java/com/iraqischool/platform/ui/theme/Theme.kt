package com.iraqischool.platform.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
  primary = TealPrimaryDark,
  onPrimary = OnTealPrimaryDark,
  primaryContainer = TealContainerDark,
  onPrimaryContainer = OnTealContainerDark,
  secondary = SlateSecondaryDark,
  onSecondary = OnSlateSecondaryDark,
  secondaryContainer = SlateContainerDark,
  onSecondaryContainer = OnSlateContainerDark,
  tertiary = BrassTertiaryDark,
  onTertiary = OnBrassTertiaryDark,
  tertiaryContainer = BrassContainerDark,
  onTertiaryContainer = OnBrassContainerDark,
  background = BackgroundDark,
  onBackground = OnBackgroundDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  surfaceContainerLowest = SurfaceContainerLowestDark,
  surfaceContainerLow = SurfaceContainerLowDark,
  surfaceContainer = SurfaceContainerDark,
  surfaceContainerHigh = SurfaceContainerHighDark,
  surfaceContainerHighest = SurfaceContainerHighestDark,
  outline = OutlineDark,
  outlineVariant = OutlineVariantDark,
  error = ErrorDark,
  onError = OnErrorDark,
  errorContainer = ErrorContainerDark,
  onErrorContainer = OnErrorContainerDark,
  scrim = ScrimDark,
)

private val CalmDarkColorScheme = DarkColorScheme.copy(
  primary = CalmPrimaryDark,
  onPrimary = CalmOnPrimaryDark,
  primaryContainer = CalmPrimaryContainerDark,
  onPrimaryContainer = CalmOnPrimaryContainerDark,
  error = CalmErrorDark,
  errorContainer = CalmErrorContainerDark,
  onErrorContainer = CalmErrorDark,
)

private val LightColorScheme = lightColorScheme(
  primary = TealPrimaryLight,
  onPrimary = OnTealPrimaryLight,
  primaryContainer = TealContainerLight,
  onPrimaryContainer = OnTealContainerLight,
  secondary = SlateSecondaryLight,
  onSecondary = OnSlateSecondaryLight,
  secondaryContainer = SlateContainerLight,
  onSecondaryContainer = OnSlateContainerLight,
  tertiary = BrassTertiaryLight,
  onTertiary = OnBrassTertiaryLight,
  tertiaryContainer = BrassContainerLight,
  onTertiaryContainer = OnBrassContainerLight,
  background = BackgroundLight,
  onBackground = OnBackgroundLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  surfaceContainerLowest = SurfaceContainerLowestLight,
  surfaceContainerLow = SurfaceContainerLowLight,
  surfaceContainer = SurfaceContainerLight,
  surfaceContainerHigh = SurfaceContainerHighLight,
  surfaceContainerHighest = SurfaceContainerHighestLight,
  outline = OutlineLight,
  outlineVariant = OutlineVariantLight,
  error = ErrorLight,
  onError = OnErrorLight,
  errorContainer = ErrorContainerLight,
  onErrorContainer = OnErrorContainerLight,
  scrim = ScrimLight,
)

private val CalmLightColorScheme = LightColorScheme.copy(
  primary = CalmPrimaryLight,
  onPrimary = Color.White,
  primaryContainer = CalmPrimaryContainerLight,
  onPrimaryContainer = CalmOnPrimaryContainerLight,
  secondary = CalmSecondaryLight,
  onSecondary = Color.White,
  error = CalmErrorLight,
  onError = Color.White,
  errorContainer = CalmErrorContainerLight,
  onErrorContainer = CalmErrorLight,
)

val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(AppRadii.extraSmall),
  small = RoundedCornerShape(AppRadii.small),
  medium = RoundedCornerShape(AppRadii.medium),
  large = RoundedCornerShape(AppRadii.large),
  extraLarge = RoundedCornerShape(AppRadii.extraLarge),
)

/**
 * Composable accessors for custom theme tokens alongside [MaterialTheme].
 */
object IraqiThemeTokens {
  val statusColors: SemanticStatusColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticStatusColors.current

  val domainColors: DomainColors
    @Composable
    @ReadOnlyComposable
    get() = LocalDomainColors.current

  val experienceMode: ExperienceMode
    @Composable
    @ReadOnlyComposable
    get() = LocalExperienceMode.current
}

@Composable
private fun rememberSystemReduceMotion(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    runCatching {
      val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      )
      scale == 0f
    }.getOrDefault(false)
  }
}

@Composable
fun IraqiSchoolPlatformTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  calmMode: Boolean = false,
  reduceMotion: Boolean? = null,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val systemReduceMotion = rememberSystemReduceMotion()
  val effectiveReduceMotion = reduceMotion ?: systemReduceMotion

  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme && calmMode -> CalmDarkColorScheme
    darkTheme -> DarkColorScheme
    calmMode -> CalmLightColorScheme
    else -> LightColorScheme
  }

  val statusColors = when {
    darkTheme && calmMode -> CalmDarkSemanticStatusColors
    darkTheme -> DarkSemanticStatusColors
    calmMode -> CalmLightSemanticStatusColors
    else -> LightSemanticStatusColors
  }

  val domainColors = when {
    darkTheme && calmMode -> CalmDarkDomainColors
    darkTheme -> DarkDomainColors
    calmMode -> CalmLightDomainColors
    else -> LightDomainColors
  }

  val experienceMode = remember(calmMode, effectiveReduceMotion) {
    ExperienceMode(
      calmMode = calmMode,
      reduceMotion = effectiveReduceMotion,
    )
  }

  CompositionLocalProvider(
    LocalSemanticStatusColors provides statusColors,
    LocalDomainColors provides domainColors,
    LocalExperienceMode provides experienceMode,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = AppShapes,
      content = content,
    )
  }
}
