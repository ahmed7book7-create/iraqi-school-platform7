package com.iraqischool.platform.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Central semantic color alias facade referencing [Color.kt] so components avoid hardcoding hexes.
 */
object AppColors {
  val goldIconLight: Color = GoldIconLight
  val goldDecorativeFill: Color = GoldDecorativeFill
  val heroPrincipalStartLight: Color = HeroPrincipalStartLight
  val heroPrincipalEndLight: Color = HeroPrincipalEndLight
  val heroTeacherStartLight: Color = HeroTeacherStartLight
  val heroTeacherEndLight: Color = HeroTeacherEndLight
  val heroAccountantStartLight: Color = HeroAccountantStartLight
  val heroAccountantEndLight: Color = HeroAccountantEndLight
  val heroPrincipalStartDark: Color = HeroPrincipalStartDark
  val heroPrincipalEndDark: Color = HeroPrincipalEndDark
  val heroTeacherStartDark: Color = HeroTeacherStartDark
  val heroTeacherEndDark: Color = HeroTeacherEndDark
  val heroAccountantStartDark: Color = HeroAccountantStartDark
  val heroAccountantEndDark: Color = HeroAccountantEndDark
}

/**
 * Central spacing tokens on a consistent 4.dp / 8.dp institutional grid.
 */
object AppSpacing {
  val xxs: Dp = 2.dp
  val xs: Dp = 4.dp
  val sm: Dp = 8.dp
  val md: Dp = 12.dp
  val lg: Dp = 16.dp
  val xl: Dp = 20.dp
  val xxl: Dp = 24.dp
  val xxxl: Dp = 32.dp

  // Semantic layout spacing
  val screenHorizontal: Dp = lg
  val screenVertical: Dp = md
  val sectionGap: Dp = xl
  val itemGap: Dp = 10.dp
  val cardPadding: Dp = lg
  val cardPaddingCompact: Dp = md
  val badgeHorizontal: Dp = 10.dp
  val badgeVertical: Dp = xs
  val inlineIconGap: Dp = sm
}

/**
 * Central corner radius tokens matching [AppShapes] (strictly monotonic scale).
 */
object AppRadii {
  val extraSmall: Dp = 6.dp
  val small: Dp = 10.dp
  val medium: Dp = 14.dp
  val large: Dp = 20.dp
  val extraLarge: Dp = 28.dp

  // Semantic Rev.2 aliases
  val hero: Dp = 24.dp
  val domainCard: Dp = 22.dp
  val card: Dp = 18.dp
  val button: Dp = 14.dp
  val input: Dp = 14.dp
  val pill: Dp = 999.dp
}

/**
 * Flat-shadow elevation policy: tactile depth is expressed with lightweight solid bottom lips
 * via [TactileTokens] rather than heavy GPU blur shadows.
 */
object AppElevation {
  val none: Dp = 0.dp
  val card: Dp = 0.dp
  val tonalLow: Dp = 1.dp
  val tonalMedium: Dp = 3.dp
  val overlay: Dp = 6.dp
}

/**
 * Central stroke width tokens for outlined cards, inputs, and selection states.
 */
object AppBorderWidth {
  val hairline: Dp = 1.dp
  val cardStroke: Dp = 1.5.dp
  val selected: Dp = 2.dp
}

/**
 * Central minimum component dimension and icon sizing tokens.
 * Enforces Android's 48.dp minimum touch target across interactive controls.
 */
