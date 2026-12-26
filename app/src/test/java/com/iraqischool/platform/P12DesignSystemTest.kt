package com.iraqischool.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.ui.LocalAlertDialogRenderer
import com.iraqischool.platform.ui.components.StandardActionButton
import com.iraqischool.platform.ui.components.StandardConfirmDialog
import com.iraqischool.platform.ui.components.StandardDropdownField
import com.iraqischool.platform.ui.components.StandardEmptyState
import com.iraqischool.platform.ui.components.StandardErrorState
import com.iraqischool.platform.ui.components.StandardInfoCard
import com.iraqischool.platform.ui.components.StandardInputField
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardMetricCard
import com.iraqischool.platform.ui.components.StandardOutlinedButton
import com.iraqischool.platform.ui.components.StandardScreenHeader
import com.iraqischool.platform.ui.components.StandardSectionHeader
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppElevation
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppShapes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.BackgroundDark
import com.iraqischool.platform.ui.theme.BackgroundLight
import com.iraqischool.platform.ui.theme.CairoFontFamily
import com.iraqischool.platform.ui.theme.DarkSemanticStatusColors
import com.iraqischool.platform.ui.theme.IbmPlexArabicFontFamily
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme
import com.iraqischool.platform.ui.theme.LightSemanticStatusColors
import com.iraqischool.platform.ui.theme.OnBackgroundDark
import com.iraqischool.platform.ui.theme.OnBackgroundLight
import com.iraqischool.platform.ui.theme.OnTealContainerDark
import com.iraqischool.platform.ui.theme.OnTealContainerLight
import com.iraqischool.platform.ui.theme.OnTealPrimaryDark
import com.iraqischool.platform.ui.theme.OnTealPrimaryLight
import com.iraqischool.platform.ui.theme.OutlineDark
import com.iraqischool.platform.ui.theme.OutlineLight
import com.iraqischool.platform.ui.theme.TealContainerDark
import com.iraqischool.platform.ui.theme.TealContainerLight
import com.iraqischool.platform.ui.theme.TealPrimaryDark
import com.iraqischool.platform.ui.theme.TealPrimaryLight
import com.iraqischool.platform.ui.theme.Typography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P12DesignSystemTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
  }

  @Test
  fun `design tokens satisfy spacing, touch target, shape, and typography invariants`() {
    assertTrue(AppComponentSizes.minTouchTarget >= 48.dp)
    assertTrue(AppComponentSizes.buttonMinHeight >= 48.dp)
    assertEquals(0.dp, AppElevation.card)
    assertTrue(AppSpacing.xs < AppSpacing.sm)
    assertTrue(AppSpacing.sm < AppSpacing.md)
    assertTrue(AppSpacing.md < AppSpacing.lg)
    assertTrue(AppRadii.extraSmall < AppRadii.small)
    assertTrue(AppRadii.small < AppRadii.medium)
    assertTrue(AppRadii.medium < AppRadii.large)
    assertTrue(AppRadii.large < AppRadii.extraLarge)
    val density = Density(1f)
    assertEquals(AppRadii.extraSmall.value, AppShapes.extraSmall.topStart.toPx(Size.Unspecified, density), 0.01f)
    assertEquals(AppRadii.small.value, AppShapes.small.topStart.toPx(Size.Unspecified, density), 0.01f)
    assertEquals(AppRadii.medium.value, AppShapes.medium.topStart.toPx(Size.Unspecified, density), 0.01f)
    assertEquals(AppRadii.large.value, AppShapes.large.topStart.toPx(Size.Unspecified, density), 0.01f)
    assertEquals(AppRadii.extraLarge.value, AppShapes.extraLarge.topStart.toPx(Size.Unspecified, density), 0.01f)

    // Every Material 3 text style must reference our Arabic font families with readable sp sizes.
    val allStyles = listOf(
      Typography.displayLarge,
      Typography.displayMedium,
      Typography.displaySmall,
      Typography.headlineLarge,
      Typography.headlineMedium,
      Typography.headlineSmall,
      Typography.titleLarge,
      Typography.titleMedium,
      Typography.titleSmall,
      Typography.bodyLarge,
      Typography.bodyMedium,
      Typography.bodySmall,
      Typography.labelLarge,
      Typography.labelMedium,
      Typography.labelSmall,
    )
    allStyles.forEach { style ->
      assertTrue(
        "Unexpected font family on style $style",
        style.fontFamily == CairoFontFamily || style.fontFamily == IbmPlexArabicFontFamily,
      )
      assertTrue("Font size must be >= 11sp", style.fontSize.value >= 11f)
      assertTrue("Line height must exceed font size for Arabic legibility", style.lineHeight.value > style.fontSize.value)
    }
  }

  @Test
  fun `light and dark brand and semantic status colors meet WCAG AA contrast`() {
    val textPairs = listOf(
      "Light primary" to (TealPrimaryLight to OnTealPrimaryLight),
      "Light primaryContainer" to (TealContainerLight to OnTealContainerLight),
      "Light background" to (BackgroundLight to OnBackgroundLight),
      "Light success" to (LightSemanticStatusColors.success to LightSemanticStatusColors.onSuccess),
      "Light successContainer" to (LightSemanticStatusColors.successContainer to LightSemanticStatusColors.onSuccessContainer),
      "Light warning" to (LightSemanticStatusColors.warning to LightSemanticStatusColors.onWarning),
      "Light warningContainer" to (LightSemanticStatusColors.warningContainer to LightSemanticStatusColors.onWarningContainer),
      "Light info" to (LightSemanticStatusColors.info to LightSemanticStatusColors.onInfo),
      "Light infoContainer" to (LightSemanticStatusColors.infoContainer to LightSemanticStatusColors.onInfoContainer),
      "Light error" to (LightSemanticStatusColors.error to LightSemanticStatusColors.onError),
      "Light errorContainer" to (LightSemanticStatusColors.errorContainer to LightSemanticStatusColors.onErrorContainer),
      "Light restricted" to (LightSemanticStatusColors.restricted to LightSemanticStatusColors.onRestricted),
      "Light restrictedContainer" to (LightSemanticStatusColors.restrictedContainer to LightSemanticStatusColors.onRestrictedContainer),
      "Dark primary" to (TealPrimaryDark to OnTealPrimaryDark),
      "Dark primaryContainer" to (TealContainerDark to OnTealContainerDark),
      "Dark background" to (BackgroundDark to OnBackgroundDark),
      "Dark success" to (DarkSemanticStatusColors.success to DarkSemanticStatusColors.onSuccess),
      "Dark successContainer" to (DarkSemanticStatusColors.successContainer to DarkSemanticStatusColors.onSuccessContainer),
      "Dark warning" to (DarkSemanticStatusColors.warning to DarkSemanticStatusColors.onWarning),
      "Dark warningContainer" to (DarkSemanticStatusColors.warningContainer to DarkSemanticStatusColors.onWarningContainer),
      "Dark info" to (DarkSemanticStatusColors.info to DarkSemanticStatusColors.onInfo),
      "Dark infoContainer" to (DarkSemanticStatusColors.infoContainer to DarkSemanticStatusColors.onInfoContainer),
      "Dark error" to (DarkSemanticStatusColors.error to DarkSemanticStatusColors.onError),
      "Dark errorContainer" to (DarkSemanticStatusColors.errorContainer to DarkSemanticStatusColors.onErrorContainer),
      "Dark restricted" to (DarkSemanticStatusColors.restricted to DarkSemanticStatusColors.onRestricted),
      "Dark restrictedContainer" to (DarkSemanticStatusColors.restrictedContainer to DarkSemanticStatusColors.onRestrictedContainer),
    )
    textPairs.forEach { (name, pair) ->
      val ratio = contrastRatio(pair.first, pair.second)
      assertTrue("$name contrast $ratio must be >= 4.5", ratio >= 4.5f)
    }

    assertTrue(contrastRatio(OutlineLight, BackgroundLight) >= 3.0f)
    assertTrue(contrastRatio(OutlineDark, BackgroundDark) >= 3.0f)
  }

  @Test
  fun `shared components render cleanly in RTL under both Light and Dark themes`() {
    var actionClicks = 0
    var retried = false
    var useDark by mutableStateOf(false)

    composeRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(darkTheme = useDark) {
          var input by remember { mutableStateOf("") }
          var selected by remember { mutableStateOf("أولى متوسط") }
          Column(
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            StandardScreenHeader(
              title = "معاينة نظام التصميم",
              subtitle = "مكونات موحدة تدعم الوضعين الفاتح والداكن واتجاه RTL.",
              trailing = { StandardStatusBadge(label = "موثّق", tone = StatusTone.SUCCESS) },
            )
            StandardSectionHeader(title = "المؤشرات والحالات")
            StandardMetricCard(
              label = "مؤشر قياسي",
              value = "94%",
              supportingText = "مثال اختبار مكون",
              accentTone = StatusTone.INFO,
              emphasize = true,
            )
            StandardInfoCard {
              StatusTone.entries.forEach { tone ->
                StandardStatusBadge(label = "شارة_${tone.name}", tone = tone)
              }
            }
            StandardActionButton(
              label = "حفظ الإجراء",
              onClick = { actionClicks++ },
              modifier = Modifier.testTag("std_action_btn"),
            )
            StandardActionButton(
              label = "محفوظ",
              isLoading = true,
              onClick = { actionClicks++ },
              modifier = Modifier.testTag("std_loading_btn"),
            )
            StandardOutlinedButton(
              label = "إجراء ثانوي",
              onClick = {},
              modifier = Modifier.testTag("std_outlined_btn"),
            )
            StandardInputField(
              value = input,
              onValueChange = { input = it },
              label = "اسم الحقل",
              modifier = Modifier.testTag("std_input"),
            )
            StandardDropdownField(
              label = "الصف الدراسي",
              selectedLabel = selected,
              items = listOf("أولى متوسط", "ثاني متوسط"),
              itemLabel = { it },
              onSelect = { selected = it },
            )
            StandardEmptyState(title = "لا توجد سجلات", description = "حالة فراغ موحدة.")
            StandardErrorState(
              title = "تعذر التحميل",
              message = "حدث خطأ غير متوقع.",
              onRetry = { retried = true },
            )
            StandardLoadingState(message = "جارٍ تجهيز البيانات…")
          }
        }
      }
    }

    composeRule.onNodeWithText("معاينة نظام التصميم").assertIsDisplayed()
    composeRule.onNodeWithTag("std_action_btn").performScrollTo().performClick()
    assertEquals(1, actionClicks)
    composeRule.onNodeWithTag("std_loading_btn").performScrollTo().assertIsNotEnabled()
    composeRule.onNodeWithText("إعادة المحاولة").performScrollTo().performClick()
    assertTrue(retried)

    // Switch live to Dark theme and verify hierarchy renders without errors.
    composeRule.runOnIdle { useDark = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("جارٍ تجهيز البيانات…").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `StandardConfirmDialog enforces minimum reason length and respects isSaving lock`() {
    var confirmedReason: String? = null
    var saving by mutableStateOf(false)

    composeRule.setContent {
      CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAlertDialogRenderer provides { _, title, text, confirmButton, dismissButton ->
          Surface {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
              title()
              text()
              confirmButton()
              dismissButton()
            }
          }
        },
      ) {
        IraqiSchoolPlatformTheme {
          StandardConfirmDialog(
            title = "تأكيد الإلغاء",
            description = "يرجى توثيق السبب قبل الإلغاء.",
            confirmLabel = "تأكيد",
            requireReason = true,
            minReasonLength = 5,
            isSaving = saving,
            onDismiss = {},
            onConfirm = { confirmedReason = it },
          )
        }
      }
    }

    composeRule.onNodeWithTag("standard_confirm_reason_input").performTextInput("قصر")
    composeRule.onNodeWithTag("standard_confirm_button").performClick()
    composeRule.onNodeWithTag("dialog_error_message").assertIsDisplayed()
    assertEquals(null, confirmedReason)

    composeRule.onNodeWithTag("standard_confirm_reason_input").performTextInput(" سبب موثق كامل")
    composeRule.onNodeWithTag("standard_confirm_button").performClick()
    assertFalse(confirmedReason.isNullOrBlank())

    composeRule.runOnIdle { saving = true }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("standard_confirm_button").assertIsNotEnabled()
  }
}
