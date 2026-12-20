const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const crypto = require("node:crypto");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const PRINCIPAL_A_UID = "uid_principal_a";
const PRINCIPAL_A_EMAIL = "principal.a@iraqischool.iq";
const PRINCIPAL_B_UID = "uid_principal_b";
const PRINCIPAL_B_EMAIL = "principal.b@iraqischool.iq";
const VICE_UID = "uid_vice_a";
const VICE_EMAIL = "vice.a@iraqischool.iq";
const TECH_UID = "uid_tech_a";
const TECH_EMAIL = "tech.a@iraqischool.iq";
const TEACHER_UID = "uid_teacher_a";
const TEACHER_EMAIL = "teacher.a@iraqischool.iq";
const OUTSIDER_UID = "uid_outsider";
const OUTSIDER_EMAIL = "outsider@iraqischool.iq";

const sha256 = (value) =>
  crypto.createHash("sha256").update(value.trim().toLowerCase()).digest("hex");

const GRANT_A_ID = sha256(PRINCIPAL_A_EMAIL);
const GRANT_B_ID = sha256(PRINCIPAL_B_EMAIL);

let testEnv;

// Note: @firebase/rules-unit-testing@5.0.1 does not directly export FieldValue/Timestamp,
// and standalone `firebase` / `firebase/firestore` packages are not installed in this container.
// We isolate access to one helper with a fail-fast guard. In standalone GitHub CI with `firebase`
// installed, prefer documented `import { serverTimestamp, Timestamp } from "firebase/firestore"`.
function getFv(db) {
  const fv = db?._appCompat?.firebase?.firestore?.FieldValue;
  assert.ok(fv && typeof fv.serverTimestamp === "function", "FieldValue.serverTimestamp unavailable on test db");
  return fv;
}

function getTs(db) {
  const ts = db?._appCompat?.firebase?.firestore?.Timestamp;
  assert.ok(ts && typeof ts.fromDate === "function", "Timestamp.fromDate unavailable on test db");
  return ts;
}

function verifiedDb(uid, email) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: true })
    .firestore();
}

function unverifiedDb(uid, email) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: false })
    .firestore();
}

async function seedGrant(grantId, email, overrides = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("pilotGrants")
      .doc(grantId)
      .set({
        allowedEmail: email.toLowerCase(),
        status: "AVAILABLE",
        issuedNote: "P1.3 local test grant",
        ...overrides,
      });
  });
}

async function createSchoolViaTx(db, { uid, email, displayName, grantId, schoolId, schoolName, governorate = "Baghdad", opId = `op_${schoolId}` }) {
  const fv = getFv(db);
  const grantRef = db.collection("pilotGrants").doc(grantId);
  const schoolRef = db.collection("schools").doc(schoolId);
  const memberRef = schoolRef.collection("members").doc(uid);
  const linkRef = db.collection("users").doc(uid).collection("schoolLinks").doc(schoolId);
  const logRef = schoolRef.collection("activityLogs").doc(opId);

  return db.runTransaction(async (tx) => {
    await tx.get(grantRef);
    tx.update(grantRef, {
      status: "USED",
      usedByUid: uid,
      usedSchoolId: schoolId,
      usedAt: fv.serverTimestamp(),
    });
    tx.set(schoolRef, {
      name: schoolName,
      governorate,
      status: "PILOT_ACTIVE",
      ownerUid: uid,
      grantId,
      allowTechAdminInvites: false,
      createdAt: fv.serverTimestamp(),
      updatedAt: fv.serverTimestamp(),
    });
    tx.set(memberRef, {
      role: "PRINCIPAL",
      status: "ACTIVE",
      displayName,
      email: email.toLowerCase(),
      createdAt: fv.serverTimestamp(),
      updatedAt: fv.serverTimestamp(),
    });
    tx.set(linkRef, {
      schoolId,
      schoolName,
      role: "PRINCIPAL",
      status: "ACTIVE",
      joinedAt: fv.serverTimestamp(),
    });
    tx.set(logRef, {
      actorUid: uid,
      actorRole: "PRINCIPAL",
      action: "CREATE_SCHOOL",
      operationId: opId,
      entityType: "SCHOOL",
      entityId: schoolId,
      summary: "Created pilot school",
      source: "CLIENT_APP",
      createdAt: fv.serverTimestamp(),
    });
  });
}

async function createInvite(db, { schoolId, inviteId, creatorUid, targetEmail, role, daysValid = 7, extra = {} }) {
  const fv = getFv(db);
  const Ts = getTs(db);
  const expiresAt = Ts.fromDate(new Date(Date.now() + daysValid * 24 * 60 * 60 * 1000));
  return db
    .collection("schools")
    .doc(schoolId)
    .collection("invites")
    .doc(inviteId)
    .set({
      targetEmail: targetEmail.toLowerCase(),
      role,
      status: "PENDING",
      maxUses: 1,
      createdByUid: creatorUid,
      createdAt: fv.serverTimestamp(),
      expiresAt,
      ...extra,
    });
}

async function redeemInviteViaTx(db, { schoolId, schoolName, inviteId, uid, email, displayName, role, opId = `redeem_${uid}_${inviteId.slice(0, 8)}` }) {
  const fv = getFv(db);
  const schoolRef = db.collection("schools").doc(schoolId);
  const inviteRef = schoolRef.collection("invites").doc(inviteId);
  const memberRef = schoolRef.collection("members").doc(uid);
  const linkRef = db.collection("users").doc(uid).collection("schoolLinks").doc(schoolId);
  const logRef = schoolRef.collection("activityLogs").doc(opId);

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(inviteRef);
    const inv = snap.data();
    tx.update(inviteRef, {
      status: "CONSUMED",
      consumedByUid: uid,
      consumedAt: fv.serverTimestamp(),
    });
    tx.set(memberRef, {
      role: role ?? inv?.role ?? "TEACHER",
      status: "ACTIVE",
      displayName,
      email: email.toLowerCase(),
      inviteId,
      createdAt: fv.serverTimestamp(),
      updatedAt: fv.serverTimestamp(),
    });
    tx.set(linkRef, {
      schoolId,
      schoolName,
      role: role ?? inv?.role ?? "TEACHER",
      status: "ACTIVE",
      joinedAt: fv.serverTimestamp(),
    });
    tx.set(logRef, {
      actorUid: uid,
      actorRole: role ?? inv?.role ?? "TEACHER",
      action: "REDEEM_INVITE",
      operationId: opId,
      entityType: "SCHOOL_MEMBER",
      entityId: uid,
      summary: "Joined via invite",
      source: "CLIENT_APP",
      createdAt: fv.serverTimestamp(),
    });
  });
}