object AppComponentSizes {
  val minTouchTarget: Dp = 48.dp
  val buttonMinHeight: Dp = 48.dp
  val cardMinHeight: Dp = 56.dp
  val moduleCardMinHeight: Dp = 64.dp
  val metricCardMinHeight: Dp = 88.dp
  val iconSm: Dp = 16.dp
  val iconMd: Dp = 20.dp
  val iconLg: Dp = 24.dp
  val iconHero: Dp = 28.dp
  val iconBadgeSm: Dp = 36.dp
  val iconBadgeMd: Dp = 44.dp
  val progressSm: Dp = 16.dp
  val progressMd: Dp = 28.dp
  val progressRingSm: Dp = 56.dp
  val progressRingMd: Dp = 76.dp
  val progressRingLg: Dp = 96.dp
  val contentMaxWidth: Dp = 680.dp
  val dialogMaxWidth: Dp = 520.dp
  val emptyStateIcon: Dp = 40.dp
  val searchFieldMinHeight: Dp = 48.dp
  val chipMinHeight: Dp = 48.dp
  val chipVisualHeight: Dp = 36.dp
  val bottomNavMinHeight: Dp = 64.dp
  val sheetDragHandleWidth: Dp = 36.dp
  val sheetDragHandleHeight: Dp = 4.dp
}

/**
 * Tactile soft-press parameters. Used strictly on hero cards, primary buttons, top-level KPI
 * cards, and domain hub cards — NEVER on dense tables, financial ledgers, or audit rows.
 */
object TactileTokens {
  val cardLipHeight: Dp = 3.dp
  val buttonLipHeight: Dp = 4.dp
  val chipLipHeight: Dp = 2.dp
  val calmLipHeight: Dp = 0.dp
  val pressOffsetDp: Dp = 2.dp
  const val pressScale: Float = 0.985f
  const val buttonPressScale: Float = 0.98f
  const val calmPressScale: Float = 1f
}

/**
 * Central motion timings and spring constants tuned for mid-range Android devices.
 */
object MotionTokens {
  const val pressDurationMs: Int = 120
  const val tabTransitionMs: Int = 200
  const val stepperDurationMs: Int = 220
  const val ringDurationMs: Int = 260
  const val springStiffness: Float = Spring.StiffnessMediumLow
  const val springDampingRatio: Float = 0.78f
}

/**
 * Current visual comfort preferences provided through [LocalExperienceMode].
 */
@Immutable
data class ExperienceMode(
  val calmMode: Boolean = false,
  val reduceMotion: Boolean = false,
) {
  val disableCelebrations: Boolean get() = calmMode || reduceMotion
  val disableTactileLip: Boolean get() = calmMode
}

val LocalExperienceMode = staticCompositionLocalOf { ExperienceMode() }

/**
 * Color identity for one of the four P1.1 school domains.
 */
@Immutable
data class DomainColorPalette(
  val accent: Color,
  val text: Color,
  val softContainer: Color,
  val lip: Color,
  val onFilled: Color,
)

/**
 * Complete domain color set exposing all four school domains consistently in Light, Dark, and Calm modes.
 */
@Immutable
data class DomainColors(
  val academicSchool: DomainColorPalette,
  val dailyFollowup: DomainColorPalette,
  val adminFinance: DomainColorPalette,
  val oversightAnalytics: DomainColorPalette,
)

val LightDomainColors = DomainColors(
  academicSchool = DomainColorPalette(
    accent = DomainAcademicAccentLight,
    text = DomainAcademicTextLight,
    softContainer = DomainAcademicSoftLight,
    lip = DomainAcademicLipLight,
    onFilled = Color.White,
  ),
  dailyFollowup = DomainColorPalette(
    accent = DomainDailyAccentLight,
    text = DomainDailyTextLight,
    softContainer = DomainDailySoftLight,
    lip = DomainDailyLipLight,
    onFilled = Color.White,
  ),
  adminFinance = DomainColorPalette(
    accent = DomainAdminFinAccentLight,
    text = DomainAdminFinTextLight,
    softContainer = DomainAdminFinSoftLight,
    lip = DomainAdminFinLipLight,
    onFilled = Color.White,
  ),
  oversightAnalytics = DomainColorPalette(
    accent = DomainAnalyticsAccentLight,
    text = DomainAnalyticsTextLight,
    softContainer = DomainAnalyticsSoftLight,
    lip = DomainAnalyticsLipLight,
    onFilled = Color.White,
  ),
)

