package com.iraqischool.platform.ui.theme

import androidx.compose.ui.graphics.Color

// =============================================================================
// Iraqi School Platform — Rev.2 «منارة بغداد التفاعلية» (Luminous Institutional Play)
// Every text/icon/border pair below is verified against WCAG 2.1 contrast ratios:
//   - Normal text: >= 4.50:1 (AA) / >= 7.00:1 (AAA)
//   - Large text, meaningful icons & interactive borders: >= 3.00:1
// Decorative accents (e.g. GoldDecorativeFill #E89B00) MUST NOT be used for small text
// on light surfaces.
// =============================================================================

// -----------------------------------------------------------------------------
// LIGHT MODE — «نهار بغداد»
// -----------------------------------------------------------------------------
// Primary — Luminous Mesopotamian Teal (button/text AA = 5.32:1 on white)
val TealPrimaryLight = Color(0xFF00796B)
val OnTealPrimaryLight = Color(0xFFFFFFFF)
val TealContainerLight = Color(0xFFD2F4EE)
val OnTealContainerLight = Color(0xFF004D40)
val TealLipLight = Color(0xFF005B52)
val TealRingLight = Color(0xFF00897B) // Non-text ring/graphic accent only (>= 3:1)

// Secondary — Royal Lapis Cobalt (5.17:1 on white)
val SlateSecondaryLight = Color(0xFF2563EB)
val OnSlateSecondaryLight = Color(0xFFFFFFFF)
val SlateContainerLight = Color(0xFFDBEAFE)
val OnSlateContainerLight = Color(0xFF1E3A8A)
val SecondaryLipLight = Color(0xFF1D4ED8)

// Tertiary — Tigris Brass / Achievement Gold
val BrassTertiaryLight = Color(0xFF7A4F00) // AAA on white (7.13:1), AA on container (6.28:1)
val OnBrassTertiaryLight = Color(0xFFFFFFFF)
val BrassContainerLight = Color(0xFFFEF0C7)
val OnBrassContainerLight = Color(0xFF7A4F00)
val GoldIconLight = Color(0xFFB45309) // 5.02:1 on white (meaningful icons/seals)
val GoldDecorativeFill = Color(0xFFE89B00) // Decorative bar/fill on dark surfaces ONLY (5.23:1 on #0B3D3A)

// Neutral daylight surfaces (crisp warm ivory-mist canvas, pure white cards)
val BackgroundLight = Color(0xFFF4F7FA)
val OnBackgroundLight = Color(0xFF0F172A) // 16.60:1 AAA
val SurfaceLight = Color(0xFFF4F7FA)
val OnSurfaceLight = Color(0xFF0F172A)
val SurfaceVariantLight = Color(0xFFE2E8F0)
val OnSurfaceVariantLight = Color(0xFF475569) // 7.58:1 on white / 7.05:1 on canvas
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFEEF2F6)
val SurfaceContainerLight = Color(0xFFE7EDF3)
val SurfaceContainerHighLight = Color(0xFFDFE6EE)
val SurfaceContainerHighestLight = Color(0xFFD5DFEA)
val OutlineLight = Color(0xFF64748B) // 4.76:1 on white, 4.43:1 on canvas (interactive borders)
val OutlineVariantLight = Color(0xFFCBD5E1) // Decorative dividers only (1.48:1)
val ScrimLight = Color(0x660F172A) // 40% slate modal scrim

// Hero gradient stops (all verified AA/AAA with white text)
val HeroPrincipalStartLight = Color(0xFF005B52) // 8.02:1 AAA
val HeroPrincipalEndLight = Color(0xFF006E63) // 6.16:1 AA
val HeroTeacherStartLight = Color(0xFF046C4E) // 6.44:1 AA
val HeroTeacherEndLight = Color(0xFF006E63) // 6.16:1 AA
val HeroAccountantStartLight = Color(0xFF0B3D3A) // 12.05:1 AAA
val HeroAccountantEndLight = Color(0xFF005B52) // 8.02:1 AAA

