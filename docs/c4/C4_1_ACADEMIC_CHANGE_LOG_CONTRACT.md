# عقد سجل التغييرات الأكاديمية (`Academic Change Log Contract — C4.1`)

**المرتبط بـ:** `ADR-C4.1` (`A, B, C, E`) والجدول المقترح لـ `C4.2`: `local_academic_change_logs`
**الهدف:** إنشاء سجل أكاديمي مهيكل **للإضافة فقط (`Append-Only`)** يمكن الاستعلام منه لكل طالب، مع منع تسريب تفاصيل مسودات المعلمين أو درجات المواد الأخرى عبر السجل الزمني!

---

## 1. الفرق عن `local_audit_logs`
- `local_audit_logs` (`LocalSchoolEntities.kt:149–173`) سجل تشغيلي عام بنص حر (`summaryAr`) بدون `studentId` أو `examId` أو `previousValue`/`newValue` ويبقى كما هو دون كسره.
- `local_academic_change_logs` سجل أكاديمي مهيكل مرتبط بالمعرفات (`studentId`, `academicYearId`, `sectionId`, `subjectId`, `examId`) ويحمل **`visibilityScope`** صريحاً يمنع تسريب أي معلومة حساسة عند العرض.

---

## 2. تصنيفات الرؤية الأمنية (`AcademicChangeVisibilityScope`)

| التصنيف | من يحق له رؤيته؟ | القيمة الحساسة (`previousValue` / `newValue`) |
|---|---|---|
| `OFFICIAL_LOCKED` | `PRINCIPAL`, `VICE_PRINCIPAL`, ومالك المادة (كاملاً) — والمعلمون الآخرون **مُلخّص الحدث الرسمي فقط دون أرقام درجات فردية** | بالنسبة للمعلم غير المالك: تُحذف أو تُعمّى `previousValue`/`newValue` الفردية ولا يظهر سوى «تم اعتماد وقفل تقييم في مادة X» |
| `SUBJECT_OWNER_ONLY` | `PRINCIPAL`, `VICE_PRINCIPAL`, و**معلم المادة المالك فقط** ضمن نطاق `(sectionId, subjectId, academicYearId)` | مرئية كاملة للمالك والإدارة؛ **محجوبة كلياً عن المعلمين الآخرين و`ADMIN_STAFF`** |
| `ADMIN_ONLY` | `PRINCIPAL`, `VICE_PRINCIPAL`, و`ADMIN_STAFF` (لأحداث القيد والنقل فقط) | **محجوبة عن `TEACHER`** إلا أحداث انتقال طالب من/إلى شعبته في العام الحالي كحدث هيكلي دون ملاحظات حساسة |

*(القاعدة الصارمة: `ACCOUNTANT` و`TECH_ADMIN` ممنوعان من كل التصنيفات.)*

---

## 3. أحداث السجل الأكاديمي المعتمدة (`AcademicChangeEventType`)

| الحدث | متى يُسجّل؟ | `visibilityScope` الافتراضي | `studentId` | الحقول الأساسية |
|---|---|---|---|---|
| `GRADE_CREATED` | إدخال درجة جديدة لطالب | `SUBJECT_OWNER_ONLY` | مطلوب | `previousValue = null`, `newValue = "<score>/<max>"` |
| `GRADE_UPDATED` | تعديل درجة غير مقفلة | `SUBJECT_OWNER_ONLY` | مطلوب | `previousValue = "<old>"`, `newValue = "<new>"` |
| `EXAM_SUBMITTED_FOR_REVIEW` | إرسال امتحان للمراجعة | `SUBJECT_OWNER_ONLY` | `null` (أو مستوى امتحان) | `previousValue = DRAFT`, `newValue = UNDER_REVIEW` |
| `EXAM_RETURNED_TO_DRAFT` | إرجاع امتحان لمسودة | `SUBJECT_OWNER_ONLY` | `null` | `reasonAr` إلزامي |
| `EXAM_APPROVED_LOCKED` | اعتماد وقفل امتحان ذرياً | `OFFICIAL_LOCKED` | `null` | `previousValue = UNDER_REVIEW`, `newValue = APPROVED_LOCKED` |
| `EXAM_REOPENED` | إعادة فتح امتحان معتمد ومقفل | `OFFICIAL_LOCKED` | `null` | `reasonAr` إلزامي (5 أحرف فأكثر)، `previousValue = APPROVED_LOCKED` |
| `STUDENT_ENROLLED` | تسجيل قيد طالب جديد | `ADMIN_ONLY` | مطلوب | `newValue = "<year>/<grade>/<section>"` |
| `STUDENT_TRANSFERRED` | نقل طالب لشعبة أخرى | `ADMIN_ONLY` *(يظهر للمعلم كحدث انتقال مختصر في شعبته دون ملاحظات إدارية حساسة)* | مطلوب | `previousValue = "<oldSection>"`, `newValue = "<newSection>"`, `reasonAr` |
| `STUDENT_PROMOTED` | ترقية طالب لعام/صف جديد | `ADMIN_ONLY` | مطلوب | `previousValue`, `newValue` |
| `STUDENT_WITHDRAWN` | انسحاب طالب | `ADMIN_ONLY` | مطلوب | `reasonAr` |
| `STUDENT_GRADUATED` | تخرج طالب | `ADMIN_ONLY` | مطلوب | `newValue = GRADUATED` |
| `OWNERSHIP_CONFLICT_DETECTED` | رصد تعارض ملكية `(year, section, subject)` | `ADMIN_ONLY` | `null` | تفاصيل المعلمين المتعارضين (يُمنع الحذف/الاختيار العشوائي) |

---

## 4. قواعد التسجيل الذري (`Atomic Logging Guarantees`)
1. **داخل نفس `@Transaction`:** أي عملية تغير حالة امتحان (`approveAndLockExamAtomically`, `reopenLockedExamAtomically`) أو تنقل طالب (`transferStudentToSection`) أو ترصد درجة (`recordOrUpdateStudentGrade`) يجب أن تُدرج سجل `local_academic_change_logs` **داخل نفس المعاملة الذرية** في `C4.3` — لا نسمح بحدوث التغيير دون تسجيل الحدث أو تسجيل الحدث إذا فشلت المعاملة.
2. **ثبات السجل (`Append-Only`):** لا توجد عمليات `UPDATE` أو `DELETE` على `local_academic_change_logs`. أي تصحيح لاحق يُسجّل كحدث جديد.
3. **التسجيل المزدوج الآمن:** يبقى `local_audit_logs` قائماً لتتبع قرارات الرفض (`Denied`) وتبديل الأدوار، بينما يتخصص `local_academic_change_logs` في السجل الأكاديمي للطالب.
4. **عزل البيانات الحساسة في `reasonAr`:** يُمنع نسخ `guardianPhone` أو `address` أو `student.notes` أو نص `classroom_notes` داخل حقل `reasonAr`.
5. **قاعدة إعادة الفتح للامتحانات:** بمجرد تسجيل `EXAM_REOPENED` يتحول الامتحان إلى `UNDER_REVIEW` وتختفي ملخصاته فوراً من المعلمين الآخرين؛ وفي سجل التغييرات يظهر للمعلم غير المالك الحدث العام فقط «أُعيد فتح تقييم في مادة X للمراجعة» دون كشف أي درجة أو سبب إداري داخلي خاص.
