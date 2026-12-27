package com.iraqischool.platform.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.R
import com.iraqischool.platform.core.model.InviteStatus
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.onboarding.VerifiedSchoolSession
import com.iraqischool.platform.core.security.PermissionPolicy
import com.iraqischool.platform.ui.AcceptInviteFormState
import com.iraqischool.platform.ui.FeedbackTone
import com.iraqischool.platform.ui.ManageInvitesState
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AcceptInviteScreen(
  form: AcceptInviteFormState,
  verifiedEmail: String,
  onBackClick: () -> Unit,
  onSchoolIdChange: (String) -> Unit,
  onInviteCodeChange: (String) -> Unit,
  onVerifyClick: () -> Unit,
  onRedeemClick: () -> Unit,
) {
  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      PlatformTopBar(
        title = stringResource(R.string.accept_invite_title),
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
          .widthIn(max = 560.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SecurityNoticeCard(
          icon = Icons.Outlined.MailOutline,
          text = "الدعوات للاستخدام الواحد ومرتبطة ببريدك الموثّق ($verifiedEmail). يُرسل الرمز مشفراً بتجزئة SHA-256 للتحقق على الخادم.",
        )

        if (!form.errorMessage.isNullOrBlank()) {
          FeedbackBannerCard(
            banner = UserFeedbackBanner(form.errorMessage, FeedbackTone.ERROR),
          )
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.large,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SectionHeader(
              title = "بيانات الدعوة المستلمة",
              subtitle = "أدخل معرّف المدرسة ورمز الدعوة الذي استلمته من إدارة المدرسة.",
            )
            OutlinedTextField(
              value = form.schoolIdInput,
              onValueChange = onSchoolIdChange,
              label = { Text("معرّف المدرسة (schoolId)") },
              singleLine = true,
              enabled = !form.isVerifying && !form.isRedeeming,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("accept_invite_school_id_input"),
            )
            OutlinedTextField(
              value = form.inviteCodeInput,
              onValueChange = onInviteCodeChange,
              label = { Text("رمز الدعوة (مثال: IRQ-XXXX-XXXX)") },
              singleLine = true,
              enabled = !form.isVerifying && !form.isRedeeming,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("accept_invite_code_input"),
            )
            OutlinedButton(
              onClick = onVerifyClick,
              enabled = form.schoolIdInput.isNotBlank() &&
                form.inviteCodeInput.isNotBlank() &&
                !form.isVerifying && !form.isRedeeming,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("verify_invite_button"),
            ) {
              if (form.isVerifying) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("جارٍ التحقق من الخادم…")
              } else {
                Text("التحقق من صلاحية الدعوة")
              }
            }
          }
        }

        form.verifiedPreview?.let { preview ->
          val roleLabel = preview.invite.parsedRole?.arabicLabel() ?: preview.invite.role
          val expiresText = preview.invite.expiresAt?.toDate()?.let { formatDateArabic(it) } ?: "غير محدد"
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("verified_invite_preview_card"),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = "دعوة صالحة وجاهزة للقبول",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
              Text(
                text = "الدور الوظيفي: $roleLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = "تنتهي الصلاحية: $expiresText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Button(
                onClick = onRedeemClick,
                enabled = !form.isRedeeming,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(50.dp)
                  .testTag("redeem_invite_button"),
              ) {
                if (form.isRedeeming) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("جارٍ تفعيل العضوية…")
                } else {
                  Text("قبول الدعوة والانضمام للمدرسة")
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManageInvitesScreen(
  session: VerifiedSchoolSession,
  state: ManageInvitesState,
  allowedRoles: List<SchoolRole>,
  banner: UserFeedbackBanner?,
  onBackClick: () -> Unit,
  onRefreshClick: () -> Unit,
  onTargetEmailChange: (String) -> Unit,
  onRoleSelected: (SchoolRole) -> Unit,
  onExpiryDaysChange: (Int) -> Unit,
  onCreateInviteClick: () -> Unit,
  onRevokeInviteClick: (SchoolInvite) -> Unit,
  onDismissBanner: () -> Unit,
  onDismissCreatedCode: () -> Unit,
) {
  val context = LocalContext.current
  var copiedNotice by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      PlatformTopBar(
        title = stringResource(R.string.manage_invites_title),
        onBackClick = onBackClick,
        actions = {
          IconButton(
            onClick = onRefreshClick,
            enabled = !state.isLoading,
            modifier = Modifier.testTag("refresh_invites_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.cd_refresh),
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
        if (state.isLoading) {
          item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        item {
          FeedbackBannerCard(banner = banner, onDismiss = onDismissBanner)
        }

        if (!state.errorMessage.isNullOrBlank()) {
          item {
            FeedbackBannerCard(
              banner = UserFeedbackBanner(state.errorMessage, FeedbackTone.ERROR),
            )
          }
        }

        // One-time created invite code card
        state.lastCreatedInvite?.let { created ->
          item {
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("created_invite_code_card"),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "تم إنشاء الدعوة — يُعرض الرمز مرة واحدة فقط",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                  text = "المدرسة (schoolId): ${session.school.schoolId}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                  text = "رمز الدعوة: ${created.plaintextCode}",
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                  text = "للبريد: ${created.targetEmail} • الدور: ${created.role.arabicLabel()}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedButton(
                    onClick = {
                      val shareText =
                        "معرّف المدرسة: ${session.school.schoolId}\nرمز الدعوة: ${created.plaintextCode}"
                      copyToClipboard(context, shareText)
                      copiedNotice = true
                    },
                    modifier = Modifier.testTag("copy_invite_code_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.ContentCopy,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (copiedNotice) "تم النسخ" else "نسخ البيانات")
                  }
                  TextButton(onClick = {
                    copiedNotice = false
                    onDismissCreatedCode()
                  }) {
                    Text("إخفاء")
                  }
                }
              }
            }
          }
        }

        // Create invite card (role-gated)
        item {
          if (allowedRoles.isEmpty()) {
            SecurityNoticeCard(
              text = "تم إيقاف صلاحية إرسال الدعوات لدورك (${session.role.arabicLabel()}) من قِبل مدير المدرسة (allowTechAdminInvites = false).",
              containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
            )
          } else {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                SectionHeader(
                  title = "إنشاء دعوة استخدام واحد",
                  subtitle = "تُربَط الدعوة بالبريد الإلكتروني وتُخزَّن تجزئة الرمز فقط على الخادم.",
                )
                OutlinedTextField(
                  value = state.targetEmailInput,
                  onValueChange = onTargetEmailChange,
                  label = { Text("البريد الإلكتروني للمدعو (Google)") },
                  singleLine = true,
                  enabled = !state.isCreating,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invite_target_email_input"),
                )
                Text(
                  text = "الدور الوظيفي المسموح به",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  allowedRoles.forEach { role ->
                    FilterChip(
                      selected = state.selectedRole == role,
                      onClick = { onRoleSelected(role) },
                      label = { Text(role.arabicLabel()) },
                      modifier = Modifier.testTag("invite_role_chip_${role.name.lowercase()}"),
                    )
                  }
                }
                Text(
                  text = "مدة الصلاحية (أيام — الحد الأقصى 14 يوماً)",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf(3, 7, 14).forEach { days ->
                    FilterChip(
                      selected = state.expiryDays == days,
                      onClick = { onExpiryDaysChange(days) },
                      label = { Text("$days أيام") },
                    )
                  }
                }
                Button(
                  onClick = onCreateInviteClick,
                  enabled = state.targetEmailInput.isNotBlank() && !state.isCreating,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_invite_submit_button"),
                ) {
                  if (state.isCreating) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جارٍ الإرسال للخادم…")
                  } else {
                    Icon(
                      imageVector = AppIcons.send,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("إنشاء الدعوة")
                  }
                }
              }
            }
          }
        }

        item {
          SectionHeader(
            title = "سجل الدعوات (${state.invites.size})",
            subtitle = "البيانات محمّلة من الخادم مباشرةً.",
          )
        }

        if (state.invites.isEmpty() && !state.isLoading) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              shape = MaterialTheme.shapes.large,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "لا توجد دعوات مسجّلة لهذه المدرسة حتى الآن.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
              )
            }
          }
        } else {
          items(state.invites, key = { it.inviteId }) { invite ->
            val status = invite.parsedStatus ?: InviteStatus.REVOKED
            val canRevoke = status == InviteStatus.PENDING &&
              PermissionPolicy.canRevokeInvite(session.member, session.member.uid, invite.createdByUid)
            val isRevoking = state.revokingInviteId == invite.inviteId

            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = MaterialTheme.shapes.large,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("invite_row_${invite.inviteId}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = invite.targetEmail,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  RoleBadgePill(
                    label = status.arabicLabel(),
                    containerColor = when (status) {
                      InviteStatus.PENDING -> MaterialTheme.colorScheme.tertiaryContainer
                      InviteStatus.CONSUMED -> MaterialTheme.colorScheme.primaryContainer
                      InviteStatus.REVOKED -> MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = when (status) {
                      InviteStatus.PENDING -> MaterialTheme.colorScheme.onTertiaryContainer
                      InviteStatus.CONSUMED -> MaterialTheme.colorScheme.onPrimaryContainer
                      InviteStatus.REVOKED -> MaterialTheme.colorScheme.onErrorContainer
                    },
                  )
                }
                Text(
                  text = "الدور: ${invite.parsedRole?.arabicLabel() ?: invite.role}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                invite.expiresAt?.toDate()?.let { exp ->
                  Text(
                    text = "تنتهي في: ${formatDateArabic(exp)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (canRevoke) {
                  OutlinedButton(
                    onClick = { onRevokeInviteClick(invite) },
                    enabled = !isRevoking && state.revokingInviteId == null,
                    modifier = Modifier
                      .height(48.dp)
                      .testTag("revoke_invite_button_${invite.inviteId}"),
                  ) {
                    if (isRevoking) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      Spacer(Modifier.width(6.dp))
                    } else {
                      Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(6.dp))
                    }
                    Text("إلغاء الدعوة")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun formatDateArabic(date: Date): String =
  SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(date)

private fun copyToClipboard(context: Context, text: String) {
  val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  manager.setPrimaryClip(ClipData.newPlainText("دعوة المدرسة", text))
}
