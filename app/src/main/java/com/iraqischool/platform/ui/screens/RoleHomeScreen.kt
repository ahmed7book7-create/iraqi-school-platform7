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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.R
import com.iraqischool.platform.core.auth.SessionMetadata
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.core.security.PermissionPolicy
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.arabicScopeDescription
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard

private data class RoleHomeGateItem(
  val id: String,
  val title: String,
  val description: String,
  val icon: ImageVector,
  val isAvailableNow: Boolean,
  val onClick: (() -> Unit)? = null,
)

@Composable
fun RoleHomeScreen(
  session: VerifiedSchoolSession,
  sessionMetadata: SessionMetadata,
  isUpdatingTechAdminGate: Boolean,
  isSigningOut: Boolean,
  banner: UserFeedbackBanner?,
  onManageInvitesClick: () -> Unit,
  onSwitchSchoolClick: () -> Unit,
  onToggleTechAdminInvites: (Boolean) -> Unit,
  onSignOutClick: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  var showSignOutDialog by remember { mutableStateOf(false) }

  val gateItems = remember(session, onManageInvitesClick) {
    buildList {
      if (PermissionPolicy.canViewInvites(session.member)) {
        add(
          RoleHomeGateItem(
            id = "invites",
            title = "إدارة الدعوات",
            description = if (session.role == com.iraqischool.platform.core.model.SchoolRole.TECH_ADMIN &&
              !session.school.allowTechAdminInvites
            ) {
              "عرض الدعوات متاح، لكن الإنشاء معطّل من المدير حالياً."
            } else {
              "إصدار دعوات استخدام واحد وإلغاء الدعوات المعلّقة."
            },
            icon = Icons.Outlined.MailOutline,
            isAvailableNow = true,
            onClick = onManageInvitesClick,
          )
        )
      }
      if (PermissionPolicy.canManageMembers(session.member)) {
        add(
          RoleHomeGateItem(
            id = "members",
            title = "إدارة العضويات والأدوار",
            description = "عرض الأدوار والصلاحيات متاح داخل الوضع المحلي للمدرسة.",
            icon = Icons.Outlined.Groups,
            isAvailableNow = false,
          )
        )
      }
      if (PermissionPolicy.canViewActivityLogs(session.member)) {
        add(
          RoleHomeGateItem(
            id = "activity_logs",
            title = "سجل النشاط (CLIENT_APP)",
            description = "استعراض السجلات التشغيلية متاح في الوضع المحلي عبر قسم السجل.",
            icon = Icons.Outlined.History,
            isAvailableNow = false,
          )
        )
      }
      if (PermissionPolicy.canCreateInstructionalDrafts(session.member)) {
        add(
          RoleHomeGateItem(
            id = "instructional_drafts",
            title = "مسودات الحضور والدرجات والدروس",
            description = "تتوفر أدوات الحضور والدرجات والدروس داخل الوضع المحلي على هذا الجهاز.",
            icon = Icons.Outlined.EditNote,
            isAvailableNow = false,
          )
        )
      }
      if (PermissionPolicy.canApproveFinalGrades(session.member)) {
        add(
          RoleHomeGateItem(
            id = "grade_approval",
            title = "اعتماد الدرجات النهائية",
            description = "متاح في الوضع المحلي عبر قسم الدرجات والامتحانات؛ الاعتماد الخادمي خارج هذا النمط.",
            icon = Icons.Outlined.AssignmentTurnedIn,
            isAvailableNow = false,
          )
        )
      }
      if (PermissionPolicy.canAccessFinancialSection(session.member)) {
        add(
          RoleHomeGateItem(
            id = "finance",
            title = "الإدارة المالية (حصرية)",
            description = "معزولة للمدير والمحاسب فقط ومتوفرة داخل الوضع المحلي على الجهاز.",
            icon = Icons.Outlined.AccountBalanceWallet,
            isAvailableNow = false,
          )
        )
      }
      if (session.role == com.iraqischool.platform.core.model.SchoolRole.ADMIN_STAFF) {
        add(
          RoleHomeGateItem(
            id = "admin_correspondence",
            title = "المهام والمراسلات الإدارية",
            description = "تتوفر المراسلات والمكتب الرقمي للموظف الإداري داخل الوضع المحلي.",
            icon = Icons.Outlined.FolderShared,
            isAvailableNow = false,
          )
        )
      }
      if (session.role == com.iraqischool.platform.core.model.SchoolRole.TECH_ADMIN) {
        add(
          RoleHomeGateItem(
            id = "tech_panel",
            title = "ضبط المدرسة التقني",
            description = "نطاق تقني محصور بهذه المدرسة دون أي وصول مالي أو درجات نهائية.",
            icon = Icons.Outlined.AdminPanelSettings,
            isAvailableNow = false,
          )
        )
      }
    }
  }

  if (showSignOutDialog) {
    SafeAlertDialogFrame(
      onDismissRequest = { showSignOutDialog = false },
      title = { Text("تأكيد تسجيل الخروج الآمن") },
      text = {
        Text(
          "سيتم إيقاف العمليات الجديدة والانتظار المحدود للكتابات المعلّقة قبل إغلاق قاعدة البيانات المؤقتة ومسح جلسة الحساب."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showSignOutDialog = false
            onSignOutClick()
          },
          colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
          ),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("confirm_sign_out_button"),
        ) {
          Text("خروج آمن")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showSignOutDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("إلغاء")
        }
      },
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      PlatformTopBar(
        title = session.school.name.ifBlank { stringResource(R.string.app_name) },
        actions = {
          IconButton(
            onClick = onSwitchSchoolClick,
            modifier = Modifier.testTag("switch_school_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.SwapHoriz,
              contentDescription = "تبديل المدرسة",
              modifier = Modifier.size(22.dp),
            )
          }
          IconButton(
            onClick = { showSignOutDialog = true },
            enabled = !isSigningOut,
            modifier = Modifier.testTag("home_sign_out_button"),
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
        item {
          FeedbackBannerCard(banner = banner, onDismiss = onDismissBanner)
        }

        // Verified school & role banner
        item {
          Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("verified_role_home_header"),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RoleBadgePill(
                  label = session.role.arabicLabel(),
                  containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                  contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                RoleBadgePill(
                  label = "عضوية مؤكدة من الخادم",
                  containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                )
              }
              Text(
                text = session.member.displayName,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Text(
                text = "${session.school.governorate}${session.school.district?.let { " • $it" } ?: ""} • معرّف المدرسة: ${session.school.schoolId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
              Text(
                text = session.role.arabicScopeDescription(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
              )
            }
          }
        }

        // Session / device security strip
        item {
          SecurityNoticeCard(
            icon = Icons.Outlined.Devices,
            text = buildString {
              append(
                if (sessionMetadata.sharedDeviceMode) {
                  "وضع الجهاز المشترك مفعّل (بدون حفظ محلي للمسودات)"
                } else {
                  "وضع الجهاز الشخصي مفعّل"
                }
              )
              if (sessionMetadata.hasIndeterminatePendingWrites) {
                append(" • تنبيه: وُجدت كتابة غير محسومة في جلسة سابقة ومحمية بـ clientOperationId")
              }
            },
          )
        }

        // Principal-only toggle for allowTechAdminInvites
        if (PermissionPolicy.canToggleTechAdminInvites(session.member)) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "السماح لمسؤول التقنية بإرسال دعوات",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "عند التفعيل، يستطيع TECH_ADMIN دعوة معلمين وموظفين إداريين فقط.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = session.school.allowTechAdminInvites,
                  enabled = !isUpdatingTechAdminGate,
                  onCheckedChange = onToggleTechAdminInvites,
                  modifier = Modifier.testTag("toggle_tech_admin_invites_switch"),
                )
              }
            }
          }
        }

        item {
          SectionHeader(
            title = "البوابات المسموح بها لدورك",
            subtitle = stringResource(R.string.home_scope_notice),
          )
        }

        items(gateItems, key = { it.id }) { item ->
          Surface(
            color = if (item.isAvailableNow) {
              MaterialTheme.colorScheme.surfaceContainerLowest
            } else {
              MaterialTheme.colorScheme.surfaceContainerLow
            },
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(
              width = 1.dp,
              color = if (item.isAvailableNow) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
              } else {
                MaterialTheme.colorScheme.outlineVariant
              },
            ),
            modifier = Modifier
              .fillMaxWidth()
              .then(
                if (item.isAvailableNow && item.onClick != null) {
                  Modifier.clickable { item.onClick.invoke() }
                } else {
                  Modifier
                }
              )
              .testTag("home_gate_${item.id}"),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                color = if (item.isAvailableNow) {
                  MaterialTheme.colorScheme.primaryContainer
                } else {
                  MaterialTheme.colorScheme.surfaceVariant
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.isAvailableNow) {
                      MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text = item.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (item.isAvailableNow) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
                  contentDescription = "فتح البوابة",
                  tint = MaterialTheme.colorScheme.primary,
                )
              } else {
                Icon(
                  imageVector = Icons.Outlined.Lock,
                  contentDescription = "غير مفعّل في هذا النمط السحابي",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        item { Spacer(Modifier.height(16.dp)) }
      }
    }
  }
}