async function setupSchoolA() {
  await seedGrant(GRANT_A_ID, PRINCIPAL_A_EMAIL);
  const dbA = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);
  await createSchoolViaTx(dbA, {
    uid: PRINCIPAL_A_UID,
    email: PRINCIPAL_A_EMAIL,
    displayName: "مدير مدرسة النور",
    grantId: GRANT_A_ID,
    schoolId: "school_a",
    schoolName: "ثانوية النور الأهلية",
  });
  return dbA;
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// ============================================================================
// 1. AUTHENTICATION, EMAIL VERIFICATION & DEFAULT DENY
// ============================================================================
test("1. Unauthenticated and unverified users are denied across all collections", async () => {
  await setupSchoolA();
  const unauth = testEnv.unauthenticatedContext().firestore();
  const unverified = unverifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);

  await assertFails(unauth.collection("schools").doc("school_a").get());
  await assertFails(unauth.collection("pilotGrants").doc(GRANT_A_ID).get());
  await assertFails(unverified.collection("schools").doc("school_a").get());
  await assertFails(unverified.collection("pilotGrants").doc(GRANT_A_ID).get());
  await assertFails(
    unverified.collection("users").doc(PRINCIPAL_A_UID).collection("schoolLinks").get()
  );
  // Unmapped future collections stay closed by catch-all default deny
  const dbA = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);
  await assertFails(dbA.collection("schools").doc("school_a").collection("students").get());
  await assertFails(dbA.collection("schools").doc("school_a").collection("payments").get());
});

// ============================================================================
// 2. PILOT GRANTS: ATOMICITY, CONCURRENCY RACE & ABUSE TESTS
// ============================================================================
test("2. Pilot Grant: valid atomic transaction creates school, member, link, log & consumes grant", async () => {
  await seedGrant(GRANT_A_ID, PRINCIPAL_A_EMAIL);
  const dbA = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);

  await assertSucceeds(dbA.collection("pilotGrants").doc(GRANT_A_ID).get());
  await assertFails(dbA.collection("pilotGrants").get()); // list forbidden
  await assertFails(dbA.collection("pilotGrants").doc("self_grant").set({
    allowedEmail: PRINCIPAL_A_EMAIL,
    status: "AVAILABLE",
  })); // client create forbidden
  await assertFails(dbA.collection("pilotGrants").doc(GRANT_A_ID).delete());

  await assertSucceeds(
    createSchoolViaTx(dbA, {
      uid: PRINCIPAL_A_UID,
      email: PRINCIPAL_A_EMAIL,
      displayName: "مدير النور",
      grantId: GRANT_A_ID,
      schoolId: "school_a",
      schoolName: "ثانوية النور",
    })
  );

  // Verify final DB state
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const grant = (await db.collection("pilotGrants").doc(GRANT_A_ID).get()).data();
    const school = (await db.collection("schools").doc("school_a").get()).data();
    const member = (await db.collection("schools").doc("school_a").collection("members").doc(PRINCIPAL_A_UID).get()).data();
    assert.equal(grant.status, "USED");
    assert.equal(grant.usedSchoolId, "school_a");
    assert.equal(grant.usedByUid, PRINCIPAL_A_UID);
    assert.equal(school.grantId, GRANT_A_ID);
    assert.equal(member.role, "PRINCIPAL");
  });
});

test("3. Pilot Grant: concurrent race to create 2 schools with 1 grant allows ONLY 1 and distinguishes error code", async () => {
  await seedGrant(GRANT_A_ID, PRINCIPAL_A_EMAIL);
  const db1 = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);
  const db2 = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);

  const race = await Promise.allSettled([
    createSchoolViaTx(db1, {
      uid: PRINCIPAL_A_UID,
      email: PRINCIPAL_A_EMAIL,
      displayName: "مدير",
      grantId: GRANT_A_ID,
      schoolId: "school_race_1",
      schoolName: "مدرسة السباق الأولى",
      opId: "op_race_1",
    }),
    createSchoolViaTx(db2, {
      uid: PRINCIPAL_A_UID,
      email: PRINCIPAL_A_EMAIL,
      displayName: "مدير",
      grantId: GRANT_A_ID,
      schoolId: "school_race_2",
      schoolName: "مدرسة السباق الثانية",
      opId: "op_race_2",
    }),
  ]);

  const fulfilled = race.filter((r) => r.status === "fulfilled");
  const rejected = race.filter((r) => r.status === "rejected");
  assert.equal(fulfilled.length, 1, `Expected 1 fulfilled, got ${fulfilled.length}`);
  assert.equal(rejected.length, 1, `Expected 1 rejected, got ${rejected.length}`);

  const raceErrorCode = rejected[0].reason?.code || rejected[0].reason?.message || "unknown";
  console.log(`[RACE_DIAG] PilotGrant losing tx error.code = ${raceErrorCode}`);
  assert.ok(
    ["permission-denied", "aborted"].includes(raceErrorCode),
    `Expected permission-denied or aborted, got: ${raceErrorCode}`
  );

  // Follow-up independent attempt MUST fail strictly with permission-denied (NOT aborted)
  let followUpCode = null;
  try {
    await createSchoolViaTx(db1, {
      uid: PRINCIPAL_A_UID,
      email: PRINCIPAL_A_EMAIL,
      displayName: "مدير",
      grantId: GRANT_A_ID,
      schoolId: "school_race_3",
      schoolName: "مدرسة ثالثة بعد السباق",
      opId: "op_race_3",
    });
  } catch (err) {
    followUpCode = err?.code;
  }
  console.log(`[RACE_DIAG] PilotGrant follow-up tx error.code = ${followUpCode}`);
  assert.equal(followUpCode, "permission-denied");

  // Authoritative final DB state check: exactly 1 school, 0 orphans
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const s1 = await db.collection("schools").doc("school_race_1").get();
    const s2 = await db.collection("schools").doc("school_race_2").get();
    const s3 = await db.collection("schools").doc("school_race_3").get();
    const grant = (await db.collection("pilotGrants").doc(GRANT_A_ID).get()).data();
    const createdSchools = [s1, s2, s3].filter((s) => s.exists);
    assert.equal(createdSchools.length, 1);
    assert.equal(s3.exists, false);
    assert.equal(grant.status, "USED");
    assert.equal(grant.usedSchoolId, createdSchools[0].id);

    const loserId = createdSchools[0].id === "school_race_1" ? "school_race_2" : "school_race_1";
    const orphanMember = await db.collection("schools").doc(loserId).collection("members").doc(PRINCIPAL_A_UID).get();
    const orphanLink = await db.collection("users").doc(PRINCIPAL_A_UID).collection("schoolLinks").doc(loserId).get();
    assert.equal(orphanMember.exists, false);
    assert.equal(orphanLink.exists, false);
  });
});

