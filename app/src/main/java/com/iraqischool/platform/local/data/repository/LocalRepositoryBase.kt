package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy

/**
 * Standardized outcome wrapper for all P2.1+ Local-First repositories.
 */
sealed interface LocalRepositoryResult<out T> {
  data class Success<T>(val data: T) : LocalRepositoryResult<T>
  data class Denied(val decision: LocalAccessDecision.Denied) : LocalRepositoryResult<Nothing>
  data class ValidationError(val messageAr: String) : LocalRepositoryResult<Nothing>
  data class NotFound(val messageAr: String) : LocalRepositoryResult<Nothing>
  data class Failure(val messageAr: String, val cause: Throwable? = null) : LocalRepositoryResult<Nothing>
}

/**
 * Shared RBAC helper injected into every Local-First module repository so authorization
 * is ALWAYS verified inside the Repository layer (never UI-only).
 */
interface LocalAuthorizationGuard {
  fun check(
    actorRole: SchoolRole,
    module: SchoolModule,
    action: ModuleAction,
  ): LocalAccessDecision = LocalPermissionPolicy.evaluate(actorRole, module, action)
}

object DefaultLocalAuthorizationGuard : LocalAuthorizationGuard
