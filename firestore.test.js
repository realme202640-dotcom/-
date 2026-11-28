const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validScanPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    identifier: "octocat",
    identifierType: "USERNAME",
    primaryUsername: "octocat",
    exposureScore: 42,
    overallSensitivity: "MEDIUM",
    totalChecked: 12,
    foundCount: 3,
    verifyCount: 5,
    aiSummary: "Public developer accounts detected.",
    aiPatterns: "Consistent username reuse across public code platforms.",
    aiRecommendations: ["Enable 2FA", "Review public bio details"],
    accounts: [
      {
        platform: "GitHub",
        category: "DEVELOPER",
        status: "FOUND",
        sensitivity: "MEDIUM",
        username: "octocat",
        displayName: "The Octocat",
        activitySummary: "Public repos: 8, Followers: 12000",
        sourceName: "GitHub REST API v3",
        profileUrl: "https://github.com/octocat",
        avatarUrl: "https://avatars.githubusercontent.com/u/583231?v=4",
        checkedAtEpochMs: Date.now() - 2000,
      },
    ],
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user: cannot read or write user scans", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").set(
      validScanPayload(ALICE_UID)
    )
  );
});

test("Owner: valid Kotlin-mirrored create, list, AI partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scanRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1");

  await assertSucceeds(scanRef.set(validScanPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("scans").get());

  await assertSucceeds(
    scanRef.update({
      aiSummary: "Updated privacy insight",
      aiPatterns: "Updated pattern analysis",
      aiRecommendations: ["Rotate credentials", "Disable email search"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(scanRef.delete());
});

test("Owner: rejects ghost fields, @DocumentId id field, future timestamps, and immutable field tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scansCol = aliceDb.collection("users").doc(ALICE_UID).collection("scans");

  await assertFails(scansCol.doc("scan_id_leak").set(validScanPayload(ALICE_UID, { id: "scan_id_leak" })));
  await assertFails(scansCol.doc("scan_ghost").set(validScanPayload(ALICE_UID, { isAdmin: true })));
  await assertFails(
    scansCol.doc("scan_future").set(validScanPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  await assertSucceeds(scansCol.doc("scan_2").set(validScanPayload(ALICE_UID)));
  await assertFails(
    scansCol.doc("scan_2").update({
      identifier: "tampered_user",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    scansCol.doc("scan_2").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's scans", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("scans")
      .doc("alice_scan_1")
      .set(validScanPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceScans = bobDb.collection("users").doc(ALICE_UID).collection("scans");

  await assertFails(aliceScans.get());
  await assertFails(aliceScans.doc("alice_scan_1").get());
  await assertFails(aliceScans.doc("bob_spoof").set(validScanPayload(ALICE_UID)));
  await assertFails(
    aliceScans.doc("alice_scan_1").update({
      aiSummary: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceScans.doc("alice_scan_1").delete());
});