val DarkDomainColors = DomainColors(
  academicSchool = DomainColorPalette(
    accent = DomainAcademicAccentDark,
    text = DomainAcademicTextDark,
    softContainer = DomainAcademicSoftDark,
    lip = DomainAcademicLipDark,
    onFilled = OnSlateSecondaryDark,
  ),
  dailyFollowup = DomainColorPalette(
    accent = DomainDailyAccentDark,
    text = DomainDailyTextDark,
    softContainer = DomainDailySoftDark,
    lip = DomainDailyLipDark,
    onFilled = OnSuccessDark,
  ),
  adminFinance = DomainColorPalette(
    accent = DomainAdminFinAccentDark,
    text = DomainAdminFinTextDark,
    softContainer = DomainAdminFinSoftDark,
    lip = DomainAdminFinLipDark,
    onFilled = OnWarningDark,
  ),
  oversightAnalytics = DomainColorPalette(
    accent = DomainAnalyticsAccentDark,
    text = DomainAnalyticsTextDark,
    softContainer = DomainAnalyticsSoftDark,
    lip = DomainAnalyticsLipDark,
    onFilled = Color(0xFF220B4E),
  ),
)

val CalmLightDomainColors = DomainColors(
  academicSchool = DomainColorPalette(
    accent = CalmDomainAcademicAccentLight,
    text = CalmDomainAcademicAccentLight,
    softContainer = CalmDomainAcademicSoftLight,
    lip = OutlineVariantLight,
    onFilled = Color.White,
  ),
  dailyFollowup = DomainColorPalette(
    accent = CalmDomainDailyAccentLight,
    text = CalmDomainDailyAccentLight,
    softContainer = CalmDomainDailySoftLight,
    lip = OutlineVariantLight,
    onFilled = Color.White,
  ),
  adminFinance = DomainColorPalette(
    accent = CalmDomainAdminFinAccentLight,
    text = CalmDomainAdminFinAccentLight,
    softContainer = CalmDomainAdminFinSoftLight,
    lip = OutlineVariantLight,
    onFilled = Color.White,
  ),
  oversightAnalytics = DomainColorPalette(
    accent = CalmDomainAnalyticsAccentLight,
    text = CalmDomainAnalyticsAccentLight,
    softContainer = CalmDomainAnalyticsSoftLight,
    lip = OutlineVariantLight,
    onFilled = Color.White,
  ),
)

val CalmDarkDomainColors = DomainColors(
  academicSchool = DomainColorPalette(
    accent = CalmDomainAcademicAccentDark,
    text = CalmDomainAcademicAccentDark,
    softContainer = CalmDomainAcademicSoftDark,
    lip = OutlineVariantDark,
    onFilled = OnSlateSecondaryDark,
  ),
  dailyFollowup = DomainColorPalette(
    accent = CalmDomainDailyAccentDark,
    text = CalmDomainDailyAccentDark,
    softContainer = CalmDomainDailySoftDark,
    lip = OutlineVariantDark,
    onFilled = OnSuccessDark,
  ),
  adminFinance = DomainColorPalette(
    accent = CalmDomainAdminFinAccentDark,
    text = CalmDomainAdminFinAccentDark,
    softContainer = CalmDomainAdminFinSoftDark,
    lip = OutlineVariantDark,
    onFilled = OnWarningDark,
  ),
  oversightAnalytics = DomainColorPalette(
    accent = CalmDomainAnalyticsAccentDark,
    text = CalmDomainAnalyticsAccentDark,
    softContainer = CalmDomainAnalyticsSoftDark,
    lip = OutlineVariantDark,
    onFilled = Color(0xFF220B4E),
  ),
)

val LocalDomainColors = staticCompositionLocalOf { LightDomainColors }

/**
 * Semantic status colors extending Material 3's color roles across Light, Dark, and Calm themes.
 */
@Immutable
data class SemanticStatusColors(
  val success: Color,
  val onSuccess: Color,
  val successContainer: Color,
  val onSuccessContainer: Color,
  val warning: Color,
  val onWarning: Color,
  val warningContainer: Color,
  val onWarningContainer: Color,
  val info: Color,
  val onInfo: Color,
  val infoContainer: Color,
  val onInfoContainer: Color,
  val error: Color,
  val onError: Color,
  val errorContainer: Color,
  val onErrorContainer: Color,
  val restricted: Color,
  val onRestricted: Color,
  val restrictedContainer: Color,
  val onRestrictedContainer: Color,
)

