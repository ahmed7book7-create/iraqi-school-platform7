package com.iraqischool.platform.core.onboarding

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.iraqischool.platform.core.audit.ActivityLogger
import com.iraqischool.platform.core.firestore.BatchBudget
import com.iraqischool.platform.core.firestore.FirestoreErrorHandler
import com.iraqischool.platform.core.firestore.FirestoreInstanceManager
import com.iraqischool.platform.core.firestore.FirestorePaths
import com.iraqischool.platform.core.firestore.OperationType
import com.iraqischool.platform.core.firestore.awaitTask
import com.iraqischool.platform.core.model.ActivityEntityType
import com.iraqischool.platform.core.model.GrantStatus
import com.iraqischool.platform.core.model.InviteStatus
import com.iraqischool.platform.core.model.MemberStatus
import com.iraqischool.platform.core.model.PilotGrant
import com.iraqischool.platform.core.model.School
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolMember
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.UserSchoolLink
import com.iraqischool.platform.core.security.EmailHasher
import com.iraqischool.platform.core.security.InputValidators
import com.iraqischool.platform.core.security.PermissionPolicy
import kotlinx.coroutines.CancellationException
import java.security.SecureRandom
import java.util.Date
import java.util.UUID

/**
 * Production Firestore implementation of [OnboardingDataSource].
 *
 * Security invariants enforced here (in addition to authoritative firestore.rules):
 * 1. Uses ONLY [FirestoreInstanceManager] (named database + `MemoryCacheSettings`).
 * 2. Reads critical authorization state (`pilotGrants`, `members`, `schools`, `invites`)
 *    from `Source.SERVER` so stale memory cannot authorize access.
 * 3. NEVER uses `users/{uid}/schoolLinks` as a source of authority.
 * 4. Atomic WriteBatch sizes are strictly guarded by [BatchBudget].
 * 5. Invite codes are hashed with SHA-256 before writing; plaintext codes are returned once in memory.
 */
