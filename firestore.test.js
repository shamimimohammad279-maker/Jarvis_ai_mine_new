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

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc(`users/${ALICE_UID}`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/conversations/conv_1`).set({
      userId: ALICE_UID,
      title: "Test",
      modelLabel: "Gemini",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, and read profile; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      displayName: "Ali",
      email: "ali@example.com",
      personaName: "جارویس",
      systemPrompt: "تو دستیار هوشمند هستی.",
      preferredLanguage: "fa",
      voiceSpeed: 1.0,
      voicePitch: 1.0,
      autoSpeak: false,
      thinkingDepth: "LOW",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      personaName: "Jarvis Pro",
      voiceSpeed: 1.2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      apiKey: "secret_should_fail",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Conversations & messages allow valid Kotlin payloads and reject bad ones", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1`).set({
      userId: ALICE_UID,
      title: "گفتگوی جدید",
      modelLabel: "gemini-4-hydrogen",
      lastMessagePreview: "سلام جارویس",
      messageCount: 1,
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/conversations`).get());

  // Reject ghost `id` field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_2`).set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Bad",
      modelLabel: "Gemini",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid message with optional attachment fields
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1/messages/msg_1`).set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      text: "این فایل را تحلیل کن",
      attachmentName: "report.pdf",
      attachmentMime: "application/pdf",
      providerTag: "gemini-4-hydrogen",
      createdAt: created,
    })
  );

  // Valid message without optional attachment fields
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1/messages/msg_2`).set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "model",
      text: "گزارش تحلیل شد.",
      providerTag: "gemini-4-hydrogen",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1/messages/msg_3`).set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      text: "Future",
      providerTag: "gemini",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("Quick prompts and immutable screen logs enforce bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/prompts/p_1`).set({
      userId: ALICE_UID,
      title: "خلاصه‌ساز فایل",
      instruction: "این سند را خلاصه کن",
      category: "file",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/screenLogs/log_1`).set({
      userId: ALICE_UID,
      actionType: "tap",
      summary: "لمس دکمه جستجو در صفحه",
      succeeded: true,
      createdAt: created,
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/screenLogs/log_1`).update({
      succeeded: false,
    })
  );
});
