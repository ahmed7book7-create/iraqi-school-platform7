# تدقيق جاهزية APK والاستعادة والنشر على GitHub

- **المشروع:** Iraqi School Platform (`منصة المدرسة`)
- **نوع المهمة:** تحقق من APK + تدقيق جاهزية GitHub (**READ-ONLY بالكامل**)
- **التاريخ:** 2026-12-26
- **القيود الملتزَم بها:** لم يُعَد بناء APK أو تعديله، ولم يُنفَّذ `git init` أو أي `commit`/`tag`/`push`، ولم تُعدَّل أي ملفات قائمة أو نقاط استعادة، ولم تُقرأ محتويات أي أسرار.

---

## أولاً: تجهيز والتحقق من `app-debug.apk` للاختبار على الهاتف

### 1. نتيجة التحقق والمطابقة مع تقرير Phase A.1

| البند | المعتمد في `PHASE_A1_PRE_DEMO_HARDENING_REPORT.md` | الفعلي الآن | النتيجة |
| :--- | :--- | :--- | :---: |
| **المسار الأساسي** | `app/build/outputs/apk/debug/app-debug.apk` | `app/build/outputs/apk/debug/app-debug.apk` | **موجود** |
| **الحجم الدقيق** | `33,927,038` bytes (`33M`) | `33,927,038` bytes (`33M`) | **متطابق 100%** |
| **بصمة SHA-256** | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | **متطابقة 100%** |
| **وقت الملف (UTC)** | `Dec 26 10:04` | `2026-12-26 10:04:34.990442728 +0000` | **سليم ولم يُعدَّل** |
| **نسخة إضافية مكتشفة** | غير مذكورة سابقاً | `.build-outputs/app-debug.apk` (`33,927,038` bytes، SHA-256 متطابقة: `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f`) | **نسخة مطابقة** |

### 2. وضع رابط التنزيل المباشر
- **البيئة الحالية لا تدعم توليد رابط تنزيل HTTP مباشر وموثوق لملف `app-debug.apk` من داخل المحادثة.**
  - رابط `Development App URL` مخصّص لواجهة المحاكي التدفقي في المتصفح وليس رابط تحميل مباشر لملف APK.
  - لم يتم اختلاق أي رابط خارجي أو غير موثوق.
- **طرق الحصول على الملف المعتمدة داخل AI Studio:**
  1. تنزيل الملف مباشرةً من مستكشف الملفات (File Explorer) في بيئة AI Studio من المسار:
     - `app/build/outputs/apk/debug/app-debug.apk`
     - (أو النسخة المطابقة: `.build-outputs/app-debug.apk`)
  2. أو استخدام قائمة **Settings / Export** في AI Studio لتصدير المشروع أو توليد/تنزيل حزمة APK/AAB.
  3. أو بعد اعتماد النشر على GitHub (المرحلة الثانية أدناه)، يقوم سير العمل الجاهز `.github/workflows/build-apk.yml` ببناء ونشر ملف `iraqi-school-platform-debug-apk` كـ GitHub Actions Artifact.
- **فحص إلزامي بعد النقل للهاتف:** أعد حساب `SHA-256` للتأكد من تطابقها حرفياً مع `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` قبل التثبيت.

---

## ثانياً: تدقيق جاهزية GitHub (READ-ONLY)

### 1. حالة مجلد `.git` وإمكانية استعادة المستودع السابق