test("4. Pilot Grant: wrong email, revoked, expired, orphan school, and mismatched bindings fail", async () => {
  // Wrong email
  await seedGrant(GRANT_A_ID, PRINCIPAL_A_EMAIL);
  const outsider = verifiedDb(OUTSIDER_UID, OUTSIDER_EMAIL);
  await assertFails(outsider.collection("pilotGrants").doc(GRANT_A_ID).get());
  await assertFails(
    createSchoolViaTx(outsider, {
      uid: OUTSIDER_UID,
      email: OUTSIDER_EMAIL,
      displayName: "مخترق",
      grantId: GRANT_A_ID,
      schoolId: "school_x",
      schoolName: "مدرسة مزورة",
    })
  );

  // Orphan school without consuming grant
  const dbA = verifiedDb(PRINCIPAL_A_UID, PRINCIPAL_A_EMAIL);
  const fv = getFv(dbA);
  await assertFails(
    dbA.collection("schools").doc("school_orphan").set({
      name: "مدرسة يتيمة",
      governorate: "Basra",
      status: "PILOT_ACTIVE",
      ownerUid: PRINCIPAL_A_UID,
      grantId: GRANT_A_ID,
      allowTechAdminInvites: false,
      createdAt: fv.serverTimestamp(),
      updatedAt: fv.serverTimestamp(),
    })
  );

  // Expired grant
  const expGrantId = sha256("expired@iraqischool.iq");
  await seedGrant(expGrantId, "expired@iraqischool.iq", {
    expiresAt: getTs(dbA).fromDate(new Date(Date.now() - 60_000)),
  });
  const expDb = verifiedDb("uid_exp", "expired@iraqischool.iq");
  await assertFails(
    createSchoolViaTx(expDb, {
      uid: "uid_exp",
      email: "expired@iraqischool.iq",
      displayName: "منتهي",
      grantId: expGrantId,
      schoolId: "school_exp",
      schoolName: "مدرسة منتهية",
    })
  );

  // Revoked grant
  const revGrantId = sha256("revoked@iraqischool.iq");
  await seedGrant(revGrantId, "revoked@iraqischool.iq", { status: "REVOKED" });
  const revDb = verifiedDb("uid_rev", "revoked@iraqischool.iq");
  await assertFails(
    createSchoolViaTx(revDb, {
      uid: "uid_rev",
      email: "revoked@iraqischool.iq",
      displayName: "ملغى",
      grantId: revGrantId,
      schoolId: "school_rev",
      schoolName: "مدرسة ملغاة",
    })
  );
});

// ============================================================================
// 3. SERVER TIMESTAMP STRICT EQUALITY (== request.time)
// ============================================================================
test("5. Strict Server Timestamp (== request.time): rejects backdated, future, integer, string & createdAt mutation", async () => {
  const dbA = await setupSchoolA();
  const fv = getFv(dbA);
  const inviteId = sha256("CODE_TS_1");
  const expiresAt = getTs(dbA).fromDate(new Date(Date.now() + 3 * 24 * 60 * 60 * 1000));
  const baseInvite = {
    targetEmail: TEACHER_EMAIL,
    role: "TEACHER",
    status: "PENDING",
    maxUses: 1,
    createdByUid: PRINCIPAL_A_UID,
    expiresAt,
  };

  // Valid serverTimestamp()
  await assertSucceeds(
    dbA.collection("schools").doc("school_a").collection("invites").doc(inviteId).set({
      ...baseInvite,
      createdAt: fv.serverTimestamp(),
    })
  );

  // Backdated fake timestamp (-10s)
  await assertFails(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("CODE_TS_OLD")).set({
      ...baseInvite,
      createdAt: new Date(Date.now() - 10_000),
    })
  );

  // Future fake timestamp (+60s)
  await assertFails(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("CODE_TS_FUT")).set({
      ...baseInvite,
      createdAt: new Date(Date.now() + 60_000),
    })
  );

  // Integer epoch & string
  await assertFails(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("CODE_TS_INT")).set({
      ...baseInvite,
      createdAt: Date.now(),
    })
  );
  await assertFails(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("CODE_TS_STR")).set({
      ...baseInvite,
      createdAt: "2026-12-20T00:00:00Z",
    })
  );

  // Immutable createdAt mutation on school update
  await assertFails(
    dbA.collection("schools").doc("school_a").update({
      name: "تعديل مع تغيير وقت الإنشاء",
      createdAt: fv.serverTimestamp(),
      updatedAt: fv.serverTimestamp(),
    })
  );
});

// ============================================================================
// 4. INVITES, DOUBLE-REDEEM CONCURRENCY, ROLE ESCALATION & REVOCATION
// ============================================================================
test("6. Invite double-redeem concurrent race allows ONLY 1 membership & distinguishes error code", async () => {
  const dbA = await setupSchoolA();
  const inviteId = sha256("INV_RACE_001");
  await assertSucceeds(
    createInvite(dbA, {
      schoolId: "school_a",
      inviteId,
      creatorUid: PRINCIPAL_A_UID,
      targetEmail: TEACHER_EMAIL,
      role: "TEACHER",
    })
  );

  const teacherDb1 = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  const teacherDb2 = verifiedDb(TEACHER_UID, TEACHER_EMAIL);

  const race = await Promise.allSettled([
    redeemInviteViaTx(teacherDb1, {
      schoolId: "school_a",
      schoolName: "ثانوية النور الأهلية",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم رياضيات",
      role: "TEACHER",
      opId: "redeem_race_1",
    }),
    redeemInviteViaTx(teacherDb2, {
      schoolId: "school_a",
      schoolName: "ثانوية النور الأهلية",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم رياضيات",
      role: "TEACHER",
      opId: "redeem_race_2",
    }),
  ]);

  const fulfilled = race.filter((r) => r.status === "fulfilled");
  const rejected = race.filter((r) => r.status === "rejected");
  assert.equal(fulfilled.length, 1, `Expected 1 fulfilled, got ${fulfilled.length}`);
  assert.equal(rejected.length, 1, `Expected 1 rejected, got ${rejected.length}`);

  const raceCode = rejected[0].reason?.code || rejected[0].reason?.message || "unknown";
  console.log(`[RACE_DIAG] InviteRedeem losing tx error.code = ${raceCode}`);
  assert.ok(["permission-denied", "aborted"].includes(raceCode));

  // Follow-up independent attempt MUST fail strictly with permission-denied
  let followUpCode = null;
  try {
    await redeemInviteViaTx(teacherDb1, {
      schoolId: "school_a",
      schoolName: "ثانوية النور الأهلية",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم رياضيات",
      role: "TEACHER",
      opId: "redeem_race_3",
    });
  } catch (err) {
    followUpCode = err?.code;
  }
  console.log(`[RACE_DIAG] InviteRedeem follow-up tx error.code = ${followUpCode}`);
  assert.equal(followUpCode, "permission-denied");

  // Authoritative DB check
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const inv = (await db.collection("schools").doc("school_a").collection("invites").doc(inviteId).get()).data();
    const mem = (await db.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).get()).data();
    const link = (await db.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").get()).data();
    assert.equal(inv.status, "CONSUMED");
    assert.equal(inv.consumedByUid, TEACHER_UID);
    assert.equal(mem.role, "TEACHER");
    assert.equal(mem.inviteId, inviteId);
    assert.equal(link.role, "TEACHER");
  });
});