class SchoolOnboardingRepository(
  private val firestoreInstanceManager: FirestoreInstanceManager,
  private val activityLogger: ActivityLogger,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) : OnboardingDataSource {

  private val secureRandom = SecureRandom()

  override suspend fun fetchSchoolDiscoveryLinks(uid: String): OnboardingResult<List<UserSchoolLink>> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    if (!InputValidators.isValidId(uid)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("معرّف المستخدم غير صالح."))
    }
    val path = FirestorePaths.userSchoolLinksCollection(uid)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val snapshot = db.collection(path).get(Source.SERVER).awaitTask()
      val links = snapshot.documents.mapNotNull { doc ->
        doc.toObject(UserSchoolLink::class.java)?.copy(docSchoolId = doc.id)
      }.sortedBy { it.schoolName }
      OnboardingResult.Success(links)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.LIST, path))
    }
  }

  override suspend fun verifySchoolMembershipFromServer(
    schoolId: String,
    uid: String,
  ): OnboardingResult<VerifiedSchoolSession> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val cleanSchoolId = schoolId.trim()
    if (!InputValidators.isValidId(cleanSchoolId) || !InputValidators.isValidId(uid)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("معرّف المدرسة أو المستخدم غير صالح."))
    }
    val memberPath = FirestorePaths.schoolMember(cleanSchoolId, uid)
    val schoolPath = FirestorePaths.school(cleanSchoolId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val memberSnap = db.document(memberPath).get(Source.SERVER).awaitTask()
      if (!memberSnap.exists()) {
        return OnboardingResult.Error(
          OnboardingError.NotFound("لا توجد عضوية مسجلة لك في هذه المدرسة على الخادم.")
        )
      }
      val member = memberSnap.toObject(SchoolMember::class.java)?.copy(uid = memberSnap.id)
        ?: return OnboardingResult.Error(
          OnboardingError.Unknown("تعذّرت قراءة بيانات العضوية من الخادم.")
        )
      if (member.parsedStatus != MemberStatus.ACTIVE || member.parsedRole == null) {
        return OnboardingResult.Error(OnboardingError.MembershipInactive())
      }

      val schoolSnap = db.document(schoolPath).get(Source.SERVER).awaitTask()
      if (!schoolSnap.exists()) {
        return OnboardingResult.Error(OnboardingError.NotFound("سجل المدرسة غير موجود على الخادم."))
      }
      val school = schoolSnap.toObject(School::class.java)?.copy(schoolId = schoolSnap.id)
        ?: return OnboardingResult.Error(
          OnboardingError.Unknown("تعذّرت قراءة بيانات المدرسة من الخادم.")
        )
      OnboardingResult.Success(VerifiedSchoolSession(school = school, member = member))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.GET, memberPath))
    }
  }

  override suspend fun verifyPilotGrantFromServer(
    grantId: String,
    verifiedEmailLower: String,
  ): OnboardingResult<PilotGrant> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val cleanGrantId = grantId.trim()
    if (!InputValidators.isValidId(cleanGrantId)) {
      return OnboardingResult.Error(
        OnboardingError.ValidationFailed("صيغة معرّف التصريح غير صالحة (أحرف لاتينية وأرقام و _ و - فقط).")
      )
    }
    val path = FirestorePaths.pilotGrant(cleanGrantId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val snap = db.document(path).get(Source.SERVER).awaitTask()
      if (!snap.exists()) {
        return OnboardingResult.Error(
          OnboardingError.NotFound("التصريح غير موجود على الخادم أو ليس مخصصاً لحسابك.")
        )
      }
      val grant = snap.toObject(PilotGrant::class.java)?.copy(grantId = snap.id)
        ?: return OnboardingResult.Error(OnboardingError.Unknown("تعذّرت قراءة بيانات التصريح."))

      if (!EmailHasher.emailsMatch(grant.allowedEmail, verifiedEmailLower)) {
        return OnboardingResult.Error(OnboardingError.EmailMismatch())
      }
      if (grant.parsedStatus != GrantStatus.AVAILABLE) {
        return OnboardingResult.Error(
          OnboardingError.ConflictOrUsed("هذا التصريح مستخدم مسبقاً أو ملغى ولا يمكن إعادة استخدامه.")
        )
      }
      val expiresAt = grant.expiresAt
      if (expiresAt != null && expiresAt.toDate().time <= System.currentTimeMillis()) {
        return OnboardingResult.Error(
          OnboardingError.ExpiredOrUnavailable("انتهت صلاحية هذا التصريح التجريبي.")
        )
      }
      OnboardingResult.Success(grant)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.GET, path, ErrorContext.PILOT_GRANT_LOOKUP))
    }
  }

  override suspend fun createSchoolWithGrant(
    request: CreateSchoolRequest,
    ownerUid: String,
    ownerEmailLower: String,
    ownerDisplayName: String,
  ): OnboardingResult<VerifiedSchoolSession> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val cleanGrantId = request.grantId.trim()
    val cleanName = request.name.trim()
    val cleanGov = request.governorate.trim()
    val cleanDistrict = request.district?.trim()?.takeIf { it.isNotEmpty() }
    val normalizedEmail = EmailHasher.normalizeEmail(ownerEmailLower)
    val cleanDisplayName = ownerDisplayName.trim().ifEmpty { "مدير المدرسة" }

    if (!InputValidators.isValidId(cleanGrantId)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("معرّف التصريح غير صالح."))
    }
    if (!InputValidators.isValidSchoolName(cleanName)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("اسم المدرسة يجب أن يكون بين 2 و120 حرفاً."))
    }
    if (!InputValidators.isValidGovernorate(cleanGov)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("اسم المحافظة يجب أن يكون بين 2 و60 حرفاً."))
    }
    if (!InputValidators.isValidDistrict(cleanDistrict)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("اسم القضاء/المنطقة يجب ألا يتجاوز 60 حرفاً."))
    }
    if (!InputValidators.isValidEmail(normalizedEmail)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("البريد الإلكتروني غير صالح."))
    }

    // Re-verify grant on the server right before committing the atomic batch.
    val grantCheck = verifyPilotGrantFromServer(cleanGrantId, normalizedEmail)
    if (grantCheck is OnboardingResult.Error) return grantCheck

    val schoolId = "sch_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    val opId = "op_school_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    val logId = activityLogger.deterministicLogId(opId, "CREATE_SCHOOL")

    val grantPath = FirestorePaths.pilotGrant(cleanGrantId)
    val schoolPath = FirestorePaths.school(schoolId)
    val memberPath = FirestorePaths.schoolMember(schoolId, ownerUid)
    val linkPath = FirestorePaths.userSchoolLink(ownerUid, schoolId)
    val logPath = FirestorePaths.schoolActivityLog(schoolId, logId)

    BatchBudget.OperationBudget.CREATE_SCHOOL_WITH_GRANT.assertVerifiedAndWithinBudget(plannedWrites = 5)

    return try {
      val db = firestoreInstanceManager.requireInstance()
      val batch = db.batch()

      batch.update(
        db.document(grantPath),
        mapOf(
          "status" to GrantStatus.USED.name,
          "usedByUid" to ownerUid,
          "usedSchoolId" to schoolId,
          "usedAt" to FieldValue.serverTimestamp(),
        ),
      )

      val schoolModel = School(
        name = cleanName,
        governorate = cleanGov,
        district = cleanDistrict,
        stageType = request.stageType?.name,
      )
      batch.set(db.document(schoolPath), schoolModel.toCreateMap(ownerUid = ownerUid, grantId = cleanGrantId))

      val memberModel = SchoolMember()
      batch.set(
        db.document(memberPath),
        memberModel.toCreateMap(
          role = SchoolRole.PRINCIPAL,
          displayName = cleanDisplayName,
          normalizedEmail = normalizedEmail,
          inviteId = null,
        ),
      )

      val linkModel = UserSchoolLink()
      batch.set(
        db.document(linkPath),
        linkModel.toCreateMap(
          schoolId = schoolId,
          schoolName = cleanName,
          role = SchoolRole.PRINCIPAL,
          status = MemberStatus.ACTIVE,
        ),
      )

      batch.set(
        db.document(logPath),
        activityLogger.buildCreateMap(
          actorUid = ownerUid,
          actorRole = SchoolRole.PRINCIPAL,
          action = "CREATE_SCHOOL",
          operationId = opId,
          entityType = ActivityEntityType.SCHOOL,
          entityId = schoolId,
          summary = "إنشاء مدرسة تجريبية بتصريح مسبق",
        ),
      )

      batch.commit().awaitTask()
      verifySchoolMembershipFromServer(schoolId = schoolId, uid = ownerUid)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.WRITE, schoolPath))
    }
  }

  override suspend fun updateAllowTechAdminInvites(
    school: School,
    actor: SchoolMember,
    allow: Boolean,
  ): OnboardingResult<School> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    if (!PermissionPolicy.canToggleTechAdminInvites(actor)) {
      return OnboardingResult.Error(OnboardingError.PermissionDenied("تعديل صلاحية دعوات مسؤول التقنية متاح للمدير فقط."))
    }
    val path = FirestorePaths.school(school.schoolId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      db.document(path).update(
        mapOf(
          "allowTechAdminInvites" to allow,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).awaitTask()
      val refreshed = db.document(path).get(Source.SERVER).awaitTask()
      val updatedSchool = refreshed.toObject(School::class.java)?.copy(schoolId = refreshed.id)
        ?: school.copy(allowTechAdminInvites = allow)
      OnboardingResult.Success(updatedSchool)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.UPDATE, path))
    }
  }

  override suspend fun fetchSchoolInvites(
    schoolId: String,
    actor: SchoolMember,
  ): OnboardingResult<List<SchoolInvite>> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    if (!PermissionPolicy.canViewInvites(actor)) {
      return OnboardingResult.Error(OnboardingError.PermissionDenied())
    }
    val path = FirestorePaths.schoolInvitesCollection(schoolId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val snapshot = db.collection(path)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(MAX_FETCH_INVITES_LIMIT)
        .get(Source.SERVER)
        .awaitTask()
      val invites = snapshot.documents.mapNotNull { doc ->
        doc.toObject(SchoolInvite::class.java)?.copy(inviteId = doc.id)
      }
      OnboardingResult.Success(invites)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.LIST, path))
    }
  }

  override suspend fun createInvite(
    request: CreateInviteRequest,
    schoolAllowTechAdminInvites: Boolean,
    actor: SchoolMember,
  ): OnboardingResult<CreatedInviteOutput> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val normalizedTargetEmail = EmailHasher.normalizeEmail(request.targetEmail)
    if (!InputValidators.isValidEmail(normalizedTargetEmail)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("البريد الإلكتروني للمدعو غير صالح."))
    }
    if (!InputValidators.isValidInviteExpiryDays(request.expiryDays)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("مدة صلاحية الدعوة يجب أن تكون بين 1 و14 يوماً."))
    }
    if (!PermissionPolicy.canCreateInvite(actor, request.role, schoolAllowTechAdminInvites)) {
      return OnboardingResult.Error(
        OnboardingError.PermissionDenied("لا يسمح دورك الحالي بإنشاء دعوة لهذا الدور الوظيفي.")
      )
    }
    val actorRole = actor.parsedRole ?: return OnboardingResult.Error(OnboardingError.PermissionDenied())

    val plaintextCode = generateInviteCode()
    val inviteId = EmailHasher.hashInviteCode(plaintextCode)
    val expiresAtMs = computeInviteExpiresAtEpochMs(
      expiryDays = request.expiryDays,
      nowEpochMs = nowEpochMsProvider(),
    )
    val expiresAtTimestamp = Timestamp(Date(expiresAtMs))

    val opId = "op_inv_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    val logId = activityLogger.deterministicLogId(opId, "CREATE_INVITE")
    val invitePath = FirestorePaths.schoolInvite(request.schoolId, inviteId)
    val logPath = FirestorePaths.schoolActivityLog(request.schoolId, logId)

    BatchBudget.OperationBudget.CREATE_STAFF_INVITE.assertVerifiedAndWithinBudget(plannedWrites = 2)

    return try {
      val db = firestoreInstanceManager.requireInstance()
      val batch = db.batch()
      batch.set(
        db.document(invitePath),
        SchoolInvite().toCreateMap(
          normalizedTargetEmail = normalizedTargetEmail,
          role = request.role,
          createdByUid = actor.uid,
          expiresAt = expiresAtTimestamp,
        ),
      )
      batch.set(
        db.document(logPath),
        activityLogger.buildCreateMap(
          actorUid = actor.uid,
          actorRole = actorRole,
          action = "CREATE_INVITE",
          operationId = opId,
          entityType = ActivityEntityType.SCHOOL_INVITE,
          entityId = inviteId,
          summary = "إنشاء دعوة استخدام واحد لدور ${request.role.name}",
        ),
      )
      batch.commit().awaitTask()
      OnboardingResult.Success(
        CreatedInviteOutput(
          inviteId = inviteId,
          plaintextCode = plaintextCode,
          targetEmail = normalizedTargetEmail,
          role = request.role,
          expiresAtEpochMs = expiresAtMs,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.CREATE, invitePath, ErrorContext.INVITE_CREATE))
    }
  }

  override suspend fun revokeInvite(
    schoolId: String,
    invite: SchoolInvite,
    actor: SchoolMember,
  ): OnboardingResult<Unit> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    if (invite.parsedStatus != InviteStatus.PENDING) {
      return OnboardingResult.Error(OnboardingError.ConflictOrUsed("لا يمكن إلغاء إلا الدعوات قيد الانتظار."))
    }
    if (!PermissionPolicy.canRevokeInvite(actor, actor.uid, invite.createdByUid)) {
      return OnboardingResult.Error(OnboardingError.PermissionDenied("لا تملك صلاحية إلغاء هذه الدعوة."))
    }
    val actorRole = actor.parsedRole ?: return OnboardingResult.Error(OnboardingError.PermissionDenied())

    val opId = "op_rev_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    val logId = activityLogger.deterministicLogId(opId, "REVOKE_INVITE")
    val invitePath = FirestorePaths.schoolInvite(schoolId, invite.inviteId)
    val logPath = FirestorePaths.schoolActivityLog(schoolId, logId)

    return try {
      val db = firestoreInstanceManager.requireInstance()
      val batch = db.batch()
      batch.update(
        db.document(invitePath),
        mapOf(
          "status" to InviteStatus.REVOKED.name,
          "revokedByUid" to actor.uid,
          "revokedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.set(
        db.document(logPath),
        activityLogger.buildCreateMap(
          actorUid = actor.uid,
          actorRole = actorRole,
          action = "REVOKE_INVITE",
          operationId = opId,
          entityType = ActivityEntityType.SCHOOL_INVITE,
          entityId = invite.inviteId,
          summary = "إلغاء دعوة معلقة",
        ),
      )
      batch.commit().awaitTask()
      OnboardingResult.Success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.UPDATE, invitePath))
    }
  }

  override suspend fun verifyInviteFromServer(
    schoolId: String,
    plaintextInviteCode: String,
    verifiedEmailLower: String,
  ): OnboardingResult<VerifiedInvitePreview> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val cleanSchoolId = schoolId.trim()
    val cleanCode = plaintextInviteCode.trim()
    if (!InputValidators.isValidId(cleanSchoolId)) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("معرّف المدرسة غير صالح."))
    }
    if (cleanCode.length < 4) {
      return OnboardingResult.Error(OnboardingError.ValidationFailed("أدخل رمز الدعوة كاملاً."))
    }
    val inviteId = EmailHasher.hashInviteCode(cleanCode)
    val path = FirestorePaths.schoolInvite(cleanSchoolId, inviteId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val snap = db.document(path).get(Source.SERVER).awaitTask()
      if (!snap.exists()) {
        return OnboardingResult.Error(
          OnboardingError.NotFound("لم يُعثر على دعوة مطابقة لهذا الرمز وبريد حسابك.")
        )
      }
      val invite = snap.toObject(SchoolInvite::class.java)?.copy(inviteId = snap.id)
        ?: return OnboardingResult.Error(OnboardingError.Unknown("تعذّرت قراءة بيانات الدعوة."))

      if (!EmailHasher.emailsMatch(invite.targetEmail, verifiedEmailLower)) {
        return OnboardingResult.Error(OnboardingError.EmailMismatch())
      }
      if (invite.parsedStatus != InviteStatus.PENDING) {
        return OnboardingResult.Error(
          OnboardingError.ConflictOrUsed("هذه الدعوة مستخدمة مسبقاً أو ملغاة.")
        )
      }
      val expiresAt = invite.expiresAt
      if (expiresAt == null || expiresAt.toDate().time <= System.currentTimeMillis()) {
        return OnboardingResult.Error(OnboardingError.ExpiredOrUnavailable("انتهت صلاحية هذه الدعوة."))
      }
      val role = invite.parsedRole
      if (role == null || role == SchoolRole.PRINCIPAL) {
        return OnboardingResult.Error(OnboardingError.PermissionDenied("دور الدعوة غير مسموح به."))
      }
      OnboardingResult.Success(
        VerifiedInvitePreview(
          schoolId = cleanSchoolId,
          inviteId = inviteId,
          invite = invite,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.GET, path, ErrorContext.INVITE_LOOKUP))
    }
  }

  /**
   * Redeems a single-use invite atomically against `firestore.rules` Rev 3.2:
   * - Step 1 (atomic batch, 3 writes): consume invite + create member + create activityLog.
   *   (Does NOT depend on reading schoolName before joining, respecting strict read isolation!)
   * - Step 2 (post-join discovery index): reads authoritative school name from server and creates
   *   `/users/{uid}/schoolLinks/{schoolId}` so the school appears in the user's index.
   */
  override suspend fun redeemInvite(
    preview: VerifiedInvitePreview,
    userUid: String,
    verifiedEmailLower: String,
    displayName: String,
  ): OnboardingResult<RedeemInviteResult> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val inviteRole = preview.invite.parsedRole
    if (inviteRole == null || inviteRole == SchoolRole.PRINCIPAL) {
      return OnboardingResult.Error(OnboardingError.PermissionDenied("دور الدعوة غير صالح."))
    }
    val normalizedEmail = EmailHasher.normalizeEmail(verifiedEmailLower)
    val cleanDisplayName = displayName.trim().ifEmpty { "عضو المدرسة" }
    val opId = "op_acc_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    val logId = activityLogger.deterministicLogId(opId, "REDEEM_INVITE")

    val invitePath = FirestorePaths.schoolInvite(preview.schoolId, preview.inviteId)
    val memberPath = FirestorePaths.schoolMember(preview.schoolId, userUid)
    val logPath = FirestorePaths.schoolActivityLog(preview.schoolId, logId)

    BatchBudget.OperationBudget.REDEEM_STAFF_INVITE.assertVerifiedAndWithinBudget(plannedWrites = 3)

    return try {
      val db = firestoreInstanceManager.requireInstance()
      val batch = db.batch()
      batch.update(
        db.document(invitePath),
        mapOf(
          "status" to InviteStatus.CONSUMED.name,
          "consumedByUid" to userUid,
          "consumedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.set(
        db.document(memberPath),
        SchoolMember().toCreateMap(
          role = inviteRole,
          displayName = cleanDisplayName,
          normalizedEmail = normalizedEmail,
          inviteId = preview.inviteId,
        ),
      )
      batch.set(
        db.document(logPath),
        activityLogger.buildCreateMap(
          actorUid = userUid,
          actorRole = inviteRole,
          action = "REDEEM_INVITE",
          operationId = opId,
          entityType = ActivityEntityType.SCHOOL_MEMBER,
          entityId = userUid,
          summary = "قبول دعوة انضمام للدور ${inviteRole.name}",
        ),
      )
      batch.commit().awaitTask()

      val sessionRes = verifySchoolMembershipFromServer(preview.schoolId, userUid)
      if (sessionRes is OnboardingResult.Error) return sessionRes
      val session = (sessionRes as OnboardingResult.Success).data

      // Step 2: Best-effort creation of personal discovery index AFTER authoritative membership exists.
      val linkSynced = try {
        val linkPath = FirestorePaths.userSchoolLink(userUid, session.school.schoolId)
        db.document(linkPath).set(
          UserSchoolLink().toCreateMap(
            schoolId = session.school.schoolId,
            schoolName = session.school.name,
            role = session.role,
            status = MemberStatus.ACTIVE,
          )
        ).awaitTask()
        true
      } catch (e: Throwable) {
        if (e is CancellationException) throw e
        FirestoreErrorHandler.handleFirestoreError(
          e,
          OperationType.CREATE,
          FirestorePaths.userSchoolLink(userUid, session.school.schoolId),
        )
        false
      }

      OnboardingResult.Success(
        RedeemInviteResult(
          session = session,
          discoveryLinkSynced = linkSynced,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.WRITE, memberPath, ErrorContext.INVITE_REDEEM))
    }
  }

  /**
   * Repairs a missing personal discovery index entry (`/users/{uid}/schoolLinks/{schoolId}`)
   * after Step 1 of [redeemInvite] already committed membership on the server (R3).
   * Never touches `invites` or `members`, and skips writing if the document already exists
   * because `firestore.rules` prohibits updates to `schoolLinks`.
   */
  override suspend fun repairDiscoverySchoolLink(
    schoolId: String,
    uid: String,
  ): OnboardingResult<Unit> {
    if (!firestoreInstanceManager.isAcceptingOperations) {
      return OnboardingResult.Error(OnboardingError.SessionClosing())
    }
    val sessionRes = verifySchoolMembershipFromServer(schoolId = schoolId, uid = uid)
    if (sessionRes is OnboardingResult.Error) return sessionRes
    val session = (sessionRes as OnboardingResult.Success).data
    val linkPath = FirestorePaths.userSchoolLink(uid, session.school.schoolId)
    return try {
      val db = firestoreInstanceManager.requireInstance()
      val existing = db.document(linkPath).get(Source.SERVER).awaitTask()
      if (existing.exists()) {
        return OnboardingResult.Success(Unit)
      }
      db.document(linkPath).set(
        UserSchoolLink().toCreateMap(
          schoolId = session.school.schoolId,
          schoolName = session.school.name,
          role = session.role,
          status = MemberStatus.ACTIVE,
        )
      ).awaitTask()
      OnboardingResult.Success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      OnboardingResult.Error(mapException(e, OperationType.CREATE, linkPath))
    }
  }

  private fun generateInviteCode(): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val part1 = buildString(4) { repeat(4) { append(alphabet[secureRandom.nextInt(alphabet.length)]) } }
    val part2 = buildString(4) { repeat(4) { append(alphabet[secureRandom.nextInt(alphabet.length)]) } }
    return "IRQ-$part1-$part2"
  }

  internal enum class ErrorContext {
    GENERAL,
    PILOT_GRANT_LOOKUP,
    INVITE_LOOKUP,
    INVITE_CREATE,
    INVITE_REDEEM,
  }

  internal fun mapException(
    exception: Throwable,
    operationType: OperationType,
    path: String,
    context: ErrorContext = ErrorContext.GENERAL,
  ): OnboardingError {
    val info = FirestoreErrorHandler.handleFirestoreError(exception, operationType, path)
    val code = FirestoreErrorHandler.extractFirestoreException(exception)?.code
    return mapFirestoreErrorCode(code = code, context = context, fallbackCode = info.code)
  }

  companion object {
    const val INVITE_MAX_EXPIRY_DAYS = 14
    const val DAY_MS = 86_400_000L

    /**
     * Safety margin subtracted when creating maximum-duration (14-day) invites so small positive
     * device clock skew (up to +5 minutes ahead of server time) does not trigger
     * `expiresAt <= request.time + duration.value(14, 'd')` rejection (R2).
     */
    const val INVITE_CLOCK_SKEW_BUFFER_MS = 5 * 60 * 1000L

    /** Bounded server-side query limit for listing school invitations (R10). */
    const val MAX_FETCH_INVITES_LIMIT = 50L

    internal fun computeInviteExpiresAtEpochMs(
      expiryDays: Int,
      nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
      val durationMs = expiryDays.toLong() * DAY_MS
      val bufferMs = if (expiryDays >= INVITE_MAX_EXPIRY_DAYS) INVITE_CLOCK_SKEW_BUFFER_MS else 0L
      return nowEpochMs + durationMs - bufferMs
    }

    /**
     * Maps Firestore error codes into neutral, non-enumerating Arabic user messages (R7).
     * Never exposes document existence, owner email, or internal Firestore paths.
     */
    internal fun mapFirestoreErrorCode(
      code: FirebaseFirestoreException.Code?,
      context: ErrorContext = ErrorContext.GENERAL,
      fallbackCode: String? = code?.name,
    ): OnboardingError = when (code) {
      FirebaseFirestoreException.Code.PERMISSION_DENIED ->
        when (context) {
          ErrorContext.PILOT_GRANT_LOOKUP ->
            OnboardingError.PermissionDenied(
              "تعذّر الوصول إلى التصريح التجريبي. قد يكون المعرّف غير صحيح، أو غير مخصص لحسابك الحالي، أو غير متاح. يرجى التأكد من المعرّف والبريد الإلكتروني الموثّق."
            )
          ErrorContext.INVITE_LOOKUP ->
            OnboardingError.PermissionDenied(
              "تعذّر الوصول إلى الدعوة. قد يكون معرّف المدرسة أو رمز الدعوة غير صحيح، أو أن الدعوة غير مخصصة لبريدك الحالي، أو لم تعد قيد الانتظار."
            )
          ErrorContext.INVITE_CREATE ->
            OnboardingError.PermissionDenied(
              "رفض الخادم إنشاء الدعوة. تحقق من صلاحية دورك، أو تفعيل صلاحية مسؤول التقنية، أو صحة مدة الصلاحية (بحد أقصى 14 يوماً)."
            )
          ErrorContext.INVITE_REDEEM ->
            OnboardingError.PermissionDenied(
              "رفض الخادم قبول الدعوة. قد تكون مستخدمة أو ملغاة أو منتهية الصلاحية، أو سبق تسجيل عضويتك في هذه المدرسة."
            )
          ErrorContext.GENERAL ->
            OnboardingError.PermissionDenied()
        }
      FirebaseFirestoreException.Code.NOT_FOUND ->
        OnboardingError.NotFound()
      FirebaseFirestoreException.Code.UNAVAILABLE,
      FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
        OnboardingError.NetworkUnavailable()
      FirebaseFirestoreException.Code.ABORTED,
      FirebaseFirestoreException.Code.ALREADY_EXISTS,
      FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
        OnboardingError.ConflictOrUsed("تعذّر تنفيذ العملية بسبب تعارض في حالة السجل أو أنه استُخدم مسبقاً.")
      FirebaseFirestoreException.Code.UNAUTHENTICATED ->
        OnboardingError.PermissionDenied("انتهت صلاحية جلسة المصادقة. يرجى تسجيل الدخول مجدداً.")
      else ->
        OnboardingError.Unknown("حدث خطأ غير متوقع من الخادم (${fallbackCode ?: "UNKNOWN"}).")
    }
  }
}
