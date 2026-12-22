package com.iraqischool.platform.local.ui.education

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.model.SubjectModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> EduDropdownField(
  label: String,
  selectedLabel: String,
  items: List<T>,
  itemLabel: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
      value = selectedLabel,
      onValueChange = {},
      readOnly = true,
      singleLine = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      items.forEach { item ->
        DropdownMenuItem(
          text = { Text(itemLabel(item)) },
          onClick = {
            onSelect(item)
            expanded = false
          },
        )
      }
    }
  }
}

@Composable
fun CreateLessonPlanDialog(
  defaultDateIso: String,
  academicYears: List<LocalAcademicYear>,
  gradeLevels: List<GradeLevelModel>,
  sections: List<SectionModel>,
  subjects: List<SubjectModel>,
  onDismiss: () -> Unit,
  onConfirm: (
    academicYearId: String,
    gradeLevelId: String,
    subjectId: String,
    sectionId: String?,
    title: String,
    unitName: String,
    lessonDateIso: String,
    durationMinutes: Int,
    objectives: String,
    activities: String,
    homework: String,
    status: LessonPlanStatus,
  ) -> Unit,
) {
  var yearId by remember { mutableStateOf(academicYears.firstOrNull { it.isCurrent }?.id ?: academicYears.firstOrNull()?.id.orEmpty()) }
  var gradeId by remember { mutableStateOf(gradeLevels.firstOrNull()?.id.orEmpty()) }
  var subjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  val matchingSections = remember(sections, yearId, gradeId) {
    sections.filter { it.academicYearId == yearId && it.gradeLevelId == gradeId }
  }
  var sectionId by remember { mutableStateOf<String?>(null) }
  var title by remember { mutableStateOf("") }
  var unitName by remember { mutableStateOf("") }
  var dateIso by remember { mutableStateOf(defaultDateIso) }
  var durationText by remember { mutableStateOf("45") }
  var objectives by remember { mutableStateOf("") }
  var activities by remember { mutableStateOf("") }
  var homework by remember { mutableStateOf("") }
  var status by remember { mutableStateOf(LessonPlanStatus.DRAFT) }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("خطة درس جديدة") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it; errorText = null },
          label = { Text("عنوان الدرس") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("plan_title_input"),
        )
        OutlinedTextField(
          value = unitName,
          onValueChange = { unitName = it },
          label = { Text("الوحدة / الفصل") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EduDropdownField(
          label = "العام الدراسي",
          selectedLabel = academicYears.firstOrNull { it.id == yearId }?.label ?: "اختر العام",
          items = academicYears,
          itemLabel = { it.label },
          onSelect = { yearId = it.id; sectionId = null },
        )
        EduDropdownField(
          label = "الصف",
          selectedLabel = gradeLevels.firstOrNull { it.id == gradeId }?.nameAr ?: "اختر الصف",
          items = gradeLevels,
          itemLabel = { it.nameAr },
          onSelect = { gradeId = it.id; sectionId = null },
        )
        if (matchingSections.isNotEmpty()) {
          val options = listOf<SectionModel?>(null) + matchingSections
          EduDropdownField(
            label = "الشعبة (اختياري)",
            selectedLabel = matchingSections.firstOrNull { it.id == sectionId }?.nameAr ?: "جميع شعب الصف",
            items = options,
            itemLabel = { it?.nameAr ?: "جميع شعب الصف" },
            onSelect = { sectionId = it?.id },
          )
        }
        EduDropdownField(
          label = "المادة",
          selectedLabel = subjects.firstOrNull { it.id == subjectId }?.nameAr ?: "اختر المادة",
          items = subjects,
          itemLabel = { it.nameAr },
          onSelect = { subjectId = it.id },
        )
        OutlinedTextField(
          value = dateIso,
          onValueChange = { dateIso = it; errorText = null },
          label = { Text("تاريخ الدرس (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = durationText,
          onValueChange = { durationText = it.filter(Char::isDigit) },
          label = { Text("المدة بالدقائق") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EduDropdownField(
          label = "الحالة",
          selectedLabel = status.labelAr,
          items = LessonPlanStatus.entries,
          itemLabel = { it.labelAr },
          onSelect = { status = it },
        )
        OutlinedTextField(
          value = objectives,
          onValueChange = { objectives = it },
          label = { Text("الأهداف التعليمية") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = activities,
          onValueChange = { activities = it },
          label = { Text("الأنشطة الصفية") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = homework,
          onValueChange = { homework = it },
          label = { Text("الواجب البيتي") },
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val dur = durationText.toIntOrNull()
          if (title.trim().length < 2 || yearId.isBlank() || gradeId.isBlank() || subjectId.isBlank() || dur == null || dur !in 1..240) {
            errorText = "تحقق من العنوان والصف والمادة ومدة الدرس (1–240 دقيقة)."
          } else {
            onConfirm(yearId, gradeId, subjectId, sectionId, title, unitName, dateIso, dur, objectives, activities, homework, status)
          }
        },
        modifier = Modifier.height(48.dp).testTag("plan_save_button"),
      ) { Text("حفظ الخطة") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@Composable
fun CreateQuestionDialog(
  academicYears: List<LocalAcademicYear>,
  gradeLevels: List<GradeLevelModel>,
  subjects: List<SubjectModel>,
  onDismiss: () -> Unit,
  onConfirm: (
    academicYearId: String,
    gradeLevelId: String,
    subjectId: String,
    questionText: String,
    questionType: QuestionType,
    difficulty: QuestionDifficulty,
    optionsText: String,
    correctAnswer: String,
    marks: Double,
  ) -> Unit,
) {
  var yearId by remember { mutableStateOf(academicYears.firstOrNull { it.isCurrent }?.id ?: academicYears.firstOrNull()?.id.orEmpty()) }
  var gradeId by remember { mutableStateOf(gradeLevels.firstOrNull()?.id.orEmpty()) }
  var subjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  var questionText by remember { mutableStateOf("") }
  var qType by remember { mutableStateOf(QuestionType.MULTIPLE_CHOICE) }
  var difficulty by remember { mutableStateOf(QuestionDifficulty.MEDIUM) }
  var optionsText by remember { mutableStateOf("") }
  var correctAnswer by remember { mutableStateOf("") }
  var marksText by remember { mutableStateOf("5") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة سؤال لبنك الأسئلة") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EduDropdownField(
          label = "الصف",
          selectedLabel = gradeLevels.firstOrNull { it.id == gradeId }?.nameAr ?: "اختر الصف",
          items = gradeLevels,
          itemLabel = { it.nameAr },
          onSelect = { gradeId = it.id },
        )
        EduDropdownField(
          label = "المادة",
          selectedLabel = subjects.firstOrNull { it.id == subjectId }?.nameAr ?: "اختر المادة",
          items = subjects,
          itemLabel = { it.nameAr },
          onSelect = { subjectId = it.id },
        )
        EduDropdownField(
          label = "نوع السؤال",
          selectedLabel = qType.labelAr,
          items = QuestionType.entries,
          itemLabel = { it.labelAr },
          onSelect = { qType = it },
        )
        EduDropdownField(
          label = "مستوى الصعوبة",
          selectedLabel = difficulty.labelAr,
          items = QuestionDifficulty.entries,
          itemLabel = { it.labelAr },
          onSelect = { difficulty = it },
        )
        OutlinedTextField(
          value = questionText,
          onValueChange = { questionText = it; errorText = null },
          label = { Text("نص السؤال") },
          modifier = Modifier.fillMaxWidth().testTag("question_text_input"),
        )
        if (qType == QuestionType.MULTIPLE_CHOICE) {
          OutlinedTextField(
            value = optionsText,
            onValueChange = { optionsText = it },
            label = { Text("الخيارات (مفصولة بسطر أو فاصلة)") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        OutlinedTextField(
          value = correctAnswer,
          onValueChange = { correctAnswer = it; errorText = null },
          label = { Text("الإجابة النموذجية") },
          modifier = Modifier.fillMaxWidth().testTag("question_answer_input"),
        )
        OutlinedTextField(
          value = marksText,
          onValueChange = { marksText = it },
          label = { Text("الدرجة (أكبر من 0 حتى 100)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val marks = marksText.trim().toDoubleOrNull()
          if (questionText.trim().length < 5 || correctAnswer.trim().isEmpty() || marks == null || !marks.isFinite() || marks <= 0.0 || marks > 100.0) {
            errorText = "تحقق من نص السؤال والإجابة النموذجية والدرجة (0 < الدرجة ≤ 100)."
          } else {
            onConfirm(yearId, gradeId, subjectId, questionText, qType, difficulty, optionsText, correctAnswer, marks)
          }
        },
        modifier = Modifier.height(48.dp).testTag("question_save_button"),
      ) { Text("حفظ السؤال") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}

@Composable
fun CreateClassroomNoteDialog(
  defaultDateIso: String,
  sections: List<SectionModel>,
  subjects: List<SubjectModel>,
  students: List<StudentModel>,
  onDismiss: () -> Unit,
  onConfirm: (
    sectionId: String,
    subjectId: String,
    studentId: String,
    noteDateIso: String,
    category: AssessmentNoteCategory,
    rating: Int,
    observation: String,
    recommendedAction: String,
  ) -> Unit,
) {
  var sectionId by remember { mutableStateOf(sections.firstOrNull()?.id.orEmpty()) }
  val sectionStudents = remember(students, sectionId) { students.filter { it.sectionId == sectionId && !it.isArchived } }
  var studentId by remember(sectionStudents) { mutableStateOf(sectionStudents.firstOrNull()?.id.orEmpty()) }
  var subjectId by remember { mutableStateOf(subjects.firstOrNull()?.id.orEmpty()) }
  var noteDateIso by remember { mutableStateOf(defaultDateIso) }
  var category by remember { mutableStateOf(AssessmentNoteCategory.PARTICIPATION) }
  var rating by remember { mutableIntStateOf(4) }
  var observation by remember { mutableStateOf("") }
  var recommendedAction by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ملاحظة تقييم صفي جديدة") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EduDropdownField(
          label = "الشعبة",
          selectedLabel = sections.firstOrNull { it.id == sectionId }?.let { "${it.gradeLevelNameAr} — ${it.nameAr}" } ?: "اختر الشعبة",
          items = sections,
          itemLabel = { "${it.gradeLevelNameAr} — ${it.nameAr}" },
          onSelect = { sectionId = it.id },
        )
        EduDropdownField(
          label = "الطالب",
          selectedLabel = sectionStudents.firstOrNull { it.id == studentId }?.fullName ?: "لا يوجد طلاب في الشعبة",
          items = sectionStudents,
          itemLabel = { "${it.fullName} (${it.studentCode})" },
          onSelect = { studentId = it.id },
        )
        EduDropdownField(
          label = "المادة",
          selectedLabel = subjects.firstOrNull { it.id == subjectId }?.nameAr ?: "اختر المادة",
          items = subjects,
          itemLabel = { it.nameAr },
          onSelect = { subjectId = it.id },
        )
        EduDropdownField(
          label = "تصنيف الملاحظة",
          selectedLabel = category.labelAr,
          items = AssessmentNoteCategory.entries,
          itemLabel = { it.labelAr },
          onSelect = { category = it },
        )
        EduDropdownField(
          label = "التقييم (1–5)",
          selectedLabel = "$rating من 5",
          items = listOf(1, 2, 3, 4, 5),
          itemLabel = { "$it من 5" },
          onSelect = { rating = it },
        )
        OutlinedTextField(
          value = noteDateIso,
          onValueChange = { noteDateIso = it },
          label = { Text("التاريخ (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = observation,
          onValueChange = { observation = it; errorText = null },
          label = { Text("الملاحظة الصفية") },
          modifier = Modifier.fillMaxWidth().testTag("note_observation_input"),
        )
        OutlinedTextField(
          value = recommendedAction,
          onValueChange = { recommendedAction = it },
          label = { Text("الإجراء أو التوصية المقترحة") },
          modifier = Modifier.fillMaxWidth(),
        )
        errorText?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (sectionId.isBlank() || studentId.isBlank() || subjectId.isBlank() || observation.trim().length < 3) {
            errorText = "يرجى اختيار الشعبة والطالب والمادة وكتابة ملاحظة واضحة."
          } else {
            onConfirm(sectionId, subjectId, studentId, noteDateIso, category, rating, observation, recommendedAction)
          }
        },
        modifier = Modifier.height(48.dp).testTag("note_save_button"),
      ) { Text("حفظ الملاحظة") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
    },
  )
}
