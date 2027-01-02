package com.iraqischool.platform.local.ui.students

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import kotlinx.coroutines.launch

/**
 * Strictly read-only Unified Student Academic Profile screen (Phase 3 / C4.5).
 *
 * Displays only the 5 approved cards authorized for the viewer's role:
 * - No charts, no fabricated GPA, no edit controls, no share/export actions.
 * - Academic year selector is shown strictly for PRINCIPAL, VICE_PRINCIPAL, and ADMIN_STAFF.
 * - Financial statement shortcut is strictly gated by RBAC (`FINANCIAL_MANAGEMENT` VIEW) and
 *   school type policy (`PRIVATE` or legacy tuition history).
 */
@Composable
fun StudentAcademicProfileScreen(
  state: StudentAcademicProfileUiState,
  onSelectAcademicYear: (String) -> Unit,
  onBackClick: () -> Unit,
  onOpenFinancialStatement: ((studentId: String) -> Unit)? = null,
) {
  BackHandler(onBack = onBackClick)
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = {
      PlatformTopBar(
        title = "الملف الأكاديمي للطالب",
        onBackClick = onBackClick,
      )
    },
  ) { padding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .testTag("student_academic_profile_list"),
        contentPadding = PaddingValues(
          start = AppSpacing.screenHorizontal,
          end = AppSpacing.screenHorizontal,
          top = AppSpacing.sm,
          bottom = AppSpacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {

        when (state) {
          StudentAcademicProfileUiState.Loading -> {
            item { StandardLoadingState(message = "جارٍ تحميل الملف الأكاديمي للطالب…") }
          }

          is StudentAcademicProfileUiState.Denied -> {
            item {
              ProfileStatusMessageCard(
                title = "تم رفض الوصول",
                message = state.reasonAr,
                isError = true,
                testTag = "profile_state_denied",
              )
            }
          }

          is StudentAcademicProfileUiState.NotFound -> {
            item {
              ProfileStatusMessageCard(
                title = "السجل غير متوفر",
                message = state.reasonAr,
                isError = false,
                testTag = "profile_state_not_found",
              )
            }
          }

          is StudentAcademicProfileUiState.Conflict -> {
            item {
              ProfileStatusMessageCard(
                title = "تعارض في ملكية المواد (${state.conflictCount})",
                message = state.reasonAr,
                isError = true,
                testTag = "profile_state_conflict",
              )
            }
          }

          is StudentAcademicProfileUiState.Error -> {
            item {
              ProfileStatusMessageCard(
                title = "تعذّر تحميل الملف",
                message = state.messageAr,
                isError = true,
                testTag = "profile_state_error",
              )
            }
          }

          is StudentAcademicProfileUiState.Ready -> {
            val snapshot = state.snapshot
            val showYearSelector = state.canSelectAcademicYear && state.availableYears.size > 1
            val sectionAnchors = buildList {
              var idx = if (showYearSelector) 2 else 1 // account for nav strip + optional year selector
              add("الهوية" to idx++)
              if (state.canOpenFinancialStatement && onOpenFinancialStatement != null) idx++
              if (snapshot.officialMetrics != null) add("المؤشرات والحضور" to idx++)
              if (snapshot.viewerRole != SchoolRole.ADMIN_STAFF) add("المواد" to idx++)
              if (snapshot.derivedIndicators != null) add("التحليل" to idx++)
              add("السجل" to idx)
            }

            if (showYearSelector) {
              item(key = "year_selector") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                  Text(
                    text = "العام الدراسي",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  LazyRow(
                    modifier = Modifier.fillMaxWidth().testTag("profile_year_selector"),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                  ) {
                    items(state.availableYears, key = { it.id }) { year ->
                      StandardFilterChip(
                        label = if (year.isCurrent) "${year.label} (الحالي)" else year.label,
                        selected = year.id == state.selectedYearId,
                        onClick = { onSelectAcademicYear(year.id) },
                        modifier = Modifier.testTag("profile_year_chip_${year.id}"),
                      )
                    }
                  }
                }
              }
            }

            if (sectionAnchors.size > 1) {
              item(key = "section_quick_nav") {
                LazyRow(
                  modifier = Modifier.fillMaxWidth().testTag("profile_section_nav"),
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                  items(sectionAnchors, key = { it.first }) { (label, targetIndex) ->
                    StandardFilterChip(
                      label = label,
                      selected = false,
                      onClick = {
                        coroutineScope.launch { listState.animateScrollToItem(targetIndex) }
                      },
                    )
                  }
                }
              }
            }

            // Card 1: Basic identity + placement (+ sensitiveContact only if non-null)
            item(key = "card_identity") {
              IdentityAndPlacementCard(
                identity = snapshot.basicIdentity,
                sensitiveContact = snapshot.sensitiveContact,
                isHistoricalYear = snapshot.isHistoricalYear,
              )
            }

            if (state.canOpenFinancialStatement && onOpenFinancialStatement != null) {
              item(key = "card_financial_statement_link") {
                val finDomain = IraqiThemeTokens.domainColors.adminFinance
                Surface(
                  color = finDomain.softContainer.copy(alpha = 0.6f),
                  shape = RoundedCornerShape(AppRadii.card),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_open_financial_statement_card"),
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.AccountBalanceWallet,
                      contentDescription = null,
                      tint = finDomain.text,
                      modifier = Modifier.size(AppComponentSizes.iconLg),
                    )
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
                    ) {
                      Text(
                        text = "الكشف المالي للطالب",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Text(
                        text = "عرض الأقساط والخصومات والمدفوعات والمتبقي",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    FilledTonalButton(
                      onClick = { onOpenFinancialStatement(snapshot.basicIdentity.studentId) },
                      modifier = Modifier
                        .heightIn(min = AppComponentSizes.buttonMinHeight)
                        .testTag("profile_open_financial_statement_button"),
                    ) {
                      Text("عرض")
                    }
                  }
                }
              }
            }

            // Card 2: Official approved metrics & attendance (null / omitted for ADMIN_STAFF)
            snapshot.officialMetrics?.let { metrics ->
              item(key = "card_metrics") { OfficialApprovedMetricsCard(metrics = metrics) }
            }

            // Card 3: Subjects, grades & scoped classroom notes (omitted for ADMIN_STAFF)
            if (snapshot.viewerRole != SchoolRole.ADMIN_STAFF) {
              item(key = "card_subjects") { SubjectsAndNotesCard(entries = snapshot.subjectEntries) }
            }

            // Card 4: Derived analytical indicators (null / omitted for ADMIN_STAFF; non-official, no charts)
            snapshot.derivedIndicators?.let { indicators ->
              item(key = "card_indicators") { DerivedIndicatorsCard(indicators = indicators) }
            }

            // Card 5: Enrollment history & academic change log (current placement only for TEACHER)
            item(key = "card_history") {
              EnrollmentAndChangeLogCard(
                viewerRole = snapshot.viewerRole,
                enrollmentHistory = snapshot.enrollmentHistory,
                changeLogs = snapshot.changeLogs,
              )
            }
          }
        }

        item { Spacer(Modifier.height(8.dp)) }
      }
    }
  }
}

@Composable
private fun ProfileStatusMessageCard(
  title: String,
  message: String,
  isError: Boolean,
  testTag: String,
) {
  Surface(
    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    androidx.compose.foundation.layout.Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
