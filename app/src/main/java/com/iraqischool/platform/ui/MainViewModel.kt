package com.iraqischool.platform.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.iraqischool.platform.core.auth.AuthStateEvent
import com.iraqischool.platform.core.auth.CredentialManagerAuthHelper
import com.iraqischool.platform.core.auth.GoogleSignInResult
import com.iraqischool.platform.core.auth.SessionGateDecision
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.auth.VerifiedGoogleIdentity
import com.iraqischool.platform.core.model.SchoolInvite
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.core.onboarding.CreateInviteRequest
import com.iraqischool.platform.core.onboarding.CreateSchoolRequest
import com.iraqischool.platform.core.onboarding.OnboardingDataSource
import com.iraqischool.platform.core.onboarding.OnboardingResult
import com.iraqischool.platform.core.security.PermissionPolicy
import com.iraqischool.platform.core.sync.TeardownReport
import com.iraqischool.platform.core.sync.TeardownStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Abstraction for Google Sign-In UI triggers so MainViewModel can be unit tested cleanly.
 */
interface GoogleAuthGateway {
  fun currentVerifiedIdentity(): VerifiedGoogleIdentity?
  suspend fun signInInteractive(context: Context): GoogleSignInResult
  fun observeAuthState(onStateChanged: (AuthStateEvent) -> Unit): () -> Unit = {}
}

class CredentialManagerGoogleAuthGateway(
  private val helper: CredentialManagerAuthHelper,
) : GoogleAuthGateway {
  override fun currentVerifiedIdentity(): VerifiedGoogleIdentity? = helper.currentVerifiedIdentity()
  override suspend fun signInInteractive(context: Context): GoogleSignInResult =
    helper.signInInteractive(context)
  override fun observeAuthState(onStateChanged: (AuthStateEvent) -> Unit): () -> Unit =
    helper.addAuthStateListener(onStateChanged)
}

/**
 * Phase 1.5 ViewModel managing authentication state, fail-closed session recovery,
 * server-verified school selection, Pilot Grant school creation, invites, and role-scoped home.
 *
 * ZERO mock data is ever returned to fake Firebase success.
 */