// Error (4.83:1 button fill, 5.30:1 container)
val ErrorLight = Color(0xFFDC2626)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFFB91C1C)

// Semantic Status Colors — Light (WCAG AA/AAA verified)
val SuccessLight = Color(0xFF047857) // 5.48:1
val OnSuccessLight = Color(0xFFFFFFFF)
val SuccessContainerLight = Color(0xFFD1FAE5)
val OnSuccessContainerLight = Color(0xFF065F46) // 6.78:1

val WarningLight = Color(0xFFB45309) // 5.02:1
val OnWarningLight = Color(0xFFFFFFFF)
val WarningContainerLight = Color(0xFFFEF3C7)
val OnWarningContainerLight = Color(0xFF92400E) // 6.37:1

val InfoLight = Color(0xFF0369A1) // 5.93:1
val OnInfoLight = Color(0xFFFFFFFF)
val InfoContainerLight = Color(0xFFE0F2FE)
val OnInfoContainerLight = Color(0xFF0369A1) // 5.17:1

val RestrictedLight = Color(0xFF475569) // 7.58:1
val OnRestrictedLight = Color(0xFFFFFFFF)
val RestrictedContainerLight = Color(0xFFE2E8F0)
val OnRestrictedContainerLight = Color(0xFF334155)

// Four School Domains — Light
val DomainAcademicAccentLight = Color(0xFF2563EB) // 5.17:1 icon on white
val DomainAcademicTextLight = Color(0xFF1D4ED8) // 6.00:1 on soft container
val DomainAcademicSoftLight = Color(0xFFEBF3FF)
val DomainAcademicLipLight = Color(0xFF1D4ED8)

val DomainDailyAccentLight = Color(0xFF059669) // 3.77:1 icon/ring ONLY on white
val DomainDailyTextLight = Color(0xFF047857) // 5.05:1 on soft container, 5.48:1 fill w/ white
val DomainDailySoftLight = Color(0xFFE6FAF2)
val DomainDailyLipLight = Color(0xFF047857)

val DomainAdminFinAccentLight = Color(0xFFB45309) // 5.02:1 icon/fill on white
val DomainAdminFinTextLight = Color(0xFF92400E) // 6.49:1 on soft container
val DomainAdminFinSoftLight = Color(0xFFFEF4E0)
val DomainAdminFinLipLight = Color(0xFFB45309)

val DomainAnalyticsAccentLight = Color(0xFF7C3AED) // 5.70:1 on white / white text
val DomainAnalyticsTextLight = Color(0xFF6D28D9) // 6.16:1 on soft container
val DomainAnalyticsSoftLight = Color(0xFFF2ECFE)
val DomainAnalyticsLipLight = Color(0xFF6D28D9)

// -----------------------------------------------------------------------------
// DARK MODE — «ليلة دجلة»
// -----------------------------------------------------------------------------
val TealPrimaryDark = Color(0xFF38E0CB) // 10.17:1 on card, 8.75:1 w/ OnPrimary
val OnTealPrimaryDark = Color(0xFF042F2E)
val TealContainerDark = Color(0xFF0C3F3A)
val OnTealContainerDark = Color(0xFFB8F5EC) // 9.68:1
val TealLipDark = Color(0xFF1FA394)

val SlateSecondaryDark = Color(0xFF7AB3FF) // 7.79:1 on card, 8.15:1 w/ OnSecondary
val OnSlateSecondaryDark = Color(0xFF0A192F)
val SlateContainerDark = Color(0xFF13264A)
val OnSlateContainerDark = Color(0xFFDBEAFE) // 12.26:1
val SecondaryLipDark = Color(0xFF3B82F6)

val BrassTertiaryDark = Color(0xFFFBBF24) // 10.08:1 on card, 9.24:1 w/ OnTertiary
val OnBrassTertiaryDark = Color(0xFF3B1D00)
val BrassContainerDark = Color(0xFF3D2907)
val OnBrassContainerDark = Color(0xFFFEF3C7) // 12.42:1

