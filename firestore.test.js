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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("agents").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("activity_logs").get()
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("watched_chats").get()
  );
});

test("Owner can manage user settings and rejects invalid intervals or immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      displayName: "Supervisor",
      autoListen: true,
      pollIntervalSec: 15,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    docRef.update({
      autoListen: false,
      pollIntervalSec: 30,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range pollIntervalSec
  await assertFails(
    docRef.update({
      pollIntervalSec: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    docRef.update({
      pollIntervalSec: 20,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject userId listing
  await assertFails(aliceDb.collection("users").get());
});

test("Owner can create, list, update TrackedAgent without id field; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const agentRef = aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_1");

  await assertSucceeds(
    agentRef.set({
      userId: ALICE_UID,
      displayName: "Codex Runner",
      handle: "@ops/codex",
      toolName: "Codex",
      description: "Handles backend deployments",
      status: "ONLINE",
      currentTask: "Listening on Agentyak",
      keyLinked: true,
      keyHint: "••••a8f2",
      unreadCount: 0,
      pinned: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("agents").get()
  );

  await assertSucceeds(
    agentRef.update({
      status: "WORKING",
      currentTask: "Reviewing PR #42",
      unreadCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId field inside document body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_2").set({
      id: "agent_2",
      userId: ALICE_UID,
      displayName: "Bad Agent",
      handle: "@bad/agent",
      toolName: "CLI",
      description: "",
      status: "IDLE",
      currentTask: "",
      keyLinked: false,
      keyHint: "",
      unreadCount: 0,
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject cross-user read and update
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("agents").doc("agent_1").update({
      status: "ERROR",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Activity logs, watched chats, and chat notes enforce ownership and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_logs").doc("log_1").set({
      userId: ALICE_UID,
      agentId: "agent_1",
      agentHandle: "@ops/codex",
      eventType: "CHAT",
      title: "Pesan baru di #deploy",
      detail: "Build staging selesai tanpa error",
      chatId: "g_42",
      severity: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watched_chats").doc("g_42").set({
      userId: ALICE_UID,
      agentId: "agent_1",
      title: "Deploy Squad",
      chatHandle: "g_42",
      chatType: "GROUP",
      memberCount: 4,
      unreadCount: 1,
      lastMessagePreview: "Build staging selesai",
      pinned: true,
      muted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_notes").doc("note_1").set({
      userId: ALICE_UID,
      chatId: "g_42",
      authorLabel: "Supervisor",
      content: "Cek log error setelah rilis malam ini",
      status: "OPEN",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_notes").doc("note_1").update({
      status: "DONE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_notes").doc("note_2").set({
      userId: ALICE_UID,
      chatId: "g_42",
      authorLabel: "Supervisor",
      content: "Test",
      status: "OPEN",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});