val LightSemanticStatusColors = SemanticStatusColors(
  success = SuccessLight,
  onSuccess = OnSuccessLight,
  successContainer = SuccessContainerLight,
  onSuccessContainer = OnSuccessContainerLight,
  warning = WarningLight,
  onWarning = OnWarningLight,
  warningContainer = WarningContainerLight,
  onWarningContainer = OnWarningContainerLight,
  info = InfoLight,
  onInfo = OnInfoLight,
  infoContainer = InfoContainerLight,
  onInfoContainer = OnInfoContainerLight,
  error = ErrorLight,
  onError = OnErrorLight,
  errorContainer = ErrorContainerLight,
  onErrorContainer = OnErrorContainerLight,
  restricted = RestrictedLight,
  onRestricted = OnRestrictedLight,
  restrictedContainer = RestrictedContainerLight,
  onRestrictedContainer = OnRestrictedContainerLight,
)

val DarkSemanticStatusColors = SemanticStatusColors(
  success = SuccessDark,
  onSuccess = OnSuccessDark,
  successContainer = SuccessContainerDark,
  onSuccessContainer = OnSuccessContainerDark,
  warning = WarningDark,
  onWarning = OnWarningDark,
  warningContainer = WarningContainerDark,
  onWarningContainer = OnWarningContainerDark,
  info = InfoDark,
  onInfo = OnInfoDark,
  infoContainer = InfoContainerDark,
  onInfoContainer = OnInfoContainerDark,
  error = ErrorDark,
  onError = OnErrorDark,
  errorContainer = ErrorContainerDark,
  onErrorContainer = OnErrorContainerDark,
  restricted = RestrictedDark,
  onRestricted = OnRestrictedDark,
  restrictedContainer = RestrictedContainerDark,
  onRestrictedContainer = OnRestrictedContainerDark,
)

val CalmLightSemanticStatusColors = SemanticStatusColors(
  success = CalmSuccessLight,
  onSuccess = Color.White,
  successContainer = CalmSuccessContainerLight,
  onSuccessContainer = CalmSuccessLight,
  warning = CalmWarningLight,
  onWarning = Color.White,
  warningContainer = CalmWarningContainerLight,
  onWarningContainer = CalmWarningLight,
  info = CalmInfoLight,
  onInfo = Color.White,
  infoContainer = CalmInfoContainerLight,
  onInfoContainer = CalmInfoLight,
  error = CalmErrorLight,
  onError = Color.White,
  errorContainer = CalmErrorContainerLight,
  onErrorContainer = CalmErrorLight,
  restricted = RestrictedLight,
  onRestricted = Color.White,
  restrictedContainer = RestrictedContainerLight,
  onRestrictedContainer = OnRestrictedContainerLight,
)

val CalmDarkSemanticStatusColors = SemanticStatusColors(
  success = CalmSuccessDark,
  onSuccess = OnSuccessDark,
  successContainer = CalmSuccessContainerDark,
  onSuccessContainer = CalmSuccessDark,
  warning = CalmWarningDark,
  onWarning = OnWarningDark,
  warningContainer = CalmWarningContainerDark,
  onWarningContainer = CalmWarningDark,
  info = CalmInfoDark,
  onInfo = OnInfoDark,
  infoContainer = CalmInfoContainerDark,
  onInfoContainer = CalmInfoDark,
  error = CalmErrorDark,
  onError = OnErrorDark,
  errorContainer = CalmErrorContainerDark,
  onErrorContainer = CalmErrorDark,
  restricted = RestrictedDark,
  onRestricted = OnRestrictedDark,
  restrictedContainer = RestrictedContainerDark,
  onRestrictedContainer = OnRestrictedContainerDark,
)

val LocalSemanticStatusColors = staticCompositionLocalOf { LightSemanticStatusColors }
