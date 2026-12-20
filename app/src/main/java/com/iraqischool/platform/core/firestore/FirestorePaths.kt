package com.iraqischool.platform.core.firestore

import com.iraqischool.platform.core.security.InputValidators

/**
 * Centralized Firestore collection and document path builders matching
 * firebase-blueprint.json and firestore.rules Rev 3.2 1:1.
 */
object FirestorePaths {
  const val PILOT_GRANTS = "pilotGrants"
  const val SCHOOLS = "schools"
  const val MEMBERS = "members"
  const val INVITES = "invites"
  const val ACTIVITY_LOGS = "activityLogs"
  const val USERS = "users"
  const val SCHOOL_LINKS = "schoolLinks"

  fun pilotGrant(grantId: String): String {
    require(InputValidators.isValidId(grantId)) { "Invalid grantId: $grantId" }
    return "$PILOT_GRANTS/$grantId"
  }

  fun school(schoolId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    return "$SCHOOLS/$schoolId"
  }

  fun schoolMembersCollection(schoolId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    return "$SCHOOLS/$schoolId/$MEMBERS"
  }

  fun schoolMember(schoolId: String, uid: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    require(InputValidators.isValidId(uid)) { "Invalid uid: $uid" }
    return "$SCHOOLS/$schoolId/$MEMBERS/$uid"
  }

  fun schoolInvitesCollection(schoolId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    return "$SCHOOLS/$schoolId/$INVITES"
  }

  fun schoolInvite(schoolId: String, inviteId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    require(InputValidators.isValidId(inviteId)) { "Invalid inviteId: $inviteId" }
    return "$SCHOOLS/$schoolId/$INVITES/$inviteId"
  }

  fun schoolActivityLogsCollection(schoolId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    return "$SCHOOLS/$schoolId/$ACTIVITY_LOGS"
  }

  fun schoolActivityLog(schoolId: String, logId: String): String {
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    require(InputValidators.isValidId(logId)) { "Invalid logId: $logId" }
    return "$SCHOOLS/$schoolId/$ACTIVITY_LOGS/$logId"
  }

  fun userSchoolLinksCollection(uid: String): String {
    require(InputValidators.isValidId(uid)) { "Invalid uid: $uid" }
    return "$USERS/$uid/$SCHOOL_LINKS"
  }

  fun userSchoolLink(uid: String, schoolId: String): String {
    require(InputValidators.isValidId(uid)) { "Invalid uid: $uid" }
    require(InputValidators.isValidId(schoolId)) { "Invalid schoolId: $schoolId" }
    return "$USERS/$uid/$SCHOOL_LINKS/$schoolId"
  }
}
