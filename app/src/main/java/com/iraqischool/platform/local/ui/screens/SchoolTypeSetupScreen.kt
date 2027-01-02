package com.iraqischool.platform.local.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.ui.UserFeedbackBanner
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppColors
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * First-run school type configuration screen shown BEFORE the dashboard when the primary
 * school record has not yet been locked (`schoolTypeLocked == false`).
 *
 * Requires an explicit user selection before enabling confirmation; once confirmed, the
 * choice is locked atomically in SQLite and cannot be modified from the regular school
 * profile edit screen.
 */
@Composable
fun SchoolTypeSetupScreen(
  schoolName: String,
  isSaving: Boolean,
  banner: UserFeedbackBanner?,
  onDismissBanner: () -> Unit,
  onConfirmSchoolType: (SchoolType) -> Unit,
) {
  var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
  val selectedType = selectedTypeName?.let { SchoolType.fromWireValue(it) }
  val canProceed = selectedType != null && !isSaving

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      PlatformTopBar(title = "تأسيس بيئة المدرسة")
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 600.dp)
              .padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.sm + AppSpacing.xxs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            Button(
              onClick = {
                selectedType?.let(onConfirmSchoolType)
              },
              enabled = canProceed,
              shape = RoundedCornerShape(AppRadii.medium),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("setup_school_type_confirm_button")
                .semantics {
                  contentDescription = if (selectedType != null) {
                    "تأكيد اختيار ${selectedType.labelAr} وإتمام التأسيس"
                  } else {
                    "اختر نوع المدرسة أولاً للمتابعة"
                  }
                },
            ) {
              if (isSaving) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.size(AppSpacing.sm))
                Text("جارٍ تثبيت نوع المدرسة…")
              } else if (selectedType == null) {
                Text(
                  text = "اختر نوع المدرسة للمتابعة",
                  fontWeight = FontWeight.SemiBold,
                )
              } else {
                Icon(
                  imageVector = Icons.Outlined.CheckCircle,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.size(AppSpacing.sm))
                Text(
                  text = "اعتماد «${selectedType.labelAr}» والدخول للوحة التحكم",
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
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
          .widthIn(max = 600.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        FeedbackBannerCard(banner = banner, onDismiss = onDismissBanner)

        SchoolSetupWelcomeHero(schoolName = schoolName)

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = "حدّد طبيعة المدرسة",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "اختر النوع المطابق لمؤسستك لتخصيص الأدوات المالية والتقارير التي تظهر في لوحة التحكم.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        SchoolTypeOptionCard(
          title = "مدرسة أهلية",
          badgeLabel = "رسوم وأقساط مفعّلة",
          subtitle = "مناسبة للمدارس التي تدير فواتير وأقساط الطلاب الفردية إلى جانب المالية العامة للمدرسة.",
          highlights = listOf(
            SchoolTypeFeature("الإدارة المالية العامة: الإيرادات والمصروفات والسندات", included = true),
            SchoolTypeFeature("الفواتير والأقساط الدراسية الفردية للطلاب", included = true),
            SchoolTypeFeature("الدفعات والخصومات وتقارير المتأخرات", included = true),
          ),
          icon = Icons.Outlined.Business,
          accentColor = MaterialTheme.colorScheme.primary,
          selected = selectedType == SchoolType.PRIVATE,
          enabled = !isSaving,
          testTag = "setup_school_type_private",
          onClick = { selectedTypeName = SchoolType.PRIVATE.name },
        )

        SchoolTypeOptionCard(
          title = "مدرسة حكومية",
          badgeLabel = "مالية عامة فقط",
          subtitle = "مناسبة للمدارس الحكومية التي تعتمد الإدارة المالية العامة دون نظام أقساط أو فواتير دراسية.",
          highlights = listOf(
            SchoolTypeFeature("الإدارة المالية العامة: الإيرادات والمصروفات والسندات", included = true),
            SchoolTypeFeature("تقارير مالية عامة بدون مؤشرات أقساط", included = true),
            SchoolTypeFeature("إخفاء نظام الأقساط والفواتير الدراسية الخاصة بالأهلية", included = false),
          ),
          icon = Icons.Outlined.AccountBalance,
          accentColor = MaterialTheme.colorScheme.secondary,
          selected = selectedType == SchoolType.GOVERNMENT,
          enabled = !isSaving,
          testTag = "setup_school_type_government",
          onClick = { selectedTypeName = SchoolType.GOVERNMENT.name },
        )

        SetupLockNoticeCard(
          modifier = Modifier.testTag("setup_school_type_lock_notice"),
        )

        Spacer(modifier = Modifier.height(AppSpacing.sm))
      }
    }
  }
}

