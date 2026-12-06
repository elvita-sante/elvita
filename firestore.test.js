const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "dossoualbert00@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTelemetryCreate(uid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId: uid,
    installUuid: "11111111-2222-4333-8444-555555555555",
    platform: "ANDROID",
    plan: "FREE",
    subscriptionStatus: "ACTIVE",
    firstSeenDay: "2026-12-06",
    lastActiveDay: "2026-12-06",
    appVersion: "1.0.0",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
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

test("Unauthenticated user cannot read or write telemetry_installs or admins", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("telemetry_installs").get());
  await assertFails(
    unauthDb.collection("telemetry_installs").doc(ALICE_UID).set(validTelemetryCreate(ALICE_UID))
  );
  await assertFails(unauthDb.collection("admins").get());
});

test("Authenticated student can create, update own heartbeat, and query own record", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "student.alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).set(validTelemetryCreate(ALICE_UID))
  );

  // Partial update allowed fields only
  await assertSucceeds(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).update({
      platform: "ANDROID",
      lastActiveDay: "2026-12-07",
      appVersion: "1.0.1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Filtered query matching allow list rule succeeds
  await assertSucceeds(
    aliceDb.collection("telemetry_installs").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list query must be rejected
  await assertFails(aliceDb.collection("telemetry_installs").get());
});

test("Student cannot escalate plan, inject @DocumentId id, spoof timestamps, or write for another user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "student.alice@example.com",
    email_verified: true,
  }).firestore();

  // Reject PRO self-escalation on create
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).set(
      validTelemetryCreate(ALICE_UID, { plan: "PRO" })
    )
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).set(
      validTelemetryCreate(ALICE_UID, { id: ALICE_UID })
    )
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).set(
      validTelemetryCreate(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Reject cross-user create
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(BOB_UID).set(validTelemetryCreate(BOB_UID))
  );

  // Create valid doc then reject plan update / createdAt mutation / shadow update
  await assertSucceeds(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).set(validTelemetryCreate(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).update({
      plan: "PRO_PLUS",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("telemetry_installs").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("telemetry_installs").doc(ALICE_UID).set(validTelemetryCreate(ALICE_UID));
  });

  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofedDb.collection("telemetry_installs").get());
  await assertFails(spoofedDb.collection("telemetry_installs").doc(ALICE_UID).get());
});

test("Verified owner admin can list all telemetry records and inspect stats", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("telemetry_installs").doc(ALICE_UID).set(validTelemetryCreate(ALICE_UID));
    await ctx.firestore().collection("telemetry_installs").doc(BOB_UID).set(
      validTelemetryCreate(BOB_UID, {
        installUuid: "22222222-3333-4444-8555-666666666666",
        platform: "WEB_IOS",
      })
    );
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(adminDb.collection("telemetry_installs").get());
  await assertSucceeds(adminDb.collection("telemetry_installs").doc(ALICE_UID).get());
});
