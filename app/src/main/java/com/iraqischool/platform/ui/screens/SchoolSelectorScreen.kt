package com.iraqischool.platform.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.R
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.model.UserSchoolLink
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

@Composable
fun SchoolSelectorScreen(
  identity: VerifiedGoogleIdentity,
  discoveryLinks: List<UserSchoolLink>,
  isLoadingSchools: Boolean,
  isVerifyingMembership: Boolean,
  isSigningOut: Boolean,
  manualSchoolIdInput: String,
  banner: UserFeedbackBanner?,
  onRefreshClick: () -> Unit,
  onSelectSchoolClick: (String) -> Unit,
  onManualSchoolIdChange: (String) -> Unit,
  onCreateSchoolClick: () -> Unit,
  onAcceptInviteClick: () -> Unit,
  onSignOutClick: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      PlatformTopBar(
        title = stringResource(R.string.school_selector_title),
        actions = {
          IconButton(
            onClick = onRefreshClick,
            enabled = !isLoadingSchools && !isVerifyingMembership,
            modifier = Modifier.testTag("refresh_schools_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.cd_refresh),
              modifier = Modifier.size(22.dp),
            )
          }
          IconButton(
            onClick = onSignOutClick,
            enabled = !isSigningOut,
            modifier = Modifier.testTag("sign_out_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.Logout,
              contentDescription = stringResource(R.string.cd_sign_out),
              modifier = Modifier.size(22.dp),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Signed-in verified identity card
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = identity.displayName,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = identity.normalizedEmail,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              RoleBadgePill(label = "بريد موثّق")
            }
          }
        }

        if (isVerifyingMembership || isLoadingSchools) {
          item {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }
        }

        item {
          FeedbackBannerCard(
            banner = banner,
            onDismiss = onDismissBanner,
          )
        }

        item {
          SecurityNoticeCard(text = stringResource(R.string.school_selector_subtitle))
        }

        // Primary onboarding actions
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onCreateSchoolClick,
              enabled = !isVerifyingMembership,
              modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("go_create_school_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AddBusiness,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "إنشاء مدرسة",
                style = MaterialTheme.typography.labelLarge,
              )
            }
            OutlinedButton(
              onClick = onAcceptInviteClick,
              enabled = !isVerifyingMembership,
              modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("go_accept_invite_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.MailOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "قبول دعوة",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        item {
          SectionHeader(
            title = "المدارس المسجلة في فهرسك",
            subtitle = "يُتحقَّق من عضويتك الفعلية من الخادم عند اختيار أي مدرسة.",
          )
        }

        if (discoveryLinks.isEmpty() && !isLoadingSchools) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              shape = MaterialTheme.shapes.large,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.School,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(36.dp),
                )
                Text(
                  text = stringResource(R.string.school_selector_empty),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        } else {
          items(discoveryLinks, key = { it.schoolId.ifBlank { it.docSchoolId } }) { link ->
            val targetId = link.schoolId.ifBlank { link.docSchoolId }
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isVerifyingMembership) {
                  onSelectSchoolClick(targetId)
                }
                .testTag("school_link_card_$targetId"),
            ) {
              Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = MaterialTheme.shapes.medium,
                  modifier = Modifier.size(44.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Outlined.School,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.size(22.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = link.schoolName.ifBlank { targetId },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    link.parsedRole?.let {
                      RoleBadgePill(
                        label = "مؤشر الفهرس: ${it.arabicLabel()}",
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
                  contentDescription = "تحقق ودخول",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        item {
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          SectionHeader(
            title = stringResource(R.string.action_verify_school_id),
            subtitle = "إذا لم يظهر اسم المدرسة في فهرسك، أدخل معرّفها للتحقق من عضويتك مباشرة على الخادم.",
          )
        }

        item {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = manualSchoolIdInput,
              onValueChange = onManualSchoolIdChange,
              label = { Text("معرّف المدرسة (schoolId)") },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("manual_school_id_input"),
            )
            Button(
              onClick = { onSelectSchoolClick(manualSchoolIdInput) },
              enabled = manualSchoolIdInput.isNotBlank() && !isVerifyingMembership,
              modifier = Modifier
                .height(54.dp)
                .testTag("verify_manual_school_button"),
            ) {
              if (isVerifyingMembership) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Text("تحقق")
              }
            }
          }
        }
      }
    }
  }
}
