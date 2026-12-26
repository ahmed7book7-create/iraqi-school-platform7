# تقرير إغلاق الحزمة P3.2.4 — ربط `activeProfileId` وتبديل المعلمين وإصلاح نص الترحيلات

- **التاريخ:** 2026-12-26
- **الحالة:** مكتملة ومُتحقق منها آلياً عبر اختبارات JVM/Robolectric وبناء `assembleDebug`

---

## 1. النطاق المنفّذ

1. **حقن `TeacherScopeResolver` في `LocalAppContainer.kt`:**
   - ربط مثيل مشترك واحد في جميع المستودعات الثمانية المعنية بالنطاق (`schoolAdminRepository`، `studentRepository`، `attendanceRepository`، `gradesExamsRepository`، `calendarRepository`، `schoolTaskRepository`، `educationalToolsRepository`، `dashboardRepository`).

2. **إدارة الملف النشط والتبديل في `LocalSchoolFoundationRepository.kt` و`LocalFoundationViewModel.kt`:**
   - إضافة `getProfileById` و`recordProfileSwitch`.
   - تعديل `activeProfile` ليطابق حصرياً `activeSession.activeProfileId` (إيقاف المطابقة العشوائية بالدور).
   - ربط `startDashboardObservation()` بالمفتاح الثلاثي `Triple(school.id, session.activeRole, session.activeProfileId)` وتمرير `profileId` إلى `dashRepo.observeDashboard`.
   - إضافة `switchProfile(profileId)` للتبديل الصريح بين ملفَي المعلمين التجريبيين (`profile_demo_teacher` و`profile_demo_teacher_2`).
   - **إصلاح تزامن العرض المكتشف أثناء الاختبارات:** نقل تعيين `pendingRole` وتصفير `dashboardState = LocalDashboardState.Loading` قبل الاستدعاء المعلّق (`suspend`) لـ `getProfileForRole`/`getProfileById` لمنع ظهور لقطة الدور السابق ولو للحظة أثناء التبديل السريع.

3. **واجهة التبديل ونظام التدقيق:**
   - **`LocalDemoShellComponents.kt`:** تحديث `LocalRoleSwitcherGrid` لعرض اسم الملف النشط عبر `activeProfileId` وإظهار أزرار تبديل المعلمين (`switch_profile_<id>`) عند تفعيل دور `TEACHER` ووجود أكثر من ملف معلم نشط.
   - **`LocalAuditSystemTab.kt`:**
     - **إصلاح التناقض النصي في السطر 286–289:** إضافة `MIGRATION_6_7` إلى قائمة الترحيلات المعروضة بجانب `MIGRATION_1_2` حتى `MIGRATION_5_6`.
     - تمرير `activeProfileId` و`onSelectProfile` إلى `LocalRoleSwitcherGrid`.
   - **`LocalDemoShellScreen.kt` و`MainActivity.kt`:** توصيل `onSelectProfile = localViewModel::switchProfile`.

4. **تمرير `session.activeProfileId` في جميع ViewModels الوحدات الست:**
   - `AttendanceViewModel.kt`
   - `StudentManagementViewModel.kt`
   - `SchoolAdminViewModel.kt`
   - `GradesExamsViewModel.kt`
   - `EducationalToolsViewModel.kt` (بدون Fallback بالدور لدور `TEACHER`)
   - `CalendarTasksViewModel.kt` (بدون Fallback بالدور لدور `TEACHER`)

---

## 2. التحقق الآلي

- **`compile_applet`:** نجح.
- **اختبارات Robolectric المرتبطة (ضمن Suite 226/226):**
  - `P151DashboardIntegrityTest`: 4/4 ناجح (تضمن اختبار التبديل السريع بين الأدوار الستة).
  - `P13DashboardTest`: 5/5 ناجح.
  - `P32PhaseAAcceptanceTest`: 5/5 ناجح (تضمن اختبار `LocalFoundationViewModel.activeProfile` و`switchProfile` بين المعلم 1 والمعلم 2).
  - جميع اختبارات واجهات Robolectric لوحدات الحضور والدرجات والطلاب والإدارة والأدوات والتقويم: ناجحة.
- **غير متحقق يدوياً:** لم يُختبر التمرير أو مظهر أزرار تبديل المعلم على جهاز Android فعلي أو Emulator لعدم توفرهما في الحاوية.