test("7. Membership revocation immediately blocks ALL school access even with stale schoolLink", async () => {
  const dbA = await setupSchoolA();
  const inviteId = sha256("INV_TEACHER_REV");
  await createInvite(dbA, {
    schoolId: "school_a",
    inviteId,
    creatorUid: PRINCIPAL_A_UID,
    targetEmail: TEACHER_EMAIL,
    role: "TEACHER",
  });

  const teacherDb = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  await assertSucceeds(
    redeemInviteViaTx(teacherDb, {
      schoolId: "school_a",
      schoolName: "ثانوية النور الأهلية",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم",
      role: "TEACHER",
    })
  );

  // Access works while ACTIVE
  await assertSucceeds(teacherDb.collection("schools").doc("school_a").get());
  await assertSucceeds(teacherDb.collection("schools").doc("school_a").collection("members").get());

  // Principal revokes teacher
  const fv = getFv(dbA);
  await assertSucceeds(
    dbA.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).update({
      role: "TEACHER",
      status: "REVOKED",
      updatedByUid: PRINCIPAL_A_UID,
      updatedAt: fv.serverTimestamp(),
    })
  );

  // Immediate total revocation (even though schoolLink still exists as ACTIVE)
  await assertFails(teacherDb.collection("schools").doc("school_a").get());
  await assertFails(teacherDb.collection("schools").doc("school_a").collection("members").get());
  await assertFails(teacherDb.collection("schools").doc("school_a").collection("activityLogs").get());
  await assertFails(
    teacherDb.collection("schools").doc("school_a").collection("activityLogs").doc("log_after_revoke").set({
      actorUid: TEACHER_UID,
      actorRole: "TEACHER",
      action: "TEST",
      operationId: "op_rev_1",
      entityType: "SCHOOL",
      entityId: "school_a",
      source: "CLIENT_APP",
      createdAt: fv.serverTimestamp(),
    })
  );

  // Cannot re-register using a brand-new valid invite while revoked doc exists
  const inv2 = sha256("INV_REJOIN_BLOCK");
  await createInvite(dbA, {
    schoolId: "school_a",
    inviteId: inv2,
    creatorUid: PRINCIPAL_A_UID,
    targetEmail: TEACHER_EMAIL,
    role: "TEACHER",
  });
  await assertFails(
    redeemInviteViaTx(teacherDb, {
      schoolId: "school_a",
      schoolName: "ثانوية النور الأهلية",
      inviteId: inv2,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم",
      role: "TEACHER",
      opId: "op_rejoin",
    })
  );
});

