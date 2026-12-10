const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-no-project";
const DATABASE_ID = "ai-studio-android-munaaivo-29dd35b5-7157-4cc9-b23a-2d497af28998";
const RULES_PATH = "./firestore.rules";

let testEnv;

function pastDate(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function validUserProfile(uid = "alice", overrides = {}) {
  const now = pastDate();
  return {
    uid,
    displayName: "Alice",
    email: "alice@example.com",
    totalVoiceSessions: 0,
    createdAt: now,
    lastActiveAt: now,
    ...overrides,
  };
}

function validMunaPreferences(userId = "alice", overrides = {}) {
  const now = pastDate();
  return {
    userId,
    assistantName: "Muna",
    voiceId: "Aoede",
    languageCode: "AUTO",
    soundEffectsEnabled: true,
    autoReconnectEnabled: true,
    animationsEnabled: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test.before(async () => {
  const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
  const port = Number(portStr || 8085);
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host,
      port,
      databaseId: DATABASE_ID,
      rules: fs.readFileSync(RULES_PATH, "utf8"),
    },
  });
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test.after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test("denies unauthenticated access across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.doc("users/alice").get());
  await assertFails(unauthDb.doc("users/alice").set(validUserProfile("alice")));
  await assertFails(unauthDb.doc("users/alice/preferences/muna").get());
  await assertFails(unauthDb.doc("users/alice/preferences/muna").set(validMunaPreferences("alice")));
  await assertFails(unauthDb.doc("chats/c1").get());
  await assertFails(unauthDb.doc("chats/c1").set({ text: "hello" }));
});

test("denies listing /users collection even when authenticated", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  await assertFails(aliceDb.collection("users").get());
});

test("owner can create, read, update, and delete own UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const profileRef = aliceDb.doc("users/alice");

  await assertSucceeds(profileRef.set(validUserProfile("alice")));
  const snap = await assertSucceeds(profileRef.get());
  assert.equal(snap.exists, true);
  assert.equal(snap.data().uid, "alice");

  await assertSucceeds(
    profileRef.update({
      displayName: "Alice Updated",
      totalVoiceSessions: 3,
      lastActiveAt: pastDate(500),
    })
  );

  await assertSucceeds(profileRef.delete());
});

test("rejects invalid UserProfile payloads and immutable field edits", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const profileRef = aliceDb.doc("users/alice");

  await assertFails(profileRef.set(validUserProfile("alice", { role: "admin" })));
  await assertFails(profileRef.set(validUserProfile("bob")));
  await assertFails(profileRef.set(validUserProfile("alice", { displayName: "a".repeat(121) })));
  await assertFails(profileRef.set(validUserProfile("alice", { totalVoiceSessions: -1 })));
  await assertFails(profileRef.set(validUserProfile("alice", { createdAt: futureDate() })));

  await assertSucceeds(profileRef.set(validUserProfile("alice")));
  await assertFails(
    profileRef.update({
      createdAt: pastDate(5000),
      lastActiveAt: pastDate(200),
    })
  );
  await assertFails(
    profileRef.update({
      uid: "bob",
      lastActiveAt: pastDate(200),
    })
  );
});

test("denies cross-user reads and writes on UserProfile and MunaPreferences", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc("users/bob").set(validUserProfile("bob"));
    await adminDb.doc("users/bob/preferences/muna").set(validMunaPreferences("bob"));
  });

  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  await assertFails(aliceDb.doc("users/bob").get());
  await assertFails(aliceDb.doc("users/bob").update({ displayName: "Hacked", lastActiveAt: pastDate() }));
  await assertFails(aliceDb.doc("users/bob").delete());
  await assertFails(aliceDb.doc("users/bob/preferences/muna").get());
  await assertFails(aliceDb.collection("users/bob/preferences").get());
  await assertFails(aliceDb.doc("users/bob/preferences/muna").set(validMunaPreferences("bob")));
  await assertFails(
    aliceDb.doc("users/bob/preferences/muna").update({ voiceId: "Kore", updatedAt: pastDate() })
  );
});

test("owner can create, list, update, and delete MunaPreferences with strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const prefRef = aliceDb.doc("users/alice/preferences/muna");

  await assertSucceeds(prefRef.set(validMunaPreferences("alice")));
  await assertSucceeds(prefRef.get());
  await assertSucceeds(aliceDb.collection("users/alice/preferences").get());

  await assertSucceeds(
    prefRef.update({
      voiceId: "Kore",
      languageCode: "HINDI",
      soundEffectsEnabled: false,
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(prefRef.delete());
});

test("rejects invalid MunaPreferences values and immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const prefRef = aliceDb.doc("users/alice/preferences/muna");

  await assertFails(prefRef.set(validMunaPreferences("alice", { voiceId: "InvalidVoice" })));
  await assertFails(prefRef.set(validMunaPreferences("alice", { languageCode: "SPANISH" })));
  await assertFails(prefRef.set(validMunaPreferences("alice", { transcript: "secret" })));
  await assertFails(prefRef.set(validMunaPreferences("bob")));
  await assertFails(prefRef.set(validMunaPreferences("alice", { updatedAt: futureDate() })));

  await assertSucceeds(prefRef.set(validMunaPreferences("alice")));
  await assertFails(
    prefRef.update({
      createdAt: pastDate(8000),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    prefRef.update({
      userId: "bob",
      updatedAt: pastDate(100),
    })
  );
});