- **مجلد `.git`:** **غير موجود (`GIT_DIR=ABSENT`)**.
- **أداة `git`:** مثبتة في النظام (`/usr/bin/git`)، لكن لا توجد أي بيانات مستودع محلية (`HEAD`, `objects`, `refs`, `config`, أو `reflog`) في مساحة العمل.
- **مراجع تاريخية نصية موجودة فقط:** `.baseline-manifests/baseline-v0-info.txt` يذكر أن الوسم المرجعي السابق كان `baseline-v0` (`f22f317ab7ba594c1d1a9511023a13b789a1ff74` — `baseline/p1.8-pre-execution`) وأن عدد ملفاته كان `223` ملفاً.
- **الاستنتاج الحاسم:**
  - **لا يمكن استعادة تاريخ Git السابق (`baseline-v0` / `A1-complete` / `C1.4`) من داخل هذه الحاوية** لغياب مجلد `.git` بالكامل.
  - **الحالتان الممكنتان:**
    1. **إذا كان لديك مستودع GitHub خارجي قديم** تم الدفع إليه مسبقاً خارج هذه الحاوية: يمكن استنساخ ذلك المستودع محلياً على جهازك ثم مقارنة/دمج لقطة المشروع الحالية عليه للمحافظة على التاريخ القديم.
    2. **إذا لم يوجد مستودع خارجي قديم:** يلزم **إنشاء مستودع منظم جديد (يُفضّل `Private`)** يبدأ بلقطة مرجعية موثّقة ونظيفة (`Phase A.1 / B.0 Baseline`).

### 2. فحص نقاط الاستعادة (Restore Points)

| الموقع | الملفات | الحالة | تطابق SHA-256 |
| :--- | :--- | :---: | :---: |
| `/tmp/iraqi_school_phase_a_restore_20261226/` (الأصل) | `project_snapshot.tar.gz` (`1,280,773` B)، `files_sha256_manifest.txt` (`33,525` B)، `SHA256SUMS.txt` (`90` B) | **سليم ولم يُمس** | مطابق |
| `.baseline-manifests/phase_a_restore_20261226/` (النسخة الدائمة) | نفس الملفات الثلاثة | **سليم ولم يُمس** | مطابق حرفياً للأصل |

- **البصمات المتطابقة في الموقعين:**
  - `project_snapshot.tar.gz`: `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1`
  - `files_sha256_manifest.txt`: `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735`
  - `SHA256SUMS.txt`: `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db`
- **ملاحظة إضافية:** يحتوي `.baseline-manifests/` أيضاً على `baseline-v0-info.txt` و`baseline-v0.sha256` (لا توجد أسرار فيها).

### 3. فحص الملفات الحساسة وملفات `.gitignore` (دون قراءة محتوى الأسرار)

| الملف / المجلد | الحجم | وضعه في `.gitignore` الحالي | التقييم والقرار المطلوب قبل النشر |
| :--- | :---: | :---: | :--- |
| `app/google-services.json` | `1,351` B | **معلَّق (`# app/google-services.json`) — خطر!** | **يجب إلغاء التعليق وإضافته للاستبعاد** قبل أي `commit`/`push` (خاصة لمستودع عام). سير عمل CI يستعيده من `secrets.GOOGLE_SERVICES_JSON_BASE64`. |
| `debug.keystore` | `2,650` B | **مستثنى** (`debug.keystore` و`*.keystore`) | سليم — يجب أن يبقى مستثنى دائماً. |
| `debug.keystore.base64` | `3,536` B | **مستثنى** (`debug.keystore.base64`) | سليم — **ملف حساس جداً** (نسخة Base64 من مفتاح التوقيع)، يجب أن يبقى مستثنى دائماً. |
| `.env.example` | `388` B | متتبّع (مثال فقط؛ `.env` مستثنى) | سليم غالباً، تأكد يدوياً قبل الرفع من خلوّه من أي قيم حقيقية. |
| `app/src/main/res/values/firebase_applet_config.xml` | `205` B | **غير مستثنى** | لم يُقرأ محتواه. راجعه يدوياً قبل أي رفع إلى مستودع **عام** (في `baseline-v0-info.txt` نُبّه لذلك أيضاً). |
| `.baseline-manifests/` (ويشمل `project_snapshot.tar.gz`) | ~`1.31M` | **غير مستثنى — يجب الانتباه!** | **أضف `.baseline-manifests/` إلى `.gitignore`** حتى لا يُرفع أرشيف ثنائي بحجم `1.3M` إلى Git (مع بقاء النسخة محفوظة محلياً). |
| `.build-outputs/` (ويشمل `app-debug.apk`) | `33M` | المجلد غير مذكور (لكن `*.apk` مستثنى) | يُنصح بإضافة `.build-outputs/` إلى `.gitignore`. |
| `app/build/outputs/apk/debug/app-debug.apk` | `33M` | **مستثنى** (`*.apk` و`/build`) | سليم — لا يُرفع إلى Git. |
| أنماط مفاتيح صلبة داخل الكود (`app/src`, `.github`, `docs`) | — | فحص تلقائي بالعد فقط | **`0` تطابقات** لأنماط `AIza...` / `PRIVATE KEY` / `ghp_...` / `sk-...`. |

