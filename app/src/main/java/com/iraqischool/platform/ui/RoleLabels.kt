package com.iraqischool.platform.ui

import com.iraqischool.platform.core.model.GrantStatus
import com.iraqischool.platform.core.model.InviteStatus
import com.iraqischool.platform.core.model.MemberStatus
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType

object IraqiSchoolConstants {
  val GOVERNORATES: List<String> = listOf(
    "بغداد",
    "البصرة",
    "نينوى",
    "أربيل",
    "السليمانية",
    "دهوك",
    "كركوك",
    "النجف",
    "كربلاء",
    "بابل",
    "الأنبار",
    "ديالى",
    "ذي قار",
    "ميسان",
    "المثنى",
    "القادسية",
    "صلاح الدين",
    "واسط",
  )
}

fun SchoolRole.arabicLabel(): String = when (this) {
  SchoolRole.PRINCIPAL -> "مدير المدرسة"
  SchoolRole.VICE_PRINCIPAL -> "معاون المدير"
  SchoolRole.TEACHER -> "معلم / مدرس"
  SchoolRole.ADMIN_STAFF -> "موظف إداري"
  SchoolRole.ACCOUNTANT -> "محاسب مالي"
  SchoolRole.TECH_ADMIN -> "مسؤول تقني (ضمن المدرسة)"
}

fun SchoolRole.arabicScopeDescription(): String = when (this) {
  SchoolRole.PRINCIPAL -> "إدارة إعدادات المدرسة، الدعوات، العضويات، سجل النشاط، والإشراف الأكاديمي والمالي ضمن هذه المدرسة فقط."
  SchoolRole.VICE_PRINCIPAL -> "متابعة الشؤون التعليمية وإرسال دعوات المعلمين فقط، دون أي وصول إلى السجلات المالية."
  SchoolRole.TEACHER -> "العمل التعليمي ومسودات الحضور والدرجات والدروس ضمن صفوف المدرسة فقط."
  SchoolRole.ADMIN_STAFF -> "الأعمال الإدارية والمراسلات ضمن المدرسة، دون صلاحيات مالية أو إدارة دعوات."
  SchoolRole.ACCOUNTANT -> "بوابة الشؤون المالية المحصورة بالمحاسب والمدير فقط، دون صلاحيات إدارية أو تقنية."
  SchoolRole.TECH_ADMIN -> "إعدادات المدرسة التقنية وسجل النشاط ودعوات محدودة فقط إذا فعّلها المدير — معزول تماماً عن المالية والدرجات المعتمدة."
}

fun MemberStatus.arabicLabel(): String = when (this) {
  MemberStatus.ACTIVE -> "نشط"
  MemberStatus.SUSPENDED -> "موقوف"
  MemberStatus.REVOKED -> "ملغى"
}

fun InviteStatus.arabicLabel(): String = when (this) {
  InviteStatus.PENDING -> "قيد الانتظار"
  InviteStatus.CONSUMED -> "مستخدمة"
  InviteStatus.REVOKED -> "ملغاة"
}

fun GrantStatus.arabicLabel(): String = when (this) {
  GrantStatus.AVAILABLE -> "متاح للاستخدام"
  GrantStatus.USED -> "مستخدم"
  GrantStatus.REVOKED -> "ملغى"
}

fun SchoolStageType.arabicLabel(): String = when (this) {
  SchoolStageType.PRIMARY -> "ابتدائية"
  SchoolStageType.INTERMEDIATE -> "متوسطة"
  SchoolStageType.PREPARATORY -> "إعدادية / ثانوية"
  SchoolStageType.MIXED -> "مختلطة المراحل"
}