test("8. Prevent unauthorized leadership changes, TECH_ADMIN escalation, and invalid invites", async () => {
  const dbA = await setupSchoolA();
  const fv = getFv(dbA);

  // Principal cannot invite PRINCIPAL role or >14 days or maxUses != 1 or shadow field
  await assertFails(
    createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_P"), creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "PRINCIPAL" })
  );
  await assertFails(
    createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_LONG"), creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER", daysValid: 30 })
  );
  await assertFails(
    createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_MULTI"), creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER", extra: { maxUses: 5 } })
  );
  await assertFails(
    createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_GHOST"), creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER", extra: { isAdmin: true } })
  );

  // Invite & join VICE_PRINCIPAL and TECH_ADMIN
  const invVice = sha256("INV_VICE");
  const invTech = sha256("INV_TECH");
  await createInvite(dbA, { schoolId: "school_a", inviteId: invVice, creatorUid: PRINCIPAL_A_UID, targetEmail: VICE_EMAIL, role: "VICE_PRINCIPAL" });
  await createInvite(dbA, { schoolId: "school_a", inviteId: invTech, creatorUid: PRINCIPAL_A_UID, targetEmail: TECH_EMAIL, role: "TECH_ADMIN" });

  const viceDb = verifiedDb(VICE_UID, VICE_EMAIL);
  const techDb = verifiedDb(TECH_UID, TECH_EMAIL);
  await assertSucceeds(redeemInviteViaTx(viceDb, { schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: invVice, uid: VICE_UID, email: VICE_EMAIL, displayName: "معاون", role: "VICE_PRINCIPAL" }));
  await assertSucceeds(redeemInviteViaTx(techDb, { schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: invTech, uid: TECH_UID, email: TECH_EMAIL, displayName: "مسؤول تقني", role: "TECH_ADMIN" }));

  // VICE_PRINCIPAL may invite TEACHER only
  await assertSucceeds(createInvite(viceDb, { schoolId: "school_a", inviteId: sha256("VICE_T"), creatorUid: VICE_UID, targetEmail: TEACHER_EMAIL, role: "TEACHER" }));
  await assertFails(createInvite(viceDb, { schoolId: "school_a", inviteId: sha256("VICE_ACC"), creatorUid: VICE_UID, targetEmail: OUTSIDER_EMAIL, role: "ACCOUNTANT" }));

  // TECH_ADMIN blocked when allowTechAdminInvites == false
  await assertFails(createInvite(techDb, { schoolId: "school_a", inviteId: sha256("TECH_OFF"), creatorUid: TECH_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER" }));
  // TECH_ADMIN cannot enable allowTechAdminInvites on school
  await assertFails(techDb.collection("schools").doc("school_a").update({ allowTechAdminInvites: true, updatedAt: fv.serverTimestamp() }));

  // Principal enables allowTechAdminInvites -> TECH_ADMIN can invite TEACHER/ADMIN_STAFF ONLY
  await assertSucceeds(dbA.collection("schools").doc("school_a").update({ allowTechAdminInvites: true, updatedAt: fv.serverTimestamp() }));
  await assertSucceeds(createInvite(techDb, { schoolId: "school_a", inviteId: sha256("TECH_T"), creatorUid: TECH_UID, targetEmail: "t2@iraqischool.iq", role: "TEACHER" }));
  await assertSucceeds(createInvite(techDb, { schoolId: "school_a", inviteId: sha256("TECH_S"), creatorUid: TECH_UID, targetEmail: "s2@iraqischool.iq", role: "ADMIN_STAFF" }));
  await assertFails(createInvite(techDb, { schoolId: "school_a", inviteId: sha256("TECH_VP"), creatorUid: TECH_UID, targetEmail: "vp2@iraqischool.iq", role: "VICE_PRINCIPAL" }));
  await assertFails(createInvite(techDb, { schoolId: "school_a", inviteId: sha256("TECH_ACC"), creatorUid: TECH_UID, targetEmail: "acc@iraqischool.iq", role: "ACCOUNTANT" }));

  // Principal cannot promote someone else to PRINCIPAL or change own role
  await assertFails(dbA.collection("schools").doc("school_a").collection("members").doc(VICE_UID).update({
    role: "PRINCIPAL", status: "ACTIVE", updatedByUid: PRINCIPAL_A_UID, updatedAt: fv.serverTimestamp(),
  }));
  await assertFails(dbA.collection("schools").doc("school_a").collection("members").doc(PRINCIPAL_A_UID).update({
    role: "TEACHER", status: "ACTIVE", updatedByUid: PRINCIPAL_A_UID, updatedAt: fv.serverTimestamp(),
  }));
  // TECH_ADMIN / VICE_PRINCIPAL cannot modify member roles
  await assertFails(techDb.collection("schools").doc("school_a").collection("members").doc(VICE_UID).update({
    role: "TEACHER", status: "REVOKED", updatedByUid: TECH_UID, updatedAt: fv.serverTimestamp(),
  }));
  await assertFails(viceDb.collection("schools").doc("school_a").collection("members").doc(TECH_UID).update({
    role: "TEACHER", status: "ACTIVE", updatedByUid: VICE_UID, updatedAt: fv.serverTimestamp(),
  }));

  // Role escalation during invite redemption blocked
  const invEscal = sha256("INV_ESCAL");
  await createInvite(dbA, { schoolId: "school_a", inviteId: invEscal, creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER" });
  const outsiderDb = verifiedDb(OUTSIDER_UID, OUTSIDER_EMAIL);
  await assertFails(redeemInviteViaTx(outsiderDb, {
    schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: invEscal,
    uid: OUTSIDER_UID, email: OUTSIDER_EMAIL, displayName: "مخترق", role: "PRINCIPAL",
  }));

  // Principal can revoke pending invite; outsider cannot redeem revoked invite
  await assertSucceeds(dbA.collection("schools").doc("school_a").collection("invites").doc(invEscal).update({
    status: "REVOKED", revokedByUid: PRINCIPAL_A_UID, revokedAt: fv.serverTimestamp(),
  }));
  await assertFails(redeemInviteViaTx(outsiderDb, {
    schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: invEscal,
    uid: OUTSIDER_UID, email: OUTSIDER_EMAIL, displayName: "مخترق", role: "TEACHER",
  }));
});

// ============================================================================
// 5. SCHOOL LINKS & ACTIVITY LOGS SPOOFING PREVENTION
// ============================================================================
test("9. Prevent schoolLinks spoofing, modification, and cross-user reading", async () => {
  const dbA = await setupSchoolA();
  const fv = getFv(dbA);
  const outsiderDb = verifiedDb(OUTSIDER_UID, OUTSIDER_EMAIL);

  // Outsider cannot read principal's schoolLinks
  await assertFails(outsiderDb.collection("users").doc(PRINCIPAL_A_UID).collection("schoolLinks").get());
  // Outsider cannot spoof a schoolLink to school_a without membership
  await assertFails(outsiderDb.collection("users").doc(OUTSIDER_UID).collection("schoolLinks").doc("school_a").set({
    schoolId: "school_a", schoolName: "ثانوية النور الأهلية", role: "PRINCIPAL", status: "ACTIVE", joinedAt: fv.serverTimestamp(),
  }));
  // Principal cannot update or delete own schoolLink
  await assertFails(dbA.collection("users").doc(PRINCIPAL_A_UID).collection("schoolLinks").doc("school_a").update({
    schoolName: "اسم مزور",
  }));
  await assertFails(dbA.collection("users").doc(PRINCIPAL_A_UID).collection("schoolLinks").doc("school_a").delete());

  // Cannot spoof schoolName during invite redemption tx
  const invName = sha256("INV_LINK_NAME");
  await createInvite(dbA, { schoolId: "school_a", inviteId: invName, creatorUid: PRINCIPAL_A_UID, targetEmail: TEACHER_EMAIL, role: "TEACHER" });
  const teacherDb = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  await assertFails(redeemInviteViaTx(teacherDb, {
    schoolId: "school_a", schoolName: "اسم مدرسة مزور", inviteId: invName,
    uid: TEACHER_UID, email: TEACHER_EMAIL, displayName: "معلم", role: "TEACHER",
  }));
});

test("10. Prevent activityLogs actorRole/actorUid/source spoofing and mutation", async () => {
  const dbA = await setupSchoolA();
  const inv = sha256("INV_LOG_T");
  await createInvite(dbA, { schoolId: "school_a", inviteId: inv, creatorUid: PRINCIPAL_A_UID, targetEmail: TEACHER_EMAIL, role: "TEACHER" });
  const teacherDb = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  await assertSucceeds(redeemInviteViaTx(teacherDb, {
    schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: inv,
    uid: TEACHER_UID, email: TEACHER_EMAIL, displayName: "معلم", role: "TEACHER",
  }));

  const fv = getFv(teacherDb);
  // TEACHER spoofing actorRole = PRINCIPAL -> MUST FAIL
  await assertFails(
    teacherDb.collection("schools").doc("school_a").collection("activityLogs").doc("spoof_role").set({
      actorUid: TEACHER_UID, actorRole: "PRINCIPAL", action: "FAKE", operationId: "op_spoof_1",
      entityType: "SCHOOL", entityId: "school_a", source: "CLIENT_APP", createdAt: fv.serverTimestamp(),
    })
  );
  // TEACHER spoofing actorUid = PRINCIPAL_A_UID -> MUST FAIL
  await assertFails(
    teacherDb.collection("schools").doc("school_a").collection("activityLogs").doc("spoof_uid").set({
      actorUid: PRINCIPAL_A_UID, actorRole: "TEACHER", action: "FAKE", operationId: "op_spoof_2",
      entityType: "SCHOOL", entityId: "school_a", source: "CLIENT_APP", createdAt: fv.serverTimestamp(),
    })
  );
  // TEACHER spoofing source = SERVER_BACKEND -> MUST FAIL
  await assertFails(
    teacherDb.collection("schools").doc("school_a").collection("activityLogs").doc("spoof_src").set({
      actorUid: TEACHER_UID, actorRole: "TEACHER", action: "FAKE", operationId: "op_spoof_3",
      entityType: "SCHOOL", entityId: "school_a", source: "SERVER_BACKEND", createdAt: fv.serverTimestamp(),
    })
  );
  // TEACHER cannot read activityLogs
  await assertFails(teacherDb.collection("schools").doc("school_a").collection("activityLogs").get());
  // Valid log by TEACHER with exact role succeeds
  await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").collection("activityLogs").doc("valid_t_log").set({
      actorUid: TEACHER_UID, actorRole: "TEACHER", action: "VIEW_ROSTER", operationId: "op_valid_t",
      entityType: "SCHOOL", entityId: "school_a", source: "CLIENT_APP", createdAt: fv.serverTimestamp(),
    })
  );
  // PRINCIPAL can read activityLogs, cannot update/delete
  await assertSucceeds(dbA.collection("schools").doc("school_a").collection("activityLogs").get());
  await assertFails(dbA.collection("schools").doc("school_a").collection("activityLogs").doc("valid_t_log").update({ summary: "tampered" }));
  await assertFails(dbA.collection("schools").doc("school_a").collection("activityLogs").doc("valid_t_log").delete());
});

