package com.iraqischool.platform

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardNavigationBarItem
import com.iraqischool.platform.ui.components.StandardNavigationRow
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.components.StandardSuccessFeedback
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppNumericTypography
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.CairoFontFamily
import com.iraqischool.platform.ui.theme.IbmPlexArabicFontFamily
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import com.iraqischool.platform.ui.theme.withTabularNums
import androidx.compose.material3.MaterialTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class C2DesignSystemFoundationTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `Cairo and IBM Plex Sans Arabic declare all 4 real static weights and tabular numerals`() {
    val expectedWeights = setOf(
      FontWeight.Normal,
      FontWeight.Medium,
      FontWeight.SemiBold,
      FontWeight.Bold,
    )
    val cairoWeights = (CairoFontFamily as FontListFontFamily).fonts.filterIsInstance<ResourceFont>().map { it.weight }.toSet()
    val ibmWeights = (IbmPlexArabicFontFamily as FontListFontFamily).fonts.filterIsInstance<ResourceFont>().map { it.weight }.toSet()

    assertEquals(expectedWeights, cairoWeights)
    assertEquals(expectedWeights, ibmWeights)
    assertEquals("tnum", AppNumericTypography.kpiLarge.fontFeatureSettings)
    assertEquals("tnum", AppNumericTypography.tableCell.fontFeatureSettings)
    assertEquals("tnum", AppNumericTypography.dateChip.fontFeatureSettings)
  }

  @Test
  fun `AppIcons uses explicit RTL-safe pagination chevrons and auto-mirrored back arrow`() {
    assertEquals(Icons.Outlined.ChevronRight, AppIcons.previousPeriod)
    assertEquals(Icons.Outlined.ChevronLeft, AppIcons.nextPeriod)
    assertTrue(AppIcons.back.autoMirror)
    assertTrue(AppIcons.forward.autoMirror)
  }

  @Test
  fun `UI disclosure and primary string resources omit demo wording while stating local non-server auth`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val disclosure = LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR
    assertFalse(disclosure.contains("تجريب"))
    assertTrue(disclosure.contains("محلي"))
    assertTrue(disclosure.contains("خادمية"))

    val welcomeSubtitle = context.getString(R.string.welcome_subtitle)
    val createSchoolTitle = context.getString(R.string.create_school_title)
    assertFalse(welcomeSubtitle.contains("تجريب"))
    assertFalse(createSchoolTitle.contains("تجريب"))
  }

  @Test
  fun `C2 components enforce 48dp touch targets and operate cleanly in RTL Light, Dark, and Calm modes`() {
    var darkMode by mutableStateOf(false)
    var calmMode by mutableStateOf(false)
    var fontScale by mutableStateOf(1.0f)
    var rowClicks = 0
    var selectedTab by mutableStateOf(0)
    var feedbackVisible by mutableStateOf(true)

    composeRule.setContent {
      val currentDensity = LocalDensity.current
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(currentDensity.density, fontScale = fontScale),
      ) {
        IraqiSchoolPlatformTheme(darkTheme = darkMode, calmMode = calmMode) {
          var query by remember { mutableStateOf("") }
          var filterActive by remember { mutableStateOf(false) }

          Column(
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            Text(
              text = "2026-12-27 • 94.5%",
              style = MaterialTheme.typography.titleMedium.withTabularNums(),
            )
            StandardSearchField(
              query = query,
              onQueryChange = { query = it },
              testTagPrefix = "c2_search",
            )
            StandardFilterChip(
              label = "نشط",
              selected = filterActive,
              countText = "12",
              leadingIcon = AppIcons.filter,
              onClick = { filterActive = !filterActive },
              modifier = Modifier.testTag("c2_filter_chip"),
            )
            StandardSuccessFeedback(
              message = "تم حفظ التغييرات بنجاح.",
              visible = feedbackVisible,
              onDismiss = { feedbackVisible = false },
            )
            StandardNavigationRow(
              title = "إعدادات المظهر",
              subtitle = "الوضع الداكن والوضع الهادئ",
              leadingIcon = AppIcons.settings,
              trailingBadge = "متاح",
              onClick = { rowClicks++ },
              modifier = Modifier.testTag("c2_nav_row"),
            )
            NavigationBar {
              StandardNavigationBarItem(
                label = "الرئيسية",
                icon = AppIcons.home,
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
              )
              StandardNavigationBarItem(
                label = "الأقسام",
                icon = AppIcons.modules,
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
              )
            }
          }
        }
      }
    }

    composeRule.onNodeWithTag("c2_search_input").performScrollTo().assertHeightIsAtLeast(AppComponentSizes.searchFieldMinHeight)
    composeRule.onNodeWithTag("c2_search_input").performTextInput("أحمد")
    composeRule.onNodeWithTag("c2_search_clear").performScrollTo().performClick()

    composeRule.onNodeWithTag("c2_filter_chip").performScrollTo().assertHeightIsAtLeast(AppComponentSizes.chipMinHeight)
    composeRule.onNodeWithTag("c2_filter_chip").performClick()

    composeRule.onNodeWithTag("standard_success_feedback").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("standard_success_dismiss").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("standard_success_feedback").assertDoesNotExist()

    composeRule.onNodeWithTag("c2_nav_row").performScrollTo().assertHeightIsAtLeast(AppComponentSizes.cardMinHeight)
    composeRule.onNodeWithTag("c2_nav_row").performClick()
    assertEquals(1, rowClicks)

    composeRule.runOnIdle {
      darkMode = true
      calmMode = true
      fontScale = 2.0f
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("إعدادات المظهر").performScrollTo().assertIsDisplayed()
  }
}
