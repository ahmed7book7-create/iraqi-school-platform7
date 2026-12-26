package com.iraqischool.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.iraqischool.platform.local.session.LocalUiPreferencesManager
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.InstitutionalSealBadge
import com.iraqischool.platform.ui.components.InstitutionalSealTone
import com.iraqischool.platform.ui.components.JourneyStep
import com.iraqischool.platform.ui.components.JourneyStepStatus
import com.iraqischool.platform.ui.components.JourneyStepper
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.TactileActionButton
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.BackgroundDark
import com.iraqischool.platform.ui.theme.BackgroundLight
import com.iraqischool.platform.ui.theme.BrassContainerLight
import com.iraqischool.platform.ui.theme.BrassTertiaryLight
import com.iraqischool.platform.ui.theme.CalmDarkDomainColors
import com.iraqischool.platform.ui.theme.CalmDarkSemanticStatusColors
import com.iraqischool.platform.ui.theme.CalmLightDomainColors
import com.iraqischool.platform.ui.theme.CalmLightSemanticStatusColors
import com.iraqischool.platform.ui.theme.CalmOnPrimaryContainerDark
import com.iraqischool.platform.ui.theme.CalmOnPrimaryContainerLight
import com.iraqischool.platform.ui.theme.CalmOnPrimaryDark
import com.iraqischool.platform.ui.theme.CalmPrimaryContainerDark
import com.iraqischool.platform.ui.theme.CalmPrimaryContainerLight
import com.iraqischool.platform.ui.theme.CalmPrimaryDark
import com.iraqischool.platform.ui.theme.CalmPrimaryLight
import com.iraqischool.platform.ui.theme.DarkDomainColors
import com.iraqischool.platform.ui.theme.DarkSemanticStatusColors
import com.iraqischool.platform.ui.theme.GoldDecorativeFill
import com.iraqischool.platform.ui.theme.GoldIconLight
import com.iraqischool.platform.ui.theme.HeroAccountantStartLight
import com.iraqischool.platform.ui.theme.HeroPrincipalEndLight
import com.iraqischool.platform.ui.theme.HeroPrincipalStartLight
import com.iraqischool.platform.ui.theme.HeroTeacherStartLight
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import com.iraqischool.platform.ui.theme.LightDomainColors
import com.iraqischool.platform.ui.theme.LightSemanticStatusColors
import com.iraqischool.platform.ui.theme.MotionTokens
import com.iraqischool.platform.ui.theme.OnBackgroundDark
import com.iraqischool.platform.ui.theme.OnBackgroundLight
import com.iraqischool.platform.ui.theme.OnSlateContainerDark
import com.iraqischool.platform.ui.theme.OnSlateContainerLight
import com.iraqischool.platform.ui.theme.OnSlateSecondaryDark
import com.iraqischool.platform.ui.theme.OnSlateSecondaryLight
import com.iraqischool.platform.ui.theme.OnSurfaceVariantDark
import com.iraqischool.platform.ui.theme.OnSurfaceVariantLight
import com.iraqischool.platform.ui.theme.OutlineDark
import com.iraqischool.platform.ui.theme.OutlineLight
import com.iraqischool.platform.ui.theme.SlateContainerDark
import com.iraqischool.platform.ui.theme.SlateContainerLight
import com.iraqischool.platform.ui.theme.SlateSecondaryDark
import com.iraqischool.platform.ui.theme.SlateSecondaryLight
import com.iraqischool.platform.ui.theme.SurfaceContainerDark
import com.iraqischool.platform.ui.theme.SurfaceContainerLowestLight
import com.iraqischool.platform.ui.theme.TactileTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P14DesignFoundationTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
  }

  @Test
  fun `Rev2 Light, Dark, Calm, domain, hero, and gold color pairs pass WCAG 2_1`() {
    val aaTextPairs = listOf(
      // Light core & hero
      "L: OnBackground/Background" to (OnBackgroundLight to BackgroundLight),
      "L: OnSurfaceVariant/Card" to (OnSurfaceVariantLight to SurfaceContainerLowestLight),
      "L: Secondary/OnSecondary" to (SlateSecondaryLight to OnSlateSecondaryLight),
      "L: SecCont/OnSecCont" to (SlateContainerLight to OnSlateContainerLight),
      "L: GoldText/GoldCont" to (BrassTertiaryLight to BrassContainerLight),
      "L: GoldText/White" to (BrassTertiaryLight to Color.White),
      "L: GoldIcon/White" to (GoldIconLight to Color.White),
      "L: White/HeroPrincipalStart" to (Color.White to HeroPrincipalStartLight),
      "L: White/HeroPrincipalEnd" to (Color.White to HeroPrincipalEndLight),
      "L: White/HeroTeacherStart" to (Color.White to HeroTeacherStartLight),
      "L: White/HeroAccountantStart" to (Color.White to HeroAccountantStartLight),
      // Light 4 domains
      "L: D1 Academic" to (LightDomainColors.academicSchool.text to LightDomainColors.academicSchool.softContainer),
      "L: D2 Daily" to (LightDomainColors.dailyFollowup.text to LightDomainColors.dailyFollowup.softContainer),
      "L: D3 AdminFin" to (LightDomainColors.adminFinance.text to LightDomainColors.adminFinance.softContainer),
      "L: D4 Analytics" to (LightDomainColors.oversightAnalytics.text to LightDomainColors.oversightAnalytics.softContainer),
      // Dark core & 4 domains
      "D: OnBackground/Background" to (OnBackgroundDark to BackgroundDark),
      "D: OnSurfaceVariant/Card" to (OnSurfaceVariantDark to SurfaceContainerDark),
      "D: Secondary/OnSecondary" to (SlateSecondaryDark to OnSlateSecondaryDark),
      "D: SecCont/OnSecCont" to (SlateContainerDark to OnSlateContainerDark),
      "D: D1 Academic" to (DarkDomainColors.academicSchool.text to DarkDomainColors.academicSchool.softContainer),
      "D: D2 Daily" to (DarkDomainColors.dailyFollowup.text to DarkDomainColors.dailyFollowup.softContainer),
      "D: D3 AdminFin" to (DarkDomainColors.adminFinance.text to DarkDomainColors.adminFinance.softContainer),
      "D: D4 Analytics" to (DarkDomainColors.oversightAnalytics.text to DarkDomainColors.oversightAnalytics.softContainer),
      // Calm Light & Dark
      "CalmL: Primary/White" to (CalmPrimaryLight to Color.White),
      "CalmL: PriCont/OnPriCont" to (CalmPrimaryContainerLight to CalmOnPrimaryContainerLight),
      "CalmL: Success" to (CalmLightSemanticStatusColors.onSuccessContainer to CalmLightSemanticStatusColors.successContainer),
      "CalmL: Warning" to (CalmLightSemanticStatusColors.onWarningContainer to CalmLightSemanticStatusColors.warningContainer),
      "CalmL: Error" to (CalmLightSemanticStatusColors.onErrorContainer to CalmLightSemanticStatusColors.errorContainer),
      "CalmL: Info" to (CalmLightSemanticStatusColors.onInfoContainer to CalmLightSemanticStatusColors.infoContainer),
      "CalmL: D1" to (CalmLightDomainColors.academicSchool.text to CalmLightDomainColors.academicSchool.softContainer),
      "CalmL: D2" to (CalmLightDomainColors.dailyFollowup.text to CalmLightDomainColors.dailyFollowup.softContainer),
      "CalmL: D3" to (CalmLightDomainColors.adminFinance.text to CalmLightDomainColors.adminFinance.softContainer),
      "CalmL: D4" to (CalmLightDomainColors.oversightAnalytics.text to CalmLightDomainColors.oversightAnalytics.softContainer),
      "CalmD: Primary/OnPrimary" to (CalmPrimaryDark to CalmOnPrimaryDark),
      "CalmD: PriCont/OnPriCont" to (CalmPrimaryContainerDark to CalmOnPrimaryContainerDark),
      "CalmD: Success" to (CalmDarkSemanticStatusColors.onSuccessContainer to CalmDarkSemanticStatusColors.successContainer),
      "CalmD: Warning" to (CalmDarkSemanticStatusColors.onWarningContainer to CalmDarkSemanticStatusColors.warningContainer),
      "CalmD: Error" to (CalmDarkSemanticStatusColors.onErrorContainer to CalmDarkSemanticStatusColors.errorContainer),
      "CalmD: Info" to (CalmDarkSemanticStatusColors.onInfoContainer to CalmDarkSemanticStatusColors.infoContainer),
      "CalmD: D1" to (CalmDarkDomainColors.academicSchool.text to CalmDarkDomainColors.academicSchool.softContainer),
      "CalmD: D2" to (CalmDarkDomainColors.dailyFollowup.text to CalmDarkDomainColors.dailyFollowup.softContainer),
      "CalmD: D3" to (CalmDarkDomainColors.adminFinance.text to CalmDarkDomainColors.adminFinance.softContainer),
      "CalmD: D4" to (CalmDarkDomainColors.oversightAnalytics.text to CalmDarkDomainColors.oversightAnalytics.softContainer),
    )

    aaTextPairs.forEach { (name, pair) ->
      val ratio = contrastRatio(pair.first, pair.second)
      assertTrue("$name contrast $ratio must be >= 4.5", ratio >= 4.5f)
    }

    // Non-text borders & decorative gold bar on dark hero
    assertTrue(contrastRatio(OutlineLight, SurfaceContainerLowestLight) >= 3.0f)
    assertTrue(contrastRatio(OutlineDark, SurfaceContainerDark) >= 3.0f)
    assertTrue(contrastRatio(GoldDecorativeFill, HeroAccountantStartLight) >= 3.0f)
    assertTrue(LightSemanticStatusColors.success != DarkSemanticStatusColors.success)
    assertEquals(120, MotionTokens.pressDurationMs)
    assertEquals(0.dp, TactileTokens.calmLipHeight)
  }

  @Test
  fun `Calm Mode persists in DataStore across fresh manager instances`() = runBlocking {
    val file = File(tempFolder.root, "ui_prefs_persist.preferences_pb")
    val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
      val ds1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { file })
      val prefs1 = LocalUiPreferencesManager(ds1)
      assertFalse(prefs1.isCalmModeEnabled())
      prefs1.setCalmModeEnabled(true)
      assertTrue(prefs1.isCalmModeEnabled())
    } finally {
      scope1.cancel()
    }

    val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
      val ds2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { file })
      val prefs2 = LocalUiPreferencesManager(ds2)
      assertTrue("Calm Mode must survive restart", prefs2.isCalmModeEnabled())
      prefs2.setCalmModeEnabled(false)
      assertFalse(prefs2.isCalmModeEnabled())
    } finally {
      scope2.cancel()
    }
  }

  @Test
  fun `ProgressRing renders em dash for zero or null denominator and exact percent for real ratio`() {
    var numerator by mutableStateOf<Double?>(null)
    var denominator by mutableStateOf<Double?>(0.0)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(reduceMotion = true) {
          ProgressRing(
            numerator = numerator,
            denominator = denominator,
            modifier = Modifier.testTag("test_ring"),
          )
        }
      }
    }

    composeRule.onNodeWithText("—").assertIsDisplayed()

    composeRule.runOnIdle {
      numerator = 3.0
      denominator = 6.0
    }
    composeRule.onNodeWithText("50%").assertIsDisplayed()

    // Clamp > 100% safely without crash or overflow
    composeRule.runOnIdle {
      numerator = 12.0
      denominator = 10.0
    }
    composeRule.onNodeWithText("100%").assertIsDisplayed()
  }

  @Test
  fun `InstitutionalSealBadge hides when ineligible and displays when eligible`() {
    var eligible by mutableStateOf(false)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          InstitutionalSealBadge(
            title = "اكتمال رصد حضور اليوم",
            evidenceSummary = "تم رصد جميع الطلاب النشطين.",
            isEligible = eligible,
            tone = InstitutionalSealTone.GOLD,
            icon = Icons.Outlined.Verified,
          )
        }
      }
    }

    composeRule.onNodeWithTag("institutional_seal_badge").assertDoesNotExist()

    composeRule.runOnIdle { eligible = true }
    composeRule.onNodeWithTag("institutional_seal_badge").assertIsDisplayed()
    composeRule.onNodeWithText("اكتمال رصد حضور اليوم").assertIsDisplayed()
  }

  @Test
  fun `all gamified components render cleanly across Light, Dark, Calm Mode, RTL, 2x fontScale, and 48dp targets`() {
    var darkMode by mutableStateOf(false)
    var calmMode by mutableStateOf(false)
    var fontScale by mutableStateOf(1.0f)
    var emptyClicks = 0
    var btnClicks = 0

    composeRule.setContent {
      val currentDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(currentDensity.density, fontScale = fontScale),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = darkMode, calmMode = calmMode) {
          val domains = IraqiThemeTokens.domainColors
          Column(
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            DomainSectionHeader(
              title = "المتابعة اليومية والتقويم",
              subtitle = "ألوان المجال الثاني المعتمدة",
              icon = Icons.Outlined.EventAvailable,
              domainPalette = domains.dailyFollowup,
              trailingCountLabel = "3 أقسام",
            )
            DomainIconBadge(
              icon = Icons.Outlined.School,
              domainPalette = domains.academicSchool,
              contentDescription = "الشؤون الأكاديمية",
            )
            DomainIconBadge(
              icon = Icons.Outlined.Analytics,
              domainPalette = domains.oversightAnalytics,
              contentDescription = "الرقابة والتحليلات",
            )
            TactileCard(
              onClick = { btnClicks++ },
              modifier = Modifier.testTag("tactile_test_card"),
            ) {
              Text("بطاقة ملموسة تجريبية")
            }
            TactileActionButton(
              label = "تأكيد الإجراء",
              onClick = { btnClicks++ },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tactile_test_button"),
            )
            TactileActionButton(
              label = "جارٍ الحفظ",
              isLoading = true,
              onClick = { btnClicks++ },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("tactile_loading_button"),
            )
            JourneyStepper(
              steps = listOf(
                JourneyStep("s1", "مسودة", JourneyStepStatus.COMPLETED),
                JourneyStep("s2", "مراجعة", JourneyStepStatus.CURRENT),
                JourneyStep("s3", "اعتماد", JourneyStepStatus.PENDING),
                JourneyStep("s4", "موقف", JourneyStepStatus.BLOCKED),
              ),
            )
            GamifiedEmptyState(
              title = "لا توجد سجلات",
              description = "ابدأ بإضافة أول سجل لهذا اليوم.",
              domainPalette = domains.dailyFollowup,
              actionLabel = "إضافة سجل",
              onActionClick = { emptyClicks++ },
            )
          }
        }
      }
    }

    // Verify 48dp minimum touch targets and zero layout shift during tactile press.
    composeRule.onNodeWithTag("tactile_test_card").performScrollTo().assertHeightIsAtLeast(AppComponentSizes.minTouchTarget)
    composeRule.onNodeWithTag("tactile_test_button").performScrollTo().assertHeightIsAtLeast(AppComponentSizes.buttonMinHeight)
    composeRule.onNodeWithTag("tactile_loading_button").performScrollTo().assertIsNotEnabled()

    val boundsBefore = composeRule.onNodeWithTag("tactile_test_button").getUnclippedBoundsInRoot()
    composeRule.onNodeWithTag("tactile_test_button").performTouchInput { down(center) }
    composeRule.waitForIdle()
    val boundsPressed = composeRule.onNodeWithTag("tactile_test_button").getUnclippedBoundsInRoot()
    composeRule.onNodeWithTag("tactile_test_button").performTouchInput { up() }
    assertTrue(
      "Layout bounds height must stay stable during graphicsLayer press",
      abs(boundsBefore.height.value - boundsPressed.height.value) <= 1f,
    )
    assertTrue(
      "Layout bounds width must stay stable during graphicsLayer press",
      abs(boundsBefore.width.value - boundsPressed.width.value) <= 1f,
    )

    // Verify stepper & empty CTA
    composeRule.onNodeWithTag("journey_step_s1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("journey_step_s4").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("gamified_empty_state_action").performScrollTo().performClick()
    assertEquals(1, emptyClicks)

    // Toggle Dark + Calm + 2.0x font scale and ensure clean rendering without crashes.
    composeRule.runOnIdle {
      darkMode = true
      calmMode = true
      fontScale = 2.0f
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("المتابعة اليومية والتقويم").performScrollTo().assertIsDisplayed()
  }
}