// ============================================================================
// 6. CROSS-SCHOOL ISOLATION (SCHOOL A vs SCHOOL B) & ACCESS-CALL BUDGET CHECK
// ============================================================================
test("11. Complete cross-school isolation between School A and School B", async () => {
  const dbA = await setupSchoolA();
  await seedGrant(GRANT_B_ID, PRINCIPAL_B_EMAIL);
  const dbB = verifiedDb(PRINCIPAL_B_UID, PRINCIPAL_B_EMAIL);
  await assertSucceeds(
    createSchoolViaTx(dbB, {
      uid: PRINCIPAL_B_UID, email: PRINCIPAL_B_EMAIL, displayName: "مدير الأمل",
      grantId: GRANT_B_ID, schoolId: "school_b", schoolName: "إعدادية الأمل",
    })
  );

  // Add TECH_ADMIN to School A and verify zero cross-school access to School B
  const invTech = sha256("INV_TECH_ISO");
  await createInvite(dbA, { schoolId: "school_a", inviteId: invTech, creatorUid: PRINCIPAL_A_UID, targetEmail: TECH_EMAIL, role: "TECH_ADMIN" });
  const techA = verifiedDb(TECH_UID, TECH_EMAIL);
  await assertSucceeds(redeemInviteViaTx(techA, {
    schoolId: "school_a", schoolName: "ثانوية النور الأهلية", inviteId: invTech,
    uid: TECH_UID, email: TECH_EMAIL, displayName: "تقني أ", role: "TECH_ADMIN",
  }));

  for (const attacker of [dbA, techA]) {
    await assertFails(attacker.collection("schools").doc("school_b").get());
    await assertFails(attacker.collection("schools").doc("school_b").collection("members").get());
    await assertFails(attacker.collection("schools").doc("school_b").collection("invites").get());
    await assertFails(attacker.collection("schools").doc("school_b").collection("activityLogs").get());
    await assertFails(createInvite(attacker, {
      schoolId: "school_b", inviteId: sha256("CROSS_INV"), creatorUid: PRINCIPAL_A_UID, targetEmail: OUTSIDER_EMAIL, role: "TEACHER",
    }));
  }

  // Also ensure list on root /schools is globally forbidden
  await assertFails(dbA.collection("schools").get());
  await assertFails(dbB.collection("schools").get());
});

// ============================================================================
// 7. NAMED DATABASE RULE-BINDING VERIFICATION (REST)
// ============================================================================
test("12. Named database path (ai-studio-android-b64b1a47-8408-4e3f-8613-b66124dbe5cc) enforces loaded firestore.rules", async () => {
  await setupSchoolA();
  const namedDbId = "ai-studio-android-b64b1a47-8408-4e3f-8613-b66124dbe5cc";
  const url = `http://${emulatorHost}:${emulatorPort}/v1/projects/${PROJECT_ID}/databases/${namedDbId}/documents/schools/school_a`;
  const resp = await fetch(url);
  const body = await resp.json();
  assert.equal(resp.status, 403, `Expected 403 PERMISSION_DENIED on named DB, got ${resp.status}`);
  assert.equal(body?.error?.status, "PERMISSION_DENIED");
  assert.ok(
    String(body?.error?.message || "").includes("L182") ||
      String(body?.error?.message || "").includes("L6"),
    `Expected rule line reference from firestore.rules, got: ${body?.error?.message}`
  );
});

// ============================================================================
// 8. P1.7.2 TARGETED INTEGRATION TESTS (R2, R3, R7, R10, R11)
// ============================================================================
async function redeemInviteStep1Batch3(db, { schoolId, inviteId, uid, email, displayName, role, opId = `op_acc_${uid}_${inviteId.slice(0, 8)}` }) {
  const fv = getFv(db);
  const schoolRef = db.collection("schools").doc(schoolId);
  const inviteRef = schoolRef.collection("invites").doc(inviteId);
  const memberRef = schoolRef.collection("members").doc(uid);
  const logRef = schoolRef.collection("activityLogs").doc(`log_${opId}_redeem_invite`);

  const batch = db.batch();
  batch.update(inviteRef, {
    status: "CONSUMED",
    consumedByUid: uid,
    consumedAt: fv.serverTimestamp(),
  });
  batch.set(memberRef, {
    role,
    status: "ACTIVE",
    displayName,
    email: email.toLowerCase(),
    inviteId,
    createdAt: fv.serverTimestamp(),
    updatedAt: fv.serverTimestamp(),
  });
  batch.set(logRef, {
    actorUid: uid,
    actorRole: role,
    action: "REDEEM_INVITE",
    operationId: opId,
    entityType: "SCHOOL_MEMBER",
    entityId: uid,
    summary: `Accepted invite for ${role}`,
    source: "CLIENT_APP",
    createdAt: fv.serverTimestamp(),
  });
  return batch.commit();
}

