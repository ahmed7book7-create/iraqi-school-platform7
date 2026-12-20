package com.iraqischool.platform.ui

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.iraqischool.platform.core.audit.ActivityLogger
import com.iraqischool.platform.core.auth.CredentialManagerAuthHelper
import com.iraqischool.platform.core.auth.SessionIsolationGuard
import com.iraqischool.platform.core.auth.SessionStateStore
import com.iraqischool.platform.core.firestore.FirestoreInstanceManager
import com.iraqischool.platform.core.local.AndroidKeystoreDraftCipher
import com.iraqischool.platform.core.local.DraftDatabase
import com.iraqischool.platform.core.local.DraftRepository
import com.iraqischool.platform.core.onboarding.SchoolOnboardingRepository

/**
 * Simple manual Dependency Injection container reusing all P1.4 core security components intact.
 */
class AppContainer(context: Context) {
  internal val appContext: Context = context.applicationContext

  init {
    try {
      if (FirebaseApp.getApps(appContext).isEmpty()) {
        FirebaseApp.initializeApp(appContext)
      }
    } catch (e: Exception) {
      Log.w("AppContainer", "FirebaseApp could not be initialized at startup.", e)
    }
  }

  val firestoreInstanceManager: FirestoreInstanceManager =
    FirestoreInstanceManager.fromContext(appContext)

  val authHelper: CredentialManagerAuthHelper = CredentialManagerAuthHelper()

  val sessionStateStore: SessionStateStore = SessionStateStore(appContext)

  private val draftDatabase: DraftDatabase = DraftDatabase.getInstance(appContext)

  val draftRepository: DraftRepository = DraftRepository(
    draftDao = draftDatabase.draftDao(),
    cipher = AndroidKeystoreDraftCipher(),
    sessionStore = sessionStateStore,
  )

  val sessionIsolationGuard: SessionIsolationGuard = SessionIsolationGuard(
    sessionStore = sessionStateStore,
    firestoreController = firestoreInstanceManager,
    authController = authHelper,
    localDraftWiper = draftRepository,
    cacheDirProvider = { appContext.cacheDir },
  )

  val activityLogger: ActivityLogger = ActivityLogger(firestoreInstanceManager)

  val onboardingRepository: SchoolOnboardingRepository = SchoolOnboardingRepository(
    firestoreInstanceManager = firestoreInstanceManager,
    activityLogger = activityLogger,
  )
}
