const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_vyro9";
const BOB_UID = "bob_vyro9";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user: cannot read or write profiles or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      name: "Unauthorized Edit",
      aspectRatio: "16:9",
      resolution: "1080p",
      fps: 30,
      durationMs: 12000,
      clipCount: 2,
      tracks: [],
      settings: { autoSave: true },
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: valid UserProfile create and partial update succeed; ghost field or invalid theme fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Editor",
      theme: "NEBULA",
      language: "es",
      previewQuality: "AUTO",
      autoSaveEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      theme: "PULSE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid theme enum rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      theme: "RAINBOW",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner: valid VideoProject create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_amv_1").set({
      userId: ALICE_UID,
      name: "AMV Edit",
      aspectRatio: "16:9",
      resolution: "1080p",
      fps: 60,
      durationMs: 42000,
      clipCount: 3,
      templateTag: "Anime AMV",
      previewSummary: "3 clips, Velocity + Glow",
      tracks: [
        { id: "v1", type: "VIDEO", clips: [{ id: "c1", label: "Intro", durationMs: 5000 }] }
      ],
      settings: { beatBpm: 140, autoSave: true },
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection succeeds even without extra filters
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Partial update succeeds while preserving createdAt & userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_amv_1").update({
      name: "AMV Edit Final",
      resolution: "4K",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' injected into payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_bad").set({
      id: "proj_bad",
      userId: ALICE_UID,
      name: "Bad ID",
      aspectRatio: "16:9",
      resolution: "1080p",
      fps: 30,
      durationMs: 5000,
      clipCount: 0,
      tracks: [],
      settings: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_amv_1").update({
      name: "Future Edit",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_amv_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_amv_1").delete()
  );
});

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's profile or projects", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const now = new Date(Date.now() - 5000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      theme: "INFERNO",
      language: "es",
      previewQuality: "HIGH",
      autoSaveEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").set({
      userId: BOB_UID,
      name: "Bob Secret Project",
      aspectRatio: "9:16",
      resolution: "4K",
      fps: 60,
      durationMs: 15000,
      clipCount: 1,
      tracks: [],
      settings: {},
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").delete()
  );
});

test("Pro members: only verified admin can grant/list/revoke; users can only read their own Pro entitlement", async () => {
  const adminDb = testEnv
    .authenticatedContext("admin_axel", {
      email: "axeldelvalle737@gmail.com",
      email_verified: true,
    })
    .firestore();

  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();

  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
    .firestore();

  // Admin can grant Pro to Alice
  await assertSucceeds(
    adminDb.collection("pro_members").doc("alice@example.com").set({
      email: "alice@example.com",
      plan: "PRO",
      active: true,
      grantedBy: "axeldelvalle737@gmail.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list pro_members
  await assertSucceeds(adminDb.collection("pro_members").get());

  // Alice can read her own entitlement (and missing doc check doesn't fail)
  await assertSucceeds(aliceDb.collection("pro_members").doc("alice@example.com").get());
  await assertSucceeds(bobDb.collection("pro_members").doc("bob@example.com").get());

  // Bob cannot read Alice's entitlement or list all pro_members
  await assertFails(bobDb.collection("pro_members").doc("alice@example.com").get());
  await assertFails(bobDb.collection("pro_members").get());

  // Non-admin cannot self-grant Pro
  await assertFails(
    bobDb.collection("pro_members").doc("bob@example.com").set({
      email: "bob@example.com",
      plan: "PRO",
      active: true,
      grantedBy: "axeldelvalle737@gmail.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can delete/revoke
  await assertSucceeds(adminDb.collection("pro_members").doc("alice@example.com").delete());
});