class MainViewModel(
  private val onboarding: OnboardingDataSource,
  private val authGateway: GoogleAuthGateway,
  private val sessionIsolationGuard: SessionIsolationGuard,
  private val sessionStateStore: SessionStateStore,
  private val externalRevocationHandler: (suspend () -> TeardownReport)? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AppUiState())
  val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

  @Volatile
  private var isHandlingExternalAuthEvent: Boolean = false
  private val removeAuthStateListener: () -> Unit

  init {
    viewModelScope.launch {
      sessionStateStore.metadataFlow.collect { meta ->
        _uiState.update { it.copy(sessionMetadata = meta) }
      }
    }
    bootstrapSession()
    removeAuthStateListener = authGateway.observeAuthState(::handleAuthStateEvent)
  }

  override fun onCleared() {
    removeAuthStateListener()
    super.onCleared()
  }

  /**
   * Fail-closed handler for background Firebase Auth state changes (R8).
   * Ignores transitions owned by interactive sign-in, intentional sign-out, bootstrap, or recovery.
   */
  internal fun handleAuthStateEvent(event: AuthStateEvent) {
    val state = _uiState.value
    if (state.isBootstrapping || state.isSigningIn || state.isSigningOut || state.isRecoveringWipe) {
      return
    }
    if (isHandlingExternalAuthEvent) return

    val hasActiveIdentity = state.identity != null || state.activeSchoolSession != null
    when (event) {
      AuthStateEvent.SignedOut -> {
        if (!hasActiveIdentity) return
        revokeExternalSession(
          message = "انتهت جلسة المصادقة أو تم سحبها. تم إغلاق الجلسة ومسح البيانات المؤقتة لحماية الحساب.",
          tone = FeedbackTone.WARNING,
        )
      }
      is AuthStateEvent.UnverifiedSession -> {
        if (!hasActiveIdentity) return
        revokeExternalSession(
          message = "لم يعد البريد الإلكتروني للحساب موثّقاً. تم إغلاق الجلسة فوراً.",
          tone = FeedbackTone.ERROR,
        )
      }
      is AuthStateEvent.Authenticated -> {
        val currentUid = state.identity?.uid
        if (currentUid != null && currentUid != event.identity.uid) {
          revokeExternalSession(
            message = "تم رصد تبديل حساب Google في الخلفية. تم عزل بيانات الحساب السابق وإغلاق الجلسة. يرجى تسجيل الدخول بالحساب الجديد.",
            tone = FeedbackTone.WARNING,
          )
        }
      }
    }
  }

  private fun revokeExternalSession(message: String, tone: FeedbackTone) {
    isHandlingExternalAuthEvent = true
    _uiState.update {
      it.copy(
        identity = null,
        activeSchoolSession = null,
        discoveryLinks = emptyList(),
        createSchoolForm = CreateSchoolFormState(),
        acceptInviteForm = AcceptInviteFormState(),
        manageInvites = ManageInvitesState(),
        isVerifyingMembership = false,
        isLoadingSchools = false,
        banner = UserFeedbackBanner(message = message, tone = tone),
      )
    }
    viewModelScope.launch {
      try {
        val report = externalRevocationHandler?.invoke()
        if (report != null) {
          val finalBanner = if (report.status == TeardownStatus.FAILED_WIPE_PENDING) {
            UserFeedbackBanner(
              message = "تم إغلاق الجلسة، لكن المسح المحلي لم يكتمل وستبقى الجلسة القادمة مقفلة لحين إتمام المسح.",
              tone = FeedbackTone.ERROR,
            )
          } else {
            UserFeedbackBanner(message = message, tone = tone)
          }
          _uiState.update {
            it.copy(
              lastTeardownReport = report,
              banner = finalBanner,
            )
          }
        }
      } finally {
        isHandlingExternalAuthEvent = false
      }
    }
  }

  fun bootstrapSession() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBootstrapping = true, banner = null) }
      val meta = sessionStateStore.readSnapshot()
      val existingIdentity = authGateway.currentVerifiedIdentity()

      if (meta.wipePending) {
        _uiState.update {
          it.copy(
            isBootstrapping = false,
            sessionMetadata = meta,
            identity = null,
            activeSchoolSession = null,
          )
        }
        return@launch
      }

      if (existingIdentity == null) {
        _uiState.update {
          it.copy(
            isBootstrapping = false,
            sessionMetadata = meta,
            identity = null,
            activeSchoolSession = null,
          )
        }
        return@launch
      }

      val gate = sessionIsolationGuard.evaluateSessionGate(
        requestedUid = existingIdentity.uid,
        requestedSchoolId = null,
      )
      if (gate == SessionGateDecision.REQUIRE_ACCOUNT_SWITCH_TEARDOWN) {
        _uiState.update {
          it.copy(
            isBootstrapping = false,
            identity = null,
            activeSchoolSession = null,
            banner = UserFeedbackBanner(
              message = "تم رصد تبديل حساب Google عن الجلسة السابقة. يرجى إتمام تنظيف الجلسة ثم تسجيل الدخول.",
              tone = FeedbackTone.WARNING,
            ),
          )
        }
        return@launch
      }

      _uiState.update {
        it.copy(
          isBootstrapping = false,
          sessionMetadata = meta,
          identity = existingIdentity,
        )
      }
      refreshSchoolDiscoveryLinks()
    }
  }

  fun signInWithGoogle(context: Context) {
    if (_uiState.value.isSigningIn || isHandlingExternalAuthEvent) return
    viewModelScope.launch {
      val meta = sessionStateStore.readSnapshot()
      if (meta.wipePending) {
        _uiState.update {
          it.copy(
            banner = UserFeedbackBanner(
              message = "يجب إتمام مسح الجلسة السابقة أولاً قبل تسجيل الدخول.",
              tone = FeedbackTone.WARNING,
            )
          )
        }
        return@launch
      }

      _uiState.update { it.copy(isSigningIn = true, banner = null) }
      when (val result = authGateway.signInInteractive(context)) {
        is GoogleSignInResult.Success -> {
          val identity = result.identity
          val gate = sessionIsolationGuard.evaluateSessionGate(identity.uid, null)
          if (gate == SessionGateDecision.REQUIRE_ACCOUNT_SWITCH_TEARDOWN) {
            // Isolate prior account cleanly before opening the new account session.
            val teardown = sessionIsolationGuard.signOutAndIsolate(context)
            _uiState.update {
              it.copy(
                isSigningIn = false,
                identity = null,
                activeSchoolSession = null,
                lastTeardownReport = teardown,
                banner = UserFeedbackBanner(
                  message = "تم عزل بيانات الحساب السابق بنجاح. اضغط تسجيل الدخول مجدداً لمتابعة الدخول بالحساب الجديد.",
                  tone = FeedbackTone.INFO,
                ),
              )
            }
            return@launch
          }
          val opened = sessionIsolationGuard.openAuthorizedSession(identity.uid, null)
          if (!opened) {
            _uiState.update {
              it.copy(
                isSigningIn = false,
                banner = UserFeedbackBanner(
                  message = "تعذّر فتح الجلسة بسبب حالة أمان معلّقة. يرجى إعادة المحاولة بعد المسح الآمن.",
                  tone = FeedbackTone.ERROR,
                ),
              )
            }
            return@launch
          }
          _uiState.update {
            it.copy(
              isSigningIn = false,
              identity = identity,
              activeSchoolSession = null,
              banner = null,
            )
          }
          refreshSchoolDiscoveryLinks()
        }

        GoogleSignInResult.Cancelled -> {
          _uiState.update {
            it.copy(
              isSigningIn = false,
              banner = UserFeedbackBanner(
                message = "تم إلغاء عملية تسجيل الدخول.",
                tone = FeedbackTone.INFO,
              ),
            )
          }
        }

        GoogleSignInResult.NoActivityContext -> {
          _uiState.update {
            it.copy(
              isSigningIn = false,
              banner = UserFeedbackBanner(
                message = "تعذّر فتح نافذة تسجيل الدخول من السياق الحالي.",
                tone = FeedbackTone.ERROR,
              ),
            )
          }
        }

        is GoogleSignInResult.UnverifiedEmail -> {
          _uiState.update {
            it.copy(
              isSigningIn = false,
              banner = UserFeedbackBanner(
                message = "هذا الحساب لا يملك بريداً إلكترونياً موثّقاً. تم رفض الدخول.",
                tone = FeedbackTone.ERROR,
              ),
            )
          }
        }

        is GoogleSignInResult.Failure -> {
          _uiState.update {
            it.copy(
              isSigningIn = false,
              banner = UserFeedbackBanner(
                message = "فشل تسجيل الدخول عبر Google: ${result.reason}",
                tone = FeedbackTone.ERROR,
              ),
            )
          }
        }
      }
    }
  }

  fun runWipePendingRecovery(context: Context) {
    if (_uiState.value.isRecoveringWipe) return
    viewModelScope.launch {
      _uiState.update { it.copy(isRecoveringWipe = true, banner = null) }
      val report = sessionIsolationGuard.runWipePendingRecovery(context)
      _uiState.update {
        it.copy(
          isRecoveringWipe = false,
          identity = null,
          activeSchoolSession = null,
          discoveryLinks = emptyList(),
          lastTeardownReport = report,
          banner = if (report.status == TeardownStatus.FAILED_WIPE_PENDING) {
            UserFeedbackBanner(
              message = "تعذّر إتمام المسح الكامل للمسودات المحلية. ستبقى الجلسة مقفلة لحين نجاح المسح.",
              tone = FeedbackTone.ERROR,
            )
          } else {
            UserFeedbackBanner(
              message = "اكتمل المسح الآمن للجلسة السابقة. يمكنك تسجيل الدخول الآن.",
              tone = FeedbackTone.SUCCESS,
            )
          },
        )
      }
    }
  }

  fun signOut(context: Context) {
    if (_uiState.value.isSigningOut) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSigningOut = true, banner = null) }
      val report = sessionIsolationGuard.signOutAndIsolate(context)
      val message = when (report.status) {
        TeardownStatus.COMPLETED_CONFIRMED ->
          "تم تسجيل الخروج الآمن ومسح الذاكرة المؤقتة."
        TeardownStatus.COMPLETED_INDETERMINATE_WRITES ->
          "تم تسجيل الخروج، لكن بعض عمليات المزامنة المعلّقة تجاوزت المهلة وتُعد غير محسومة (محمية من التكرار عبر clientOperationId)."
        TeardownStatus.FAILED_WIPE_PENDING ->
          "تم تسجيل الخروج، لكن مسح البيانات المحلية لم يكتمل وستُقفل الجلسة القادمة لحين إتمام المسح."
      }
      _uiState.update {
        it.copy(
          isSigningOut = false,
          identity = null,
          activeSchoolSession = null,
          discoveryLinks = emptyList(),
          createSchoolForm = CreateSchoolFormState(),
          acceptInviteForm = AcceptInviteFormState(),
          manageInvites = ManageInvitesState(),
          lastTeardownReport = report,
          banner = UserFeedbackBanner(
            message = message,
            tone = when (report.status) {
              TeardownStatus.COMPLETED_CONFIRMED -> FeedbackTone.INFO
              TeardownStatus.COMPLETED_INDETERMINATE_WRITES -> FeedbackTone.WARNING
              TeardownStatus.FAILED_WIPE_PENDING -> FeedbackTone.ERROR
            },
          ),
        )
      }
    }
  }

  fun refreshSchoolDiscoveryLinks() {
    val identity = _uiState.value.identity ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingSchools = true, banner = null) }
      when (val res = onboarding.fetchSchoolDiscoveryLinks(identity.uid)) {
        is OnboardingResult.Success -> {
          _uiState.update { it.copy(isLoadingSchools = false, discoveryLinks = res.data) }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              isLoadingSchools = false,
              banner = UserFeedbackBanner(res.error.arabicMessage, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun updateManualSchoolId(value: String) {
    _uiState.update { it.copy(manualSchoolIdInput = value) }
  }

  /**
   * Authoritatively verifies school membership from `/schools/{schoolId}/members/{uid}`
   * and `/schools/{schoolId}` on the server — NEVER trusts `schoolLinks` as authority.
   *
   * Security invariant (R5): NEVER persists `lastAuthorizedSchoolId` in DataStore or triggers
   * `switchSchoolAndIsolate` with the target schoolId until server verification succeeds.
   */
  fun selectAndVerifySchool(context: Context, schoolId: String) {
    val identity = _uiState.value.identity ?: return
    if (_uiState.value.isVerifyingMembership) return
    val cleanId = schoolId.trim()
    viewModelScope.launch {
      _uiState.update { it.copy(isVerifyingMembership = true, banner = null) }
      val currentSchoolId = _uiState.value.activeSchoolSession?.school?.schoolId
      val previousMarkerSchoolId = sessionStateStore.readSnapshot().lastAuthorizedSchoolId
      when (val res = onboarding.verifySchoolMembershipFromServer(cleanId, identity.uid)) {
        is OnboardingResult.Success -> {
          val verifiedSchoolId = res.data.school.schoolId
          val needsSchoolIsolation =
            (currentSchoolId != null && currentSchoolId != verifiedSchoolId) ||
              (!previousMarkerSchoolId.isNullOrBlank() && previousMarkerSchoolId != verifiedSchoolId)
          if (needsSchoolIsolation) {
            val switchReport = sessionIsolationGuard.switchSchoolAndIsolate(context, verifiedSchoolId)
            if (switchReport.status == TeardownStatus.FAILED_WIPE_PENDING) {
              _uiState.update {
                it.copy(
                  isVerifyingMembership = false,
                  activeSchoolSession = null,
                  lastTeardownReport = switchReport,
                  banner = UserFeedbackBanner(
                    message = "تعذّر إتمام تنظيف بيانات المدرسة السابقة. ستبقى الجلسة مقفلة لحين المسح الآمن.",
                    tone = FeedbackTone.ERROR,
                  ),
                )
              }
              return@launch
            }
          }
          val opened = sessionIsolationGuard.openAuthorizedSession(identity.uid, verifiedSchoolId)
          if (!opened) {
            _uiState.update {
              it.copy(
                isVerifyingMembership = false,
                activeSchoolSession = null,
                banner = UserFeedbackBanner(
                  message = "تعذّر فتح جلسة المدرسة بسبب حالة أمان معلّقة. يرجى إتمام المسح الآمن أولاً.",
                  tone = FeedbackTone.ERROR,
                ),
              )
            }
            return@launch
          }
          _uiState.update {
            it.copy(
              isVerifyingMembership = false,
              activeSchoolSession = res.data,
              manageInvites = ManageInvitesState(),
              banner = null,
            )
          }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              isVerifyingMembership = false,
              activeSchoolSession = if (currentSchoolId == null || currentSchoolId == cleanId) null else it.activeSchoolSession,
              banner = UserFeedbackBanner(res.error.arabicMessage, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  fun leaveActiveSchoolToSelector() {
    _uiState.update {
      it.copy(
        activeSchoolSession = null,
        manageInvites = ManageInvitesState(),
        banner = null,
      )
    }
    refreshSchoolDiscoveryLinks()
  }

  // --- Create School (Pilot Grant Allowlist) ---

  fun updateGrantIdInput(value: String) {
    _uiState.update {
      it.copy(
        createSchoolForm = it.createSchoolForm.copy(
          grantIdInput = value,
          verifiedGrant = null,
          errorMessage = null,
        )
      )
    }
  }

  fun updateSchoolNameInput(value: String) {
    _uiState.update {
      it.copy(createSchoolForm = it.createSchoolForm.copy(schoolName = value, errorMessage = null))
    }
  }

  fun updateGovernorateInput(value: String) {
    _uiState.update {
      it.copy(createSchoolForm = it.createSchoolForm.copy(governorate = value, errorMessage = null))
    }
  }

  fun updateDistrictInput(value: String) {
    _uiState.update {
      it.copy(createSchoolForm = it.createSchoolForm.copy(district = value, errorMessage = null))
    }
  }

  fun updateStageTypeInput(value: SchoolStageType) {
    _uiState.update {
      it.copy(createSchoolForm = it.createSchoolForm.copy(stageType = value, errorMessage = null))
    }
  }

  fun verifyPilotGrant() {
    val identity = _uiState.value.identity ?: return
    val grantId = _uiState.value.createSchoolForm.grantIdInput.trim()
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          createSchoolForm = it.createSchoolForm.copy(
            isVerifyingGrant = true,
            verifiedGrant = null,
            errorMessage = null,
          )
        )
      }
      when (val res = onboarding.verifyPilotGrantFromServer(grantId, identity.normalizedEmail)) {
        is OnboardingResult.Success -> {
          _uiState.update {
            it.copy(
              createSchoolForm = it.createSchoolForm.copy(
                isVerifyingGrant = false,
                verifiedGrant = res.data,
                errorMessage = null,
              )
            )
          }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              createSchoolForm = it.createSchoolForm.copy(
                isVerifyingGrant = false,
                verifiedGrant = null,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  fun submitCreateSchool(onSuccess: () -> Unit) {
    val identity = _uiState.value.identity ?: return
    val form = _uiState.value.createSchoolForm
    if (form.verifiedGrant == null) {
      _uiState.update {
        it.copy(
          createSchoolForm = it.createSchoolForm.copy(
            errorMessage = "يجب التحقق من تصريح Pilot Grant متاح من الخادم قبل إنشاء المدرسة."
          )
        )
      }
      return
    }
    if (form.isSubmitting) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(createSchoolForm = it.createSchoolForm.copy(isSubmitting = true, errorMessage = null))
      }
      val res = onboarding.createSchoolWithGrant(
        request = CreateSchoolRequest(
          grantId = form.verifiedGrant.grantId,
          name = form.schoolName,
          governorate = form.governorate,
          district = form.district.ifBlank { null },
          stageType = form.stageType,
        ),
        ownerUid = identity.uid,
        ownerEmailLower = identity.normalizedEmail,
        ownerDisplayName = identity.displayName,
      )
      when (res) {
        is OnboardingResult.Success -> {
          sessionIsolationGuard.openAuthorizedSession(identity.uid, res.data.school.schoolId)
          _uiState.update {
            it.copy(
              createSchoolForm = CreateSchoolFormState(),
              activeSchoolSession = res.data,
              banner = UserFeedbackBanner(
                message = "تم إنشاء المدرسة وتأكيد عضويتك بصفتك مدير المدرسة من الخادم.",
                tone = FeedbackTone.SUCCESS,
              ),
            )
          }
          onSuccess()
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              createSchoolForm = it.createSchoolForm.copy(
                isSubmitting = false,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  // --- Accept / Redeem Invite ---

  fun updateAcceptInviteSchoolId(value: String) {
    _uiState.update {
      it.copy(
        acceptInviteForm = it.acceptInviteForm.copy(
          schoolIdInput = value,
          verifiedPreview = null,
          errorMessage = null,
        )
      )
    }
  }

  fun updateAcceptInviteCode(value: String) {
    _uiState.update {
      it.copy(
        acceptInviteForm = it.acceptInviteForm.copy(
          inviteCodeInput = value,
          verifiedPreview = null,
          errorMessage = null,
        )
      )
    }
  }

  fun verifyInvite() {
    val identity = _uiState.value.identity ?: return
    val form = _uiState.value.acceptInviteForm
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          acceptInviteForm = it.acceptInviteForm.copy(
            isVerifying = true,
            verifiedPreview = null,
            errorMessage = null,
          )
        )
      }
      val res = onboarding.verifyInviteFromServer(
        schoolId = form.schoolIdInput,
        plaintextInviteCode = form.inviteCodeInput,
        verifiedEmailLower = identity.normalizedEmail,
      )
      when (res) {
        is OnboardingResult.Success -> {
          _uiState.update {
            it.copy(
              acceptInviteForm = it.acceptInviteForm.copy(
                isVerifying = false,
                verifiedPreview = res.data,
                errorMessage = null,
              )
            )
          }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              acceptInviteForm = it.acceptInviteForm.copy(
                isVerifying = false,
                verifiedPreview = null,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  fun redeemVerifiedInvite(onSuccess: () -> Unit) {
    val identity = _uiState.value.identity ?: return
    val preview = _uiState.value.acceptInviteForm.verifiedPreview ?: return
    if (_uiState.value.acceptInviteForm.isRedeeming) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(acceptInviteForm = it.acceptInviteForm.copy(isRedeeming = true, errorMessage = null))
      }
      when (val res = onboarding.redeemInvite(
        preview = preview,
        userUid = identity.uid,
        verifiedEmailLower = identity.normalizedEmail,
        displayName = identity.displayName,
      )) {
        is OnboardingResult.Success -> {
          sessionIsolationGuard.openAuthorizedSession(identity.uid, res.data.session.school.schoolId)
          val message = if (res.data.discoveryLinkSynced) {
            "تم قبول الدعوة وتفعيل عضويتك من الخادم."
          } else {
            "تم تفعيل عضويتك من الخادم، لكن تعذّر تحديث فهرس المدارس الشخصي مؤقتاً."
          }
          _uiState.update {
            it.copy(
              acceptInviteForm = AcceptInviteFormState(),
              activeSchoolSession = res.data.session,
              banner = UserFeedbackBanner(
                message = message,
                tone = if (res.data.discoveryLinkSynced) FeedbackTone.SUCCESS else FeedbackTone.WARNING,
              ),
            )
          }
          onSuccess()
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              acceptInviteForm = it.acceptInviteForm.copy(
                isRedeeming = false,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  // --- Principal setting toggle ---

  fun toggleAllowTechAdminInvites(allow: Boolean) {
    val session = _uiState.value.activeSchoolSession ?: return
    if (_uiState.value.isUpdatingTechAdminGate) return
    viewModelScope.launch {
      _uiState.update { it.copy(isUpdatingTechAdminGate = true, banner = null) }
      when (val res = onboarding.updateAllowTechAdminInvites(session.school, session.member, allow)) {
        is OnboardingResult.Success -> {
          _uiState.update {
            it.copy(
              isUpdatingTechAdminGate = false,
              activeSchoolSession = session.copy(school = res.data),
              banner = UserFeedbackBanner(
                message = if (allow) {
                  "تم تفعيل صلاحية دعوات المعلمين والموظفين لمسؤول التقنية."
                } else {
                  "تم تعطيل صلاحية إرسال الدعوات لمسؤول التقنية."
                },
                tone = FeedbackTone.SUCCESS,
              ),
            )
          }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              isUpdatingTechAdminGate = false,
              banner = UserFeedbackBanner(res.error.arabicMessage, FeedbackTone.ERROR),
            )
          }
        }
      }
    }
  }

  // --- Manage Invites (send / list / revoke) ---

  fun loadSchoolInvites() {
    val session = _uiState.value.activeSchoolSession ?: return
    if (!PermissionPolicy.canViewInvites(session.member)) return
    viewModelScope.launch {
      _uiState.update { it.copy(manageInvites = it.manageInvites.copy(isLoading = true, errorMessage = null)) }
      val allowedRoles = allowedInviteRolesFor(session)
      when (val res = onboarding.fetchSchoolInvites(session.school.schoolId, session.member)) {
        is OnboardingResult.Success -> {
          _uiState.update { state ->
            val currentSelected = state.manageInvites.selectedRole
            val safeRole = if (currentSelected in allowedRoles) currentSelected
            else allowedRoles.firstOrNull() ?: SchoolRole.TEACHER
            state.copy(
              manageInvites = state.manageInvites.copy(
                invites = res.data,
                selectedRole = safeRole,
                isLoading = false,
                errorMessage = null,
              )
            )
          }
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              manageInvites = it.manageInvites.copy(
                isLoading = false,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  fun allowedInviteRolesFor(session: com.iraqischool.platform.core.onboarding.VerifiedSchoolSession): List<SchoolRole> =
    SchoolRole.INVITABLE_ROLES.filter { role ->
      PermissionPolicy.canCreateInvite(
        actor = session.member,
        targetRole = role,
        schoolAllowTechAdminInvites = session.school.allowTechAdminInvites,
      )
    }

  fun updateInviteTargetEmail(value: String) {
    _uiState.update {
      it.copy(manageInvites = it.manageInvites.copy(targetEmailInput = value, errorMessage = null))
    }
  }

  fun updateInviteRole(role: SchoolRole) {
    _uiState.update {
      it.copy(manageInvites = it.manageInvites.copy(selectedRole = role, errorMessage = null))
    }
  }

  fun updateInviteExpiryDays(days: Int) {
    _uiState.update {
      it.copy(manageInvites = it.manageInvites.copy(expiryDays = days.coerceIn(1, 14), errorMessage = null))
    }
  }

  fun createInvite() {
    val session = _uiState.value.activeSchoolSession ?: return
    val form = _uiState.value.manageInvites
    if (form.isCreating) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          manageInvites = it.manageInvites.copy(
            isCreating = true,
            lastCreatedInvite = null,
            errorMessage = null,
          )
        )
      }
      val res = onboarding.createInvite(
        request = CreateInviteRequest(
          schoolId = session.school.schoolId,
          targetEmail = form.targetEmailInput,
          role = form.selectedRole,
          expiryDays = form.expiryDays,
        ),
        schoolAllowTechAdminInvites = session.school.allowTechAdminInvites,
        actor = session.member,
      )
      when (res) {
        is OnboardingResult.Success -> {
          _uiState.update {
            it.copy(
              manageInvites = it.manageInvites.copy(
                isCreating = false,
                targetEmailInput = "",
                lastCreatedInvite = res.data,
                errorMessage = null,
              )
            )
          }
          loadSchoolInvites()
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              manageInvites = it.manageInvites.copy(
                isCreating = false,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  fun revokeInvite(invite: SchoolInvite) {
    val session = _uiState.value.activeSchoolSession ?: return
    if (_uiState.value.manageInvites.revokingInviteId != null) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(manageInvites = it.manageInvites.copy(revokingInviteId = invite.inviteId, errorMessage = null))
      }
      when (val res = onboarding.revokeInvite(session.school.schoolId, invite, session.member)) {
        is OnboardingResult.Success -> {
          _uiState.update {
            it.copy(
              manageInvites = it.manageInvites.copy(revokingInviteId = null),
              banner = UserFeedbackBanner("تم إلغاء الدعوة على الخادم.", FeedbackTone.SUCCESS),
            )
          }
          loadSchoolInvites()
        }
        is OnboardingResult.Error -> {
          _uiState.update {
            it.copy(
              manageInvites = it.manageInvites.copy(
                revokingInviteId = null,
                errorMessage = res.error.arabicMessage,
              )
            )
          }
        }
      }
    }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(banner = null) }
  }

  fun dismissLastCreatedInvite() {
    _uiState.update { it.copy(manageInvites = it.manageInvites.copy(lastCreatedInvite = null)) }
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MainViewModel(
        onboarding = container.onboardingRepository,
        authGateway = CredentialManagerGoogleAuthGateway(container.authHelper),
        sessionIsolationGuard = container.sessionIsolationGuard,
        sessionStateStore = container.sessionStateStore,
        externalRevocationHandler = {
          container.sessionIsolationGuard.signOutAndIsolate(container.appContext)
        },
      ) as T
    }
  }
}
