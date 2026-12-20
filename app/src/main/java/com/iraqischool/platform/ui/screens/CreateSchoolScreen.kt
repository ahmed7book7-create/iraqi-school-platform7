package com.iraqischool.platform.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.R
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.ui.CreateSchoolFormState
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.IraqiSchoolConstants
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateSchoolScreen(
  form: CreateSchoolFormState,
  verifiedEmail: String,
  onBackClick: () -> Unit,
  onGrantIdChange: (String) -> Unit,
  onVerifyGrantClick: () -> Unit,
  onSchoolNameChange: (String) -> Unit,
  onGovernorateChange: (String) -> Unit,
  onDistrictChange: (String) -> Unit,
  onStageTypeChange: (SchoolStageType) -> Unit,
  onSubmitClick: () -> Unit,
) {
  var govExpanded by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      PlatformTopBar(
        title = stringResource(R.string.create_school_title),
        onBackClick = onBackClick,
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 580.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SecurityNoticeCard(
          icon = Icons.Outlined.Key,
          text = "إنشاء المدرسة محصور بالحساب الموثّق ($verifiedEmail) الذي أُضيف مسبقاً إلى قائمة تصاريح Pilot Grant على الخادم.",
        )

        if (!form.errorMessage.isNullOrBlank()) {
          FeedbackBannerCard(
            banner = UserFeedbackBanner(form.errorMessage, FeedbackTone.ERROR),
          )
        }

        // Step 1: Verify Pilot Grant
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.large,
          border = BorderStroke(
            width = 1.dp,
            color = if (form.verifiedGrant != null) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.outlineVariant
            },
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SectionHeader(
              title = stringResource(R.string.create_school_step_grant),
              subtitle = "لن تُفتح خطوة بيانات المدرسة إلا بعد تأكيد الخادم بأن التصريح متاح ومطابق لحسابك.",
            )
            OutlinedTextField(
              value = form.grantIdInput,
              onValueChange = onGrantIdChange,
              label = { Text("معرّف تصريح Pilot Grant") },
              singleLine = true,
              enabled = !form.isVerifyingGrant && !form.isSubmitting,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("grant_id_input"),
            )
            OutlinedButton(
              onClick = onVerifyGrantClick,
              enabled = form.grantIdInput.isNotBlank() && !form.isVerifyingGrant && !form.isSubmitting,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("verify_grant_button"),
            ) {
              if (form.isVerifyingGrant) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text("جارٍ التحقق من الخادم…")
              } else {
                Text("التحقق من التصريح على الخادم")
              }
            }

            form.verifiedGrant?.let { grant ->
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("verified_grant_badge"),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "تم التحقق: التصريح متاح للاستخدام",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                      text = "المعرّف: ${grant.grantId}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                  grant.parsedStatus?.let {
                    RoleBadgePill(
                      label = it.arabicLabel(),
                      containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                      contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                  }
                }
              }
            }
          }
        }

        // Step 2: School Details (ONLY unlocked when grant verified from server!)
        val step2Enabled = form.verifiedGrant != null && !form.isSubmitting
        Surface(
          color = if (step2Enabled) {
            MaterialTheme.colorScheme.surfaceContainerLowest
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          },
          shape = MaterialTheme.shapes.large,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SectionHeader(
              title = stringResource(R.string.create_school_step_details),
              subtitle = if (step2Enabled) {
                "سيتم إنشاء المدرسة واستهلاك التصريح وتأسيس عضوية المدير بعملية ذرّية واحدة."
              } else {
                "مقفلة حتى تأكيد صلاحية تصريح Pilot Grant من الخادم."
              },
            )

            OutlinedTextField(
              value = form.schoolName,
              onValueChange = onSchoolNameChange,
              label = { Text("اسم المدرسة") },
              singleLine = true,
              enabled = step2Enabled,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("school_name_input"),
            )

            ExposedDropdownMenuBox(
              expanded = govExpanded && step2Enabled,
              onExpandedChange = { if (step2Enabled) govExpanded = !govExpanded },
            ) {
              OutlinedTextField(
                value = form.governorate,
                onValueChange = {},
                readOnly = true,
                enabled = step2Enabled,
                label = { Text("المحافظة") },
                trailingIcon = {
                  ExposedDropdownMenuDefaults.TrailingIcon(expanded = govExpanded)
                },
                modifier = Modifier
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                  .fillMaxWidth()
                  .testTag("school_governorate_dropdown"),
              )
              ExposedDropdownMenu(
                expanded = govExpanded && step2Enabled,
                onDismissRequest = { govExpanded = false },
              ) {
                IraqiSchoolConstants.GOVERNORATES.forEach { gov ->
                  DropdownMenuItem(
                    text = { Text(gov) },
                    onClick = {
                      onGovernorateChange(gov)
                      govExpanded = false
                    },
                  )
                }
              }
            }

            OutlinedTextField(
              value = form.district,
              onValueChange = onDistrictChange,
              label = { Text("القضاء أو المنطقة (اختياري)") },
              singleLine = true,
              enabled = step2Enabled,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("school_district_input"),
            )

            Text(
              text = "نوع المرحلة الدراسية",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              SchoolStageType.entries.forEach { stage ->
                FilterChip(
                  selected = form.stageType == stage,
                  enabled = step2Enabled,
                  onClick = { onStageTypeChange(stage) },
                  label = { Text(stage.arabicLabel()) },
                )
              }
            }

            Spacer(Modifier.height(4.dp))

            Button(
              onClick = onSubmitClick,
              enabled = step2Enabled && form.schoolName.trim().length >= 2,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("submit_create_school_button"),
            ) {
              if (form.isSubmitting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(10.dp))
                Text("جارٍ الإنشاء الذرّي على الخادم…")
              } else {
                Icon(
                  imageVector = Icons.Outlined.School,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("إنشاء المدرسة وتأسيس العضوية")
              }
            }
          }
        }

        Spacer(Modifier.height(16.dp))
      }
    }
  }
}
