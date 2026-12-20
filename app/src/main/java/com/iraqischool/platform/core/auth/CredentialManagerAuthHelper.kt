package com.iraqischool.platform.core.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.iraqischool.platform.R
import com.iraqischool.platform.core.firestore.awaitTask
import com.iraqischool.platform.core.security.EmailHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Unwraps nested [ContextWrapper] instances to find the hosting [Activity] required by
 * Jetpack [CredentialManager].
 */
tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

data class VerifiedGoogleIdentity(
  val uid: String,
  val normalizedEmail: String,
  val displayName: String,
  val isEmailVerified: Boolean,
)

sealed interface GoogleSignInResult {
  data class Success(val identity: VerifiedGoogleIdentity) : GoogleSignInResult
  data object Cancelled : GoogleSignInResult
  data object NoActivityContext : GoogleSignInResult
  data class UnverifiedEmail(val uid: String) : GoogleSignInResult
  data class Failure(val reason: String, val cause: Throwable? = null) : GoogleSignInResult
}

/**
 * Emitted by Firebase Auth state listener to detect external sign-out, session revocation,
 * email-verification loss, or background account switches safely (R8).
 */
sealed interface AuthStateEvent {
  data object SignedOut : AuthStateEvent
  data class UnverifiedSession(val uid: String) : AuthStateEvent
  data class Authenticated(val identity: VerifiedGoogleIdentity) : AuthStateEvent
}

/**
 * Abstraction for clearing Credential Manager and Firebase Auth state so
 * SessionIsolationGuard can be deterministically tested in Robolectric.
 */
interface AuthSessionController {
  val currentUid: String?
  val currentNormalizedEmail: String?
  val isCurrentEmailVerified: Boolean

  suspend fun clearCredentialsAndSignOut(context: Context): Boolean
}

/**
 * Google Sign-In ONLY authentication helper backed by Jetpack Credential Manager
 * and Firebase Auth.
 *
 * Security invariants:
 * - Zero hardcoded OAuth client IDs (reads `R.string.default_web_client_id`).
 * - One credential option per [GetCredentialRequest] for reliable API 36 behavior.
 * - Rejects accounts without verified email (`isEmailVerified == true`).
 * - Handles user cancellation cleanly without reporting an error crash.
 * - Re-throws [CancellationException] for structured concurrency safety.
 * - Never calls `signInAnonymously()` or `signInWithEmailAndPassword()`.
 */
class CredentialManagerAuthHelper : AuthSessionController {

  private fun safeCurrentUser(): FirebaseUser? =
    try {
      Firebase.auth.currentUser
    } catch (e: IllegalStateException) {
      Log.w(TAG, "FirebaseApp is not initialized; treating session as signed out.", e)
      null
    }

  override val currentUid: String?
    get() = safeCurrentUser()?.uid

  override val currentNormalizedEmail: String?
    get() = safeCurrentUser()?.email?.let(EmailHasher::normalizeEmail)

  override val isCurrentEmailVerified: Boolean
    get() = safeCurrentUser()?.isEmailVerified == true

  fun currentVerifiedIdentity(): VerifiedGoogleIdentity? {
    val user = safeCurrentUser() ?: return null
    val email = user.email?.takeIf { it.isNotBlank() } ?: return null
    if (!user.isEmailVerified) return null
    return VerifiedGoogleIdentity(
      uid = user.uid,
      normalizedEmail = EmailHasher.normalizeEmail(email),
      displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "مستخدم",
      isEmailVerified = true,
    )
  }