val BackgroundDark = Color(0xFF0B1220)
val OnBackgroundDark = Color(0xFFE6EEF8) // 16.00:1 AAA
val SurfaceDark = Color(0xFF0B1220)
val OnSurfaceDark = Color(0xFFE6EEF8)
val SurfaceVariantDark = Color(0xFF25324A)
val OnSurfaceVariantDark = Color(0xFF9BB0C9) // 7.57:1 on card
val SurfaceContainerLowestDark = Color(0xFF070D17)
val SurfaceContainerLowDark = Color(0xFF0F182A)
val SurfaceContainerDark = Color(0xFF131D31) // Primary card surface (14.39:1 AAA)
val SurfaceContainerHighDark = Color(0xFF1A2740) // Elevated surface (12.75:1 AAA)
val SurfaceContainerHighestDark = Color(0xFF243350)
val OutlineDark = Color(0xFF5C779E) // 3.68:1 on card, 4.71:1 w/ #6481AC on canvas
val OutlineVariantDark = Color(0xFF253657) // Decorative dividers only
val ScrimDark = Color(0x99020617) // 60% deep midnight modal scrim

val HeroPrincipalStartDark = Color(0xFF0B3D3A)
val HeroPrincipalEndDark = Color(0xFF0F2B3F)
val HeroTeacherStartDark = Color(0xFF0D3D30)
val HeroTeacherEndDark = Color(0xFF0F2B3F)
val HeroAccountantStartDark = Color(0xFF092B29)
val HeroAccountantEndDark = Color(0xFF1C2333)

val ErrorDark = Color(0xFFFCA5A5) // 8.51:1 w/ OnError
val OnErrorDark = Color(0xFF450A0A)
val ErrorContainerDark = Color(0xFF451414)
val OnErrorContainerDark = Color(0xFFFCA5A5) // 8.12:1

// Semantic Status Colors — Dark (WCAG AAA verified)
val SuccessDark = Color(0xFF34D399) // 7.75:1 w/ OnSuccess
val OnSuccessDark = Color(0xFF052E16)
val SuccessContainerDark = Color(0xFF0D3326)
val OnSuccessContainerDark = Color(0xFF34D399) // 7.19:1

val WarningDark = Color(0xFFFBBF24) // 9.24:1 w/ OnWarning
val OnWarningDark = Color(0xFF3B1D00)
val WarningContainerDark = Color(0xFF3D2907)
val OnWarningContainerDark = Color(0xFFFBBF24) // 8.28:1

val InfoDark = Color(0xFF7DD3FC) // 8.32:1 w/ OnInfo
val OnInfoDark = Color(0xFF082F49)
val InfoContainerDark = Color(0xFF0C3147)
val OnInfoContainerDark = Color(0xFF7DD3FC) // 8.15:1

val RestrictedDark = Color(0xFFCBD5E1) // 8.66:1 on container
val OnRestrictedDark = Color(0xFF1E293B)
val RestrictedContainerDark = Color(0xFF25324A)
val OnRestrictedContainerDark = Color(0xFFCBD5E1)

// Four School Domains — Dark
val DomainAcademicAccentDark = Color(0xFF7AB3FF) // 6.92:1 AA on soft
val DomainAcademicTextDark = Color(0xFF7AB3FF)
val DomainAcademicSoftDark = Color(0xFF13264A)
val DomainAcademicLipDark = Color(0xFF3B82F6)

val DomainDailyAccentDark = Color(0xFF5EEAD4) // 9.35:1 AAA on soft
val DomainDailyTextDark = Color(0xFF5EEAD4)
val DomainDailySoftDark = Color(0xFF0D3326)
val DomainDailyLipDark = Color(0xFF14B8A6)

val DomainAdminFinAccentDark = Color(0xFFFCD34D) // 9.59:1 AAA on soft
val DomainAdminFinTextDark = Color(0xFFFCD34D)
val DomainAdminFinSoftDark = Color(0xFF3D2907)
val DomainAdminFinLipDark = Color(0xFFD97706)