### 4. حالة الملفات المعدّلة والإضافية (مقارنةً بمانيفست نقطة الاستعادة `245` ملفاً)

- **دون تغيير:** `208` ملفات.
- **معدّلة:** `37` ملفاً (تشمل تعديلات `P3.2.2–P3.2.4` و`Phase A.1` في المستودعات والـ ViewModels وقواعد الصلاحيات والاختبارات و`PROMOTIONAL_PROTOTYPE_KNOWN_LIMITATIONS.md`).
- **مفقودة من المانيفست:** `0`.
- **ملفات مصدر/تقارير جديدة خارج المانيفست (غير المحظورة):** `9` ملفات:
  - `P3_2_2_CLOSURE_REPORT.md`، `P3_2_3_CLOSURE_REPORT.md`، `P3_2_4_CLOSURE_REPORT.md`
  - `PHASE_A_INDEPENDENT_CLOSURE_AUDIT.md`، `PHASE_A1_PRE_DEMO_HARDENING_REPORT.md`، `PHASE_B0_HUMAN_VALIDATION_PLAN.md`
  - `PROMOTIONAL_PROTOTYPE_FINAL_READINESS_REPORT.md`، `PROMOTIONAL_PROTOTYPE_FINAL_TEST_REPORT.md`
  - `app/src/test/java/com/iraqischool/platform/P32PhaseAAcceptanceTest.kt`
- **ملاحظة:** ملف التقرير الحالي `GITHUB_RECOVERY_AND_RELEASE_AUDIT.md` سيضاف فوق ذلك بعد إنشائه الآن.

### 5. جاهزية سير عمل GitHub Actions (`.github/workflows/build-apk.yml`)

- **الملف موجود ومُعدّ بشكل نظيف وآمن:**
  - يعمل على `push` للفرع `main` (مع `paths-ignore: ["**/*.md"]`) و`workflow_dispatch`.
  - يولّد `debug.keystore` مؤقتاً أثناء CI فقط إذا لم يوجد.
  - يستعيد `app/google-services.json` من **`secrets.GOOGLE_SERVICES_JSON_BASE64`**، يتحقق من كونه JSON صالحاً، ثم **يحذفه دائماً** في نهاية المهمة (`if: always()`).
  - يشغّل `./gradlew :app:testDebugUnitTest` ثم `./gradlew :app:assembleDebug` ويرفع `iraqi-school-platform-debug-apk` كـ Artifact لمدة 30 يوماً.
- **ملاحظة مهمة حول CI:** بما أن هذا الملف لا يُضمّن `google-services.json` في المستودع، فيجب إضافة السر `GOOGLE_SERVICES_JSON_BASE64` في إعدادات مستودع GitHub (`Settings → Secrets and variables → Actions`) حتى ينجح البناء السحابي. كما يُلاحظ أن Workflow يشغّل اختبارات Robolectric دون خيار offline، مما قد يستغرق وقتاً إضافياً لتنزيل تبعيات Robolectric في أول تشغيل (لكن `setup-gradle@v4` يخزّنها مؤقتاً).

---