test("13. R3: exact Kotlin 2-step redeemInvite (batch(3) then standalone schoolLinks.set) succeeds", async () => {
  const dbA = await setupSchoolA();
  const inviteId = sha256("INV_TWO_STEP_OK");
  await assertSucceeds(
    createInvite(dbA, {
      schoolId: "school_a",
      inviteId,
      creatorUid: PRINCIPAL_A_UID,
      targetEmail: TEACHER_EMAIL,
      role: "TEACHER",
    })
  );

  const teacherDb = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  // Pre-join invite verification (matching Kotlin verifyInviteFromServer)
  const inviteSnap = await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").collection("invites").doc(inviteId).get()
  );
  assert.equal(inviteSnap.data().role, "TEACHER");

  // Step 1: atomic WriteBatch with EXACTLY 3 writes (no schoolLinks write yet)
  await assertSucceeds(
    redeemInviteStep1Batch3(teacherDb, {
      schoolId: "school_a",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلمة لغة عربية",
      role: "TEACHER",
      opId: "op_two_step_ok",
    })
  );

  // Verify authoritative membership and school name from server (matching Kotlin verifySchoolMembershipFromServer)
  const memberSnap = await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).get()
  );
  const schoolSnap = await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").get()
  );
  assert.equal(memberSnap.data().status, "ACTIVE");
  assert.equal(schoolSnap.data().name, "ثانوية النور الأهلية");

  // Step 2: standalone schoolLinks.set() using authoritative server data
  const fv = getFv(teacherDb);
  await assertSucceeds(
    teacherDb.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").set({
      schoolId: "school_a",
      schoolName: schoolSnap.data().name,
      role: memberSnap.data().role,
      status: memberSnap.data().status,
      joinedAt: fv.serverTimestamp(),
    })
  );

  // Verify final DB state
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const inv = (await db.collection("schools").doc("school_a").collection("invites").doc(inviteId).get()).data();
    const mem = (await db.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).get()).data();
    const link = (await db.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").get()).data();
    const log = (await db.collection("schools").doc("school_a").collection("activityLogs").doc("log_op_two_step_ok_redeem_invite").get()).data();
    assert.equal(inv.status, "CONSUMED");
    assert.equal(inv.consumedByUid, TEACHER_UID);
    assert.equal(mem.role, "TEACHER");
    assert.equal(mem.status, "ACTIVE");
    assert.equal(link.schoolName, "ثانوية النور الأهلية");
    assert.equal(link.role, "TEACHER");
    assert.equal(log.entityType, "SCHOOL_MEMBER");
  });
});

test("14. R3: step 2 failure leaves membership active and allows safe schoolLinks repair without re-consuming invite", async () => {
  const dbA = await setupSchoolA();
  const inviteId = sha256("INV_TWO_STEP_REPAIR");
  await assertSucceeds(
    createInvite(dbA, {
      schoolId: "school_a",
      inviteId,
      creatorUid: PRINCIPAL_A_UID,
      targetEmail: TEACHER_EMAIL,
      role: "TEACHER",
    })
  );

  const teacherDb = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  // Step 1 succeeds atomically
  await assertSucceeds(
    redeemInviteStep1Batch3(teacherDb, {
      schoolId: "school_a",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم علوم",
      role: "TEACHER",
      opId: "op_two_step_repair",
    })
  );

  const fv = getFv(teacherDb);
  // Simulated Step 2 failure (e.g., invalid/mismatched payload or spoofed schoolName)
  await assertFails(
    teacherDb.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").set({
      schoolId: "school_a",
      schoolName: "اسم غير مطابق",
      role: "TEACHER",
      status: "ACTIVE",
      joinedAt: fv.serverTimestamp(),
    })
  );
  // Verify Step 1 remained committed and link is still absent
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const inv = (await db.collection("schools").doc("school_a").collection("invites").doc(inviteId).get()).data();
    const mem = await db.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).get();
    const link = await db.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").get();
    assert.equal(inv.status, "CONSUMED");
    assert.equal(mem.exists, true);
    assert.equal(link.exists, false);
  });

  // Repair Step 2 using authoritative server read — MUST succeed without touching invite/member
  const memberSnap = await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").collection("members").doc(TEACHER_UID).get()
  );
  const schoolSnap = await assertSucceeds(
    teacherDb.collection("schools").doc("school_a").get()
  );
  await assertSucceeds(
    teacherDb.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").set({
      schoolId: "school_a",
      schoolName: schoolSnap.data().name,
      role: memberSnap.data().role,
      status: memberSnap.data().status,
      joinedAt: fv.serverTimestamp(),
    })
  );

  // Attempting to re-consume the invite MUST fail strictly with permission-denied
  let reRedeemCode = null;
  try {
    await redeemInviteStep1Batch3(teacherDb, {
      schoolId: "school_a",
      inviteId,
      uid: TEACHER_UID,
      email: TEACHER_EMAIL,
      displayName: "معلم علوم",
      role: "TEACHER",
      opId: "op_two_step_duplicate_attempt",
    });
  } catch (err) {
    reRedeemCode = err?.code;
  }
  assert.equal(reRedeemCode, "permission-denied");

  // schoolLinks update remains forbidden after repair
  await assertFails(
    teacherDb.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").update({
      schoolName: "محاولة تعديل",
    })
  );

  // Verify exactly 1 member document exists for TEACHER_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const membersSnap = await db.collection("schools").doc("school_a").collection("members").get();
    const teacherMembers = membersSnap.docs.filter((d) => d.id === TEACHER_UID);
    assert.equal(teacherMembers.length, 1);
    const link = await db.collection("users").doc(TEACHER_UID).collection("schoolLinks").doc("school_a").get();
    assert.equal(link.exists, true);
    assert.equal(link.data().schoolName, "ثانوية النور الأهلية");
  });
});

