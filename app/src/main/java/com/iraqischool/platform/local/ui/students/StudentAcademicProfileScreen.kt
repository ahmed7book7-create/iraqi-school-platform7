package com.iraqischool.platform.local.ui.students

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.ui.screens.PersistentDemoDisclaimerBanner
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.StandardLoadingState

/**
 * Strictly read-only Unified Student Academic Profile screen (Phase 3 / C4.5).
 *
 * Displays only the 5 approved cards authorized for the viewer's role:
 * - No charts, no fabricated GPA, no edit controls, no share/export actions.
 * - Academic year selector is shown strictly for PRINCIPAL, VICE_PRINCIPAL, and ADMIN_STAFF.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentAcademicProfileScreen(
  state: StudentAcademicProfileUiState,
  onSelectAcademicYear: (String) -> Unit,
  onBackClick: () -> Unit,
) {
  BackHandler(onBack = onBackClick)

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
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .testTag("student_academic_profile_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item { PersistentDemoDisclaimerBanner(LocalSessionManager.LOCAL_MODE_DISCLOSURE_AR) }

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

            if (state.canSelectAcademicYear && state.availableYears.size > 1) {
              item {
                FlowRow(
                  modifier = Modifier.fillMaxWidth().testTag("profile_year_selector"),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  state.availableYears.forEach { year ->
                    FilterChip(
                      selected = year.id == state.selectedYearId,
                      onClick = { onSelectAcademicYear(year.id) },
                      label = {
                        Text(if (year.isCurrent) "${year.label} (الحالي)" else year.label)
                      },
                      modifier = Modifier.testTag("profile_year_chip_${year.id}"),
                    )
                  }
                }
              }
            }

            // Card 1: Basic identity + placement (+ sensitiveContact only if non-null)
            item {
              IdentityAndPlacementCard(
                identity = snapshot.basicIdentity,
                sensitiveContact = snapshot.sensitiveContact,
                isHistoricalYear = snapshot.isHistoricalYear,
              )
            }

            // Card 2: Official approved metrics & attendance (null / omitted for ADMIN_STAFF)
            snapshot.officialMetrics?.let { metrics ->
              item { OfficialApprovedMetricsCard(metrics = metrics) }
            }

            // Card 3: Subjects, grades & scoped classroom notes (omitted for ADMIN_STAFF)
            if (snapshot.viewerRole != SchoolRole.ADMIN_STAFF) {
              item { SubjectsAndNotesCard(entries = snapshot.subjectEntries) }
            }

            // Card 4: Derived analytical indicators (null / omitted for ADMIN_STAFF; non-official, no charts)
            snapshot.derivedIndicators?.let { indicators ->
              item { DerivedIndicatorsCard(indicators = indicators) }
            }

            // Card 5: Enrollment history & academic change log (current placement only for TEACHER)
            item {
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