@Composable
private fun SchoolSetupWelcomeHero(schoolName: String) {
  val experienceMode = IraqiThemeTokens.experienceMode
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val startColor = when {
    experienceMode.calmMode -> MaterialTheme.colorScheme.primary
    isDark -> AppColors.heroPrincipalStartDark
    else -> AppColors.heroPrincipalStartLight
  }
  val endColor = when {
    experienceMode.calmMode -> MaterialTheme.colorScheme.primary
    isDark -> AppColors.heroPrincipalEndDark
    else -> AppColors.heroPrincipalEndLight
  }
  val onHeroColor = if (experienceMode.calmMode) MaterialTheme.colorScheme.onPrimary else Color.White
  val shape = RoundedCornerShape(AppRadii.hero)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(Brush.linearGradient(listOf(startColor, endColor)))
      .testTag("setup_school_type_hero"),
  ) {
    if (!experienceMode.calmMode) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val strokeColor = Color.White.copy(alpha = 0.08f)
        val stroke = Stroke(width = 1.5.dp.toPx())
        val cx = size.width * 0.14f
        val cy = size.height * 0.52f
        listOf(52.dp.toPx(), 80.dp.toPx()).forEach { r ->
          val diamond = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
          }
          drawPath(diamond, color = strokeColor, style = stroke)
        }
        drawCircle(
          color = Color.White.copy(alpha = 0.06f),
          radius = 68.dp.toPx(),
          center = Offset(size.width * 0.90f, size.height * 0.18f),
        )
        drawLine(
          color = AppColors.goldDecorativeFill.copy(alpha = 0.65f),
          start = Offset(0f, size.height - 1.5.dp.toPx()),
          end = Offset(size.width, size.height - 1.5.dp.toPx()),
          strokeWidth = 3.dp.toPx(),
        )
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Surface(
          color = onHeroColor.copy(alpha = 0.16f),
          shape = RoundedCornerShape(AppRadii.medium),
          modifier = Modifier.size(AppComponentSizes.iconBadgeMd),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.School,
              contentDescription = null,
              tint = onHeroColor,
              modifier = Modifier.size(AppComponentSizes.iconLg),
            )
          }
        }
        RoleBadgePill(
          label = "خطوة التأسيس الأولى",
          containerColor = onHeroColor.copy(alpha = 0.18f),
          contentColor = onHeroColor,
        )
      }

      Text(
        text = "أهلاً بك في تهيئة «$schoolName»",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = onHeroColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = "تحديد نوع المدرسة يضمن تفعيل الأدوات والتقارير المالية المناسبة لطبيعة عمل مؤسستك قبل الدخول إلى لوحة القيادة.",
        style = MaterialTheme.typography.bodyMedium,
        color = onHeroColor.copy(alpha = 0.9f),
      )
    }
  }
}

private data class SchoolTypeFeature(
  val text: String,
  val included: Boolean,
)

@Composable
private fun SchoolTypeOptionCard(
  title: String,
  badgeLabel: String,
  subtitle: String,
  highlights: List<SchoolTypeFeature>,
  icon: ImageVector,
  accentColor: Color,
  selected: Boolean,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val borderColor by animateColorAsState(
    targetValue = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    label = "setup_option_border",
  )
  val containerColor by animateColorAsState(
    targetValue = if (selected) {
      accentColor.copy(alpha = 0.08f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLowest
    },
    label = "setup_option_bg",
  )

  Surface(
    color = containerColor,
    tonalElevation = if (selected) 2.dp else 1.dp,
    shape = RoundedCornerShape(AppRadii.domainCard),
    border = BorderStroke(if (selected) 2.dp else AppBorderWidth.hairline, borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = AppComponentSizes.cardMinHeight)
      .clip(RoundedCornerShape(AppRadii.domainCard))
      .testTag(testTag)
      .clickable(
        enabled = enabled,
        role = Role.RadioButton,
        onClick = onClick,
      ),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(
              if (selected) accentColor.copy(alpha = 0.16f)
              else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
              RoleBadgePill(
                label = "محدد",
                containerColor = accentColor,
                contentColor = Color.White,
              )
            }
          }
          Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        RadioButton(
          selected = selected,
          onClick = null,
          enabled = enabled,
        )
      }

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        highlights.forEach { feature ->
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            Icon(
              imageVector = if (feature.included) Icons.Outlined.Check else Icons.Outlined.RemoveCircleOutline,
              contentDescription = null,
              tint = if (feature.included) {
                if (selected) accentColor else IraqiThemeTokens.statusColors.success
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
            )
            Text(
              text = feature.text,
              style = MaterialTheme.typography.bodySmall,
              color = if (feature.included) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SetupLockNoticeCard(
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.card),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.size(18.dp),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "يُقفل الاختيار بعد إتمام التأسيس",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "لا يمكن تغيير نوع المدرسة لاحقاً من شاشة تعديل بيانات المدرسة العادية. يُحفظ هذا الإعداد محلياً بالكامل على جهازك.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