## ثالثاً: خطة آمنة مقترحة للنشر على GitHub (بانتظار موافقتك)

> **لم يُنفَّذ أي جزء من هذه الخطة بعد.** تُنفَّذ فقط بعد موافقتك الصريحة:

1. **تأمين نسخة احتياطية خارج بيئة الحاوية:**
   - نزّل `.baseline-manifests/phase_a_restore_20261226/` (أو الأرشيف والمانيفست و`SHA256SUMS.txt`) إلى جهازك الشخصي أو تخزين آمن مستقل خارج `/tmp` وخارج مساحة عمل AI Studio.
2. **تحديث `.gitignore` قبل أي تهيئة Git:**
   - إلغاء التعليق عن `app/google-services.json`.
   - إضافة `.baseline-manifests/` و`.build-outputs/`.
   - الإبقاء على `debug.keystore` و`debug.keystore.base64` و`*.keystore` و`*.apk` و`.env`.
3. **مراجعة يدوية أخيرة للخصوصية قبل الرفع:**
   - اختيار مستودع **Private** (موصى به جداً حالياً).
   - مراجعة `app/src/main/res/values/firebase_applet_config.xml` و`.env.example` يدوياً قبل أي رفع إلى مستودع عام.
4. **اختيار مسار المستودع:**
   - **إن كان هناك مستودع GitHub قديم محفوظ خارج الحاوية:** استنسخه على جهازك وقارِن التغييرات قبل الدفع عليه كفرع جديد (مثلاً `phase-a1-hardened`) دون الكتابة فوق التاريخ القديم.
   - **إن لم يوجد مستودع سابق:** أنشئ مستودعاً جديداً (`Private`) على GitHub، ثم استخدم زر **GitHub** المدمج في AI Studio (أو صدّر ZIP وهيّئ `git init` محلياً على جهازك بعد التأكد من `.gitignore` النظيف).
5. **تهيئة الأسرار والتحقق من CI على GitHub:**
   - أضف `GOOGLE_SERVICES_JSON_BASE64` في `Repository Secrets` على GitHub (قيمة ملف `app/google-services.json` مرمّزة بـ Base64 من جهازك الآمن — لا تضعها في أي ملف أو محادثة).
   - تحقق قبل أول `commit`/`push` عبر `git status` من غياب: `app/google-services.json`، `debug.keystore`، `debug.keystore.base64`، `*.apk`، و`.baseline-manifests/`.
   - شغّل `workflow_dispatch` أو ادفع على `main` وتحقق من نجاح الاختبارات وبناء `iraqi-school-platform-debug-apk` كـ Artifact.
6. **تأمين النقطة المرجعية الجديدة:**
   - أنشئ وسماً واضحاً (Tag) مثل `promotional-prototype-phase-a1` على المستودع الجديد بعد نجاح CI.

---

## الخلاصة النهائية

- **APK للاختبار:** **`app/build/outputs/apk/debug/app-debug.apk` متطابق تماماً** مع بصمة وحجم تقرير Phase A.1 (`33,927,038` بايت، `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f`). لا توفر البيئة رابط HTTP مباشر للتنزيل؛ يُنزَّل من File Explorer في AI Studio أو Export menu.
- **حالة Git:** `.git` مفقود ولا يمكن استعادة التاريخ السابق من داخل الحاوية.
- **الجاهزية للنشر:** **مشروطة (`CONDITIONAL`)** — يلزم أولاً استبعاد `app/google-services.json` و`.baseline-manifests/` و`.build-outputs/` في `.gitignore`، ومراجعة `firebase_applet_config.xml`، والاحتفاظ بنسخة من نقطة الاستعادة خارج الحاوية، ثم النشر إلى مستودع **Private** جديد (أو دمج التغييرات على المستودع الخارجي القديم إن وجد).

**توقف التقرير هنا دون أي تعديل على المشروع أو Git أو APK أو نقاط الاستعادة، بانتظار موافقتك وتوجيهك.**