  /**
   * Registers a [FirebaseAuth.AuthStateListener] safely and returns an unsubscribe lambda.
   * Never throws if [com.google.firebase.FirebaseApp] is not yet initialized.
   */
  fun addAuthStateListener(onStateChanged: (AuthStateEvent) -> Unit): () -> Unit {
    val auth = try {
      Firebase.auth
    } catch (e: IllegalStateException) {
      Log.w(TAG, "FirebaseApp is not initialized; AuthStateListener not registered.", e)
      return {}
    }
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      onStateChanged(mapUserToAuthStateEvent(firebaseAuth.currentUser))
    }
    auth.addAuthStateListener(listener)
    return {
      try {
        auth.removeAuthStateListener(listener)
      } catch (e: IllegalStateException) {
        Log.w(TAG, "Unable to remove AuthStateListener cleanly.", e)
      }
    }
  }

  internal fun mapUserToAuthStateEvent(user: FirebaseUser?): AuthStateEvent {
    if (user == null) return AuthStateEvent.SignedOut
    val email = user.email?.takeIf { it.isNotBlank() }
    if (email == null || !user.isEmailVerified) {
      return AuthStateEvent.UnverifiedSession(user.uid)
    }
    return AuthStateEvent.Authenticated(
      VerifiedGoogleIdentity(
        uid = user.uid,
        normalizedEmail = EmailHasher.normalizeEmail(email),
        displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "مستخدم",
        isEmailVerified = true,
      )
    )
  }

  /**
   * Explicit interactive Google Sign-In triggered by user button tap.
   * Uses [GetSignInWithGoogleOption] as the sole option in the request.
   */
  suspend fun signInInteractive(context: Context): GoogleSignInResult {
    val activity = context.findActivity() ?: return GoogleSignInResult.NoActivityContext
    val serverClientId = resolveWebClientId(context)
      ?: return GoogleSignInResult.Failure("Missing default_web_client_id configuration.")

    val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(option)
      .build()

    return executeCredentialRequest(activity, request)
  }

  /**
   * Optional silent/auto-select sign-in attempt for returning users.
   * Uses [GetGoogleIdOption] as the sole option in the request.
   */
  suspend fun attemptSilentSignIn(
    context: Context,
    filterByAuthorizedAccounts: Boolean = true,
  ): GoogleSignInResult {
    val activity = context.findActivity() ?: return GoogleSignInResult.NoActivityContext
    val serverClientId = resolveWebClientId(context)
      ?: return GoogleSignInResult.Failure("Missing default_web_client_id configuration.")

    val option = GetGoogleIdOption.Builder()
      .setServerClientId(serverClientId)
      .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
      .setAutoSelectEnabled(true)
      .build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(option)
      .build()

    return executeCredentialRequest(activity, request)
  }

  private suspend fun executeCredentialRequest(
    activity: Activity,
    request: GetCredentialRequest,
  ): GoogleSignInResult {
    return try {
      val credentialManager = CredentialManager.create(activity)
      val response = credentialManager.getCredential(
        context = activity,
        request = request,
      )
      val credential = response.credential
      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(
          googleIdTokenCredential.idToken,
          null,
        )
        val authResult = Firebase.auth.signInWithCredential(firebaseCredential).awaitTask()
        val firebaseUser = authResult.user
          ?: return GoogleSignInResult.Failure("Firebase Auth returned a null user.")
        verifyFirebaseUser(firebaseUser)
      } else {
        GoogleSignInResult.Failure("Unsupported credential type returned.")
      }
    } catch (_: GetCredentialCancellationException) {
      Log.w(TAG, "User cancelled Google Sign-In flow.")
      GoogleSignInResult.Cancelled
    } catch (e: GoogleIdTokenParsingException) {
      Log.w(TAG, "Failed to parse Google ID token credential.", e)
      GoogleSignInResult.Failure("Invalid Google ID token response.", e)
    } catch (e: GetCredentialException) {
      Log.w(TAG, "Credential Manager error: ${e.type}", e)
      GoogleSignInResult.Failure("Credential request failed (${e.type}).", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Unexpected error during Google Sign-In.", e)
      GoogleSignInResult.Failure("Authentication error: ${e.message ?: e.javaClass.simpleName}", e)
    }
  }

  private fun verifyFirebaseUser(user: FirebaseUser): GoogleSignInResult {
    val email = user.email?.takeIf { it.isNotBlank() }
      ?: return GoogleSignInResult.Failure("Google account did not supply an email address.")
    if (!user.isEmailVerified) {
      return GoogleSignInResult.UnverifiedEmail(user.uid)
    }
    return GoogleSignInResult.Success(
      VerifiedGoogleIdentity(
        uid = user.uid,
        normalizedEmail = EmailHasher.normalizeEmail(email),
        displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "مستخدم",
        isEmailVerified = true,
      )
    )
  }

  override suspend fun clearCredentialsAndSignOut(context: Context): Boolean =
    withContext(NonCancellable) {
      var credentialsCleared = false
      try {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        credentialsCleared = true
      } catch (e: Exception) {
        Log.w(TAG, "clearCredentialState failed during sign-out.", e)
      }
      try {
        Firebase.auth.signOut()
      } catch (e: Exception) {
        Log.e(TAG, "FirebaseAuth.signOut() failed during sign-out.", e)
        return@withContext false
      }
      credentialsCleared
    }

  private fun resolveWebClientId(context: Context): String? =
    try {
      context.getString(R.string.default_web_client_id).trim().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
      Log.e(TAG, "R.string.default_web_client_id is missing. Check google-services.json.")
      null
    }

  companion object {
    private const val TAG = "Auth"
  }
}
