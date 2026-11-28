const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dhoni_001";
const BOB_UID = "bob_dhoni_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users cannot read or write profiles, sessions, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      preferredLanguage: "AUTO",
      voiceOutputEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .collection("messages")
      .get()
  );
});

test("Owner can create, read, and partially update their own UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Sir",
      preferredLanguage: "AUTO",
      voiceOutputEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(profileRef.get());

  await assertSucceeds(
    profileRef.update({
      preferredLanguage: "TE",
      voiceOutputEnabled: false,
      updatedAt: updated,
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    profileRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject invalid language enum
  await assertFails(
    profileRef.update({
      preferredLanguage: "FR",
      updatedAt: updated,
    })
  );
});

test("Cross-user access to profiles, sessions, and messages is denied", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      preferredLanguage: "EN",
      voiceOutputEnabled: true,
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .set({
        userId: BOB_UID,
        title: "Bob Private Session",
        language: "EN",
        lastMessagePreview: "Hello Sir, DHONI is online.",
        messageCount: 1,
        createdAt: created,
        updatedAt: created,
      });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: BOB_UID,
        sessionId: "bob_sess_1",
        role: "ASSISTANT",
        content: "Hello Sir, DHONI is online. How can I help you?",
        language: "EN",
        createdAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("sessions").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .collection("messages")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .delete()
  );
});

test("Owner session lifecycle mirrors Kotlin repository payloads and rejects invalid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const sessionsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions");
  const sessionRef = sessionsCol.doc("session_001");

  // List empty subcollection succeeds
  await assertSucceeds(sessionsCol.orderBy("updatedAt", "desc").get());

  // Valid Kotlin create payload (no @DocumentId `id` field)
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "New Command Session",
      language: "AUTO",
      lastMessagePreview: "Hello Sir, DHONI is online. How can I help you?",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject create payload containing @DocumentId `id`
  await assertFails(
    sessionsCol.doc("session_bad_id").set({
      id: "session_bad_id",
      userId: ALICE_UID,
      title: "Bad Session",
      language: "EN",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    sessionsCol.doc("session_future").set({
      userId: ALICE_UID,
      title: "Future Session",
      language: "EN",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Partial update on new message
  await assertSucceeds(
    sessionRef.update({
      title: "Telugu Weather Briefing",
      language: "TE",
      lastMessagePreview: "హైదరాబాద్ వాతావరణం చాలా బాగుంది సార్.",
      messageCount: 3,
      updatedAt: updated,
    })
  );

  // Rename action
  await assertSucceeds(
    sessionRef.update({
      title: "Mission Alpha",
      language: "EN",
      updatedAt: updated,
    })
  );

  // Reject userId spoofing on update
  await assertFails(
    sessionRef.update({
      userId: BOB_UID,
      updatedAt: updated,
    })
  );
});

test("Owner messages require existing parent session, allow optional action fields, and forbid updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const msgTime = new Date(Date.now() - 2000);

  const orphanMsgRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions")
    .doc("nonexistent_session")
    .collection("messages")
    .doc("msg_orphan");

  // Orphaned message without parent session must fail
  await assertFails(
    orphanMsgRef.set({
      userId: ALICE_UID,
      sessionId: "nonexistent_session",
      role: "USER",
      content: "Hello DHONI",
      language: "EN",
      createdAt: msgTime,
    })
  );

  // Create parent session first
  const sessionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions")
    .doc("sess_alpha");
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "Alpha Session",
      language: "AUTO",
      lastMessagePreview: "Hello Sir, DHONI is online. How can I help you?",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  const messagesCol = sessionRef.collection("messages");

  // Create message without optional action fields
  await assertSucceeds(
    messagesCol.doc("msg_user_1").set({
      userId: ALICE_UID,
      sessionId: "sess_alpha",
      role: "USER",
      content: "యూట్యూబ్ ఓపెన్ చేయి",
      language: "TE",
      createdAt: msgTime,
    })
  );

  // Create assistant message WITH optional Android action metadata
  await assertSucceeds(
    messagesCol.doc("msg_ai_1").set({
      userId: ALICE_UID,
      sessionId: "sess_alpha",
      role: "ASSISTANT",
      content: "తప్పకుండా సార్, యూట్యూబ్ ఓపెన్ చేస్తున్నాను.",
      language: "TE",
      actionType: "YOUTUBE",
      actionLabel: "Open YouTube",
      actionPayload: "trending",
      createdAt: msgTime,
    })
  );

  // Query ordered messages like Kotlin repository
  await assertSucceeds(messagesCol.orderBy("createdAt", "asc").get());

  // Messages are immutable (updates rejected)
  await assertFails(
    messagesCol.doc("msg_user_1").update({
      content: "Tampered message",
    })
  );

  // Owner can delete messages and session
  await assertSucceeds(messagesCol.doc("msg_user_1").delete());
  await assertSucceeds(sessionRef.delete());
});
