const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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

test("Unauthenticated user: denied read & write across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauth.collection(`users/${ALICE_UID}/library`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/memoryProjects`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/memoryEntries`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/frameworks`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/emailStyles`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/history`).get());

  await assertFails(
    unauth.doc(`users/${ALICE_UID}/library/lib_1`).set({
      title: "Hack",
      text: "Unauthorized prompt",
      original: "",
      labels: [],
      framework: "CO-STAR",
      engine: "Offline",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation: Bob cannot read, write, or delete Alice's collections", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE_UID}/library/lib_alice`).set({
      title: "Alice Prompt",
      text: "Summarize {{doc}}",
      original: "Summarize",
      labels: ["Favorite"],
      framework: "CO-STAR",
      engine: "Offline",
      createdAt: now,
      updatedAt: now,
    });
    await db.doc(`users/${ALICE_UID}/memoryProjects/proj_alice`).set({
      name: "Secret Launch",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.doc(`users/${ALICE_UID}/library/lib_alice`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/library`).get());
  await assertFails(bob.doc(`users/${ALICE_UID}/library/lib_alice`).update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bob.doc(`users/${ALICE_UID}/library/lib_alice`).delete());
  await assertFails(bob.doc(`users/${ALICE_UID}/memoryProjects/proj_alice`).get());
});

test("Prompt Library: valid Kotlin create, partial update, list, and security bounds", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/library/lib_01`).set({
      title: "PR Code Review",
      text: "Review {{diff}} for security bugs.",
      original: "review code",
      labels: ["Favorite", "Engineering"],
      framework: "CO-STAR",
      engine: "Offline",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin observeLibrary()
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/library`).get());

  // Partial update preserves createdAt
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/library/lib_01`).update({
      title: "PR Security Review",
      labels: ["Security"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    alice.doc(`users/${ALICE_UID}/library/lib_01`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow field / @DocumentId "id" key in body
  await assertFails(
    alice.doc(`users/${ALICE_UID}/library/lib_02`).set({
      id: "lib_02",
      title: "Shadow",
      text: "Prompt body",
      original: "",
      labels: [],
      framework: "",
      engine: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.doc(`users/${ALICE_UID}/library/lib_03`).set({
      title: "Future",
      text: "Prompt body",
      original: "",
      labels: [],
      framework: "",
      engine: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );
});

test("Project Memory: parent project required before creating memory entry", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Orphan memory entry must fail before parent project exists
  await assertFails(
    alice.doc(`users/${ALICE_UID}/memoryEntries/mem_01`).set({
      projectId: "proj_missing",
      title: "Architecture",
      text: "Use Kotlin Compose",
      type: "Decision",
      source: "",
      privateOnly: true,
      archived: false,
      expiresAt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create parent project first
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/memoryProjects/proj_01`).set({
      name: "Android Rewrite",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Now creating memory entry succeeds
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/memoryEntries/mem_01`).set({
      projectId: "proj_01",
      title: "Architecture",
      text: "Use Kotlin Compose",
      type: "Decision",
      source: "",
      privateOnly: true,
      archived: false,
      expiresAt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Toggle privacy partial update succeeds
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/memoryEntries/mem_01`).update({
      privateOnly: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Changing immutable projectId fails
  await assertFails(
    alice.doc(`users/${ALICE_UID}/memoryEntries/mem_01`).update({
      projectId: "proj_other",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Frameworks, Email Styles, and History rules enforce types & bounds", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/frameworks/custom_1`).set({
      name: "My Spec",
      emoji: "🧩",
      tagline: "Concise spec",
      systemPrompt: "Rewrite clearly.",
      template: "### Goal\n{{prompt}}",
      builtIn: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/emailStyles/professional`).set({
      name: "Professional",
      instructions: "Clear, polite, concise.",
      createdAt: created,
      updatedAt: created,
    })
  );

  // History with optional score omitted succeeds
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/history/hist_1`).set({
      original: "draft",
      optimized: "optimized prompt",
      frameworkId: "costar",
      frameworkName: "CO-STAR",
      engineId: "Offline",
      createdAt: created,
    })
  );

  // History with valid score succeeds
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/history/hist_2`).set({
      original: "draft",
      optimized: "optimized prompt",
      frameworkId: "costar",
      frameworkName: "CO-STAR",
      engineId: "Offline",
      score: 92,
      createdAt: created,
    })
  );

  // History is append-only (update denied)
  await assertFails(
    alice.doc(`users/${ALICE_UID}/history/hist_1`).update({
      optimized: "tampered",
    })
  );
});
