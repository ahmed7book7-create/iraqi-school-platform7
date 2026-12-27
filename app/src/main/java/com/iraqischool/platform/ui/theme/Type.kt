package com.iraqischool.platform.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.iraqischool.platform.R

/**
 * Bundled font audit (C2 — verified OpenType `OS/2` + `cmap` Arabic U+0627 + `fvar = false`):
 * - `res/font/cairo*.ttf` (4 static Arabic+Latin weights, 822 glyphs each, SIL OFL 1.1):
 *   - `cairo.ttf`: 91,500 B (`usWeightClass = 400`, Regular)
 *   - `cairo_medium.ttf`: 91,676 B (`usWeightClass = 500`, Medium)
 *   - `cairo_semibold.ttf`: 91,724 B (`usWeightClass = 600`, SemiBold)
 *   - `cairo_bold.ttf`: 91,664 B (`usWeightClass = 700`, Bold)
 * - `res/font/ibm_plex_sans_arabic*.ttf` (4 static Arabic+Latin weights, 1,664–1,669 glyphs each, SIL OFL 1.1):
 *   - `ibm_plex_sans_arabic.ttf`: 219,592 B (`usWeightClass = 400`, Regular)
 *   - `ibm_plex_sans_arabic_medium.ttf`: 224,816 B (`usWeightClass = 500`, Medium)
 *   - `ibm_plex_sans_arabic_semibold.ttf`: 227,276 B (`usWeightClass = 600`, SemiBold)
 *   - `ibm_plex_sans_arabic_bold.ttf`: 229,352 B (`usWeightClass = 700`, Bold)
 *
 * Replaces the previous subsetted Regular-only files (255/263 glyphs, no Arabic `U+0627`),
 * eliminating both system-font Arabic fallback and faux-bold synthesis.
 */
val CairoFontFamily = FontFamily(
  Font(R.font.cairo, FontWeight.Normal),
  Font(R.font.cairo_medium, FontWeight.Medium),
  Font(R.font.cairo_semibold, FontWeight.SemiBold),
  Font(R.font.cairo_bold, FontWeight.Bold),
)

val IbmPlexArabicFontFamily = FontFamily(
  Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
  Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
  Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
  Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

/**
 * Applies tabular numerals (`tnum`) so dates, grades, counts, and financial figures
 * align cleanly in columns and KPI rows across RTL and LTR contexts.
 */
fun TextStyle.withTabularNums(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Dedicated numeric styles derived from [IbmPlexArabicFontFamily] with tabular numerals.
 */
object AppNumericTypography {
  val kpiLarge: TextStyle = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 26.sp,
    lineHeight = 34.sp,
    fontFeatureSettings = "tnum",
  )
  val kpiMedium: TextStyle = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 28.sp,
    fontFeatureSettings = "tnum",
  )
  val tableCell: TextStyle = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontFeatureSettings = "tnum",
  )
  val dateChip: TextStyle = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
  )
}

val Typography = Typography(
  displayLarge = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 36.sp,
    lineHeight = 46.sp,
    letterSpacing = 0.sp,
  ),
  displayMedium = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 32.sp,
    lineHeight = 42.sp,
    letterSpacing = 0.sp,
  ),
  displaySmall = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 38.sp,
    letterSpacing = 0.sp,
  ),
  headlineLarge = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 26.sp,
    lineHeight = 36.sp,
    letterSpacing = 0.sp,
  ),
  headlineMedium = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 31.sp,
    letterSpacing = 0.sp,
  ),
  headlineSmall = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 19.sp,
    lineHeight = 28.sp,
    letterSpacing = 0.sp,
  ),
  titleLarge = TextStyle(
    fontFamily = CairoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 26.sp,
    letterSpacing = 0.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 25.sp,
    letterSpacing = 0.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = IbmPlexArabicFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 15.sp,
    letterSpacing = 0.sp,
  ),
)