test("15. R3: concurrent batch(3) double-redeem race allows ONLY 1 membership", async () => {
  const dbA = await setupSchoolA();
  const inviteId = sha256("INV_BATCH3_RACE");
  await assertSucceeds(
    createInvite(dbA, {
      schoolId: "school_a",
      inviteId,
      creatorUid: PRINCIPAL_A_UID,
      targetEmail: TEACHER_EMAIL,
      role: "TEACHER",
    })
  );

  const teacherDb1 = verifiedDb(TEACHER_UID, TEACHER_EMAIL);
  const teacherDb2 = verifiedDb(TEACHER_UID, TEACHER_EMAIL);

  const race = await Promise.allSettled([
    redeemInviteStep1Batch3(teacherDb1, {
      schoolId: "school_a", inviteId, uid: TEACHER_UID, email: TEACHER_EMAIL,
      displayName: "معلم", role: "TEACHER", opId: "op_b3_race_1",
    }),
    redeemInviteStep1Batch3(teacherDb2, {
      schoolId: "school_a", inviteId, uid: TEACHER_UID, email: TEACHER_EMAIL,
      displayName: "معلم", role: "TEACHER", opId: "op_b3_race_2",
    }),
  ]);

  const fulfilled = race.filter((r) => r.status === "fulfilled");
  const rejected = race.filter((r) => r.status === "rejected");
  assert.equal(fulfilled.length, 1, `Expected 1 fulfilled batch(3), got ${fulfilled.length}`);
  assert.equal(rejected.length, 1, `Expected 1 rejected batch(3), got ${rejected.length}`);
  const losingCode = rejected[0].reason?.code || rejected[0].reason?.message || "unknown";
  console.log(`[RACE_DIAG] Batch3InviteRedeem losing error.code = ${losingCode}`);
  assert.ok(["permission-denied", "aborted"].includes(losingCode));

  let followUpCode = null;
  try {
    await redeemInviteStep1Batch3(teacherDb1, {
      schoolId: "school_a", inviteId, uid: TEACHER_UID, email: TEACHER_EMAIL,
      displayName: "معلم", role: "TEACHER", opId: "op_b3_race_3",
    });
  } catch (err) {
    followUpCode = err?.code;
  }
  console.log(`[RACE_DIAG] Batch3InviteRedeem follow-up error.code = ${followUpCode}`);
  assert.equal(followUpCode, "permission-denied");
});

test("16. R2: 14-day invite clock-skew boundary fails without buffer (+5s) and succeeds with 5-minute safety buffer (+4m)", async () => {
  const dbA = await setupSchoolA();
  const fv = getFv(dbA);
  const Ts = getTs(dbA);
  const dayMs = 86_400_000;
  const bufferMs = 5 * 60 * 1000;
  const baseInvite = {
    targetEmail: TEACHER_EMAIL,
    role: "TEACHER",
    status: "PENDING",
    maxUses: 1,
    createdByUid: PRINCIPAL_A_UID,
    createdAt: fv.serverTimestamp(),
  };

  // Without safety buffer: simulated +5s device clock skew -> exceeds request.time + 14d -> MUST FAIL
  const noBufferSkewedExpires = Ts.fromDate(new Date(Date.now() + 5_000 + 14 * dayMs));
  await assertFails(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("INV_14D_NOSKEW")).set({
      ...baseInvite,
      expiresAt: noBufferSkewedExpires,
    })
  );

  // With Kotlin 5-minute safety buffer: simulated +4m device clock skew -> <= request.time + 14d -> MUST SUCCEED
  const bufferedSkewedExpires = Ts.fromDate(new Date(Date.now() + 4 * 60 * 1000 + 14 * dayMs - bufferMs));
  await assertSucceeds(
    dbA.collection("schools").doc("school_a").collection("invites").doc(sha256("INV_14D_BUFFERED")).set({
      ...baseInvite,
      expiresAt: bufferedSkewedExpires,
    })
  );
});

test("17. R7, R10 & R11: anti-enumeration PERMISSION_DENIED, bounded invites query, and legacy entityType compatibility", async () => {
  const dbA = await setupSchoolA();
  const fv = getFv(dbA);
  const outsiderDb = verifiedDb(OUTSIDER_UID, OUTSIDER_EMAIL);

  // R7: Missing pilotGrant & invite MUST return permission-denied (anti-enumeration)
  let missingGrantCode = null;
  try {
    await outsiderDb.collection("pilotGrants").doc("missing_grant_id_123").get();
  } catch (err) {
    missingGrantCode = err?.code;
  }
  assert.equal(missingGrantCode, "permission-denied");

  let missingInviteCode = null;
  try {
    await outsiderDb.collection("schools").doc("school_a").collection("invites").doc("missing_invite_id_123").get();
  } catch (err) {
    missingInviteCode = err?.code;
  }
  assert.equal(missingInviteCode, "permission-denied");

  // R10: Bounded invites query matching Kotlin fetchSchoolInvites (.orderBy("createdAt", desc).limit(50))
  await assertSucceeds(createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_LIM_1"), creatorUid: PRINCIPAL_A_UID, targetEmail: "i1@iraqischool.iq", role: "TEACHER" }));
  await assertSucceeds(createInvite(dbA, { schoolId: "school_a", inviteId: sha256("INV_LIM_2"), creatorUid: PRINCIPAL_A_UID, targetEmail: "i2@iraqischool.iq", role: "ADMIN_STAFF" }));
  const listed = await assertSucceeds(
    dbA.collection("schools").doc("school_a").collection("invites")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );
  assert.equal(listed.docs.length, 2);
  await assertFails(
    outsiderDb.collection("schools").doc("school_a").collection("invites")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );

  // R11: Both canonical UPPER_SNAKE_CASE and legacy mixed-case entityType remain valid
  for (const [docId, et] of [
    ["log_canonical_school", "SCHOOL"],
    ["log_canonical_invite", "SCHOOL_INVITE"],
    ["log_canonical_member", "SCHOOL_MEMBER"],
    ["log_legacy_school", "School"],
    ["log_legacy_member", "SchoolMember"],
  ]) {
    await assertSucceeds(
      dbA.collection("schools").doc("school_a").collection("activityLogs").doc(docId).set({
        actorUid: PRINCIPAL_A_UID,
        actorRole: "PRINCIPAL",
        action: "COMPAT_CHECK",
        operationId: `op_${docId}`,
        entityType: et,
        entityId: "school_a",
        source: "CLIENT_APP",
        createdAt: fv.serverTimestamp(),
      })
    );
  }
});