val DomainAnalyticsAccentDark = Color(0xFFC4B5FD) // 8.40:1 AAA on soft
val DomainAnalyticsTextDark = Color(0xFFC4B5FD)
val DomainAnalyticsSoftDark = Color(0xFF2A1A4D)
val DomainAnalyticsLipDark = Color(0xFF8B5CF6)

// -----------------------------------------------------------------------------
// CALM MODE — Desaturated Institutional Variants (all AA/AAA verified)
// -----------------------------------------------------------------------------
val CalmPrimaryLight = Color(0xFF2F6660) // 6.58:1 w/ white
val CalmPrimaryContainerLight = Color(0xFFDDE9E7)
val CalmOnPrimaryContainerLight = Color(0xFF173633) // 10.47:1
val CalmSecondaryLight = Color(0xFF3B5570) // 7.72:1 w/ white

val CalmSuccessLight = Color(0xFF2E644C) // 6.90:1 w/ white, 5.65:1 on cont
val CalmSuccessContainerLight = Color(0xFFDDECE5)
val CalmWarningLight = Color(0xFF7A541C) // 6.75:1 w/ white, 5.75:1 on cont
val CalmWarningContainerLight = Color(0xFFF4ECDF)
val CalmErrorLight = Color(0xFF8E3737) // 7.63:1 w/ white, 6.26:1 on cont
val CalmErrorContainerLight = Color(0xFFF5E5E5)
val CalmInfoLight = Color(0xFF2F5C78) // 7.18:1 w/ white, 5.92:1 on cont
val CalmInfoContainerLight = Color(0xFFDFEBF2)

val CalmDomainAcademicAccentLight = Color(0xFF315482) // 6.61:1 on soft
val CalmDomainAcademicSoftLight = Color(0xFFE8EEF5)
val CalmDomainDailyAccentLight = Color(0xFF2E644C) // 5.92:1 on soft
val CalmDomainDailySoftLight = Color(0xFFE6F0EB)
val CalmDomainAdminFinAccentLight = Color(0xFF7A541C) // 5.84:1 on soft
val CalmDomainAdminFinSoftLight = Color(0xFFF4EEE3)
val CalmDomainAnalyticsAccentLight = Color(0xFF5A4A7C) // 6.61:1 on soft
val CalmDomainAnalyticsSoftLight = Color(0xFFEFEBF5)

val CalmPrimaryDark = Color(0xFF8CBDB6) // 7.86:1 w/ OnPrimary
val CalmOnPrimaryDark = Color(0xFF0E2321)
val CalmPrimaryContainerDark = Color(0xFF1E3835)
val CalmOnPrimaryContainerDark = Color(0xFFD5E8E5) // 9.87:1

val CalmSuccessDark = Color(0xFF97C9B4) // 7.77:1 on cont
val CalmSuccessContainerDark = Color(0xFF182E26)
val CalmWarningDark = Color(0xFFDCC296) // 8.63:1 on cont
val CalmWarningContainerDark = Color(0xFF2F261A)
val CalmErrorDark = Color(0xFFDFAAAA) // 7.56:1 on cont
val CalmErrorContainerDark = Color(0xFF381F1F)
val CalmInfoDark = Color(0xFFA0C4DC) // 7.91:1 on cont
val CalmInfoContainerDark = Color(0xFF192B38)

val CalmDomainAcademicAccentDark = Color(0xFFA2BCE0) // 7.56:1 on soft
val CalmDomainAcademicSoftDark = Color(0xFF1C293B)
val CalmDomainDailyAccentDark = Color(0xFF97C9B4) // 7.77:1 on soft
val CalmDomainDailySoftDark = Color(0xFF182E26)
val CalmDomainAdminFinAccentDark = Color(0xFFDCC296) // 8.63:1 on soft
val CalmDomainAdminFinSoftDark = Color(0xFF2F261A)
val CalmDomainAnalyticsAccentDark = Color(0xFFBFB1DC) // 7.85:1 on soft
val CalmDomainAnalyticsSoftDark = Color(0xFF262036)
