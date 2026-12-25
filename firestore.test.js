const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_study_123";
const BOB_UID = "bob_study_456";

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

test("Unauthenticated users cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set({
      userId: ALICE_UID,
      title: "Blocked",
      subject: "Physics",
      priority: "HIGH",
      completed: false,
      estimatedMinutes: 30,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/studyPlans`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/alarms`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/chatMessages`).get());
});

test("Owner can CRUD tasks with Kotlin-mirrored payloads; rejects ghost/invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Empty list works without inspecting resource.data
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).get());

  // Valid create (no `id` field, optional notes/dueDateLabel omitted)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set({
      userId: ALICE_UID,
      title: "Revise Electrostatics",
      subject: "Physics",
      notes: "Focus on Gauss law problems",
      priority: "HIGH",
      completed: false,
      dueDateLabel: "Tomorrow",
      estimatedMinutes: 45,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_2").set({
      id: "task_2",
      userId: ALICE_UID,
      title: "With id ghost field",
      subject: "Math",
      priority: "LOW",
      completed: false,
      estimatedMinutes: 25,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_future").set({
      userId: ALICE_UID,
      title: "Future task",
      subject: "Chem",
      priority: "MEDIUM",
      completed: false,
      estimatedMinutes: 30,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Reject mutating createdAt
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject invalid priority enum
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").update({
      priority: "CRITICAL_INVALID",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").delete());
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${BOB_UID}/tasks`).doc("bob_task").set({
      userId: BOB_UID,
      title: "Bob private task",
      subject: "Biology",
      priority: "MEDIUM",
      completed: false,
      estimatedMinutes: 30,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection(`users/${BOB_UID}/alarms`).doc("bob_alarm").set({
      userId: BOB_UID,
      label: "Wake up",
      hour: 6,
      minute: 30,
      enabled: true,
      triggerAtMillis: Date.now() + 3600000,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tasks`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tasks`).doc("bob_task").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tasks`).doc("bob_task").delete());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/alarms`).doc("bob_alarm").update({ enabled: false, updatedAt: new Date(Date.now() - 100) }));
});

test("StudyPlans, Alarms, and ChatMessages enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/studyPlans`).doc("plan_1").set({
      userId: ALICE_UID,
      title: "JEE Final Week",
      subjects: "Physics, Chemistry, Maths",
      examDate: "2027-01-20",
      dailyHours: 6.0,
      scheduleSummary: "Balanced daily rotation with active recall",
      planType: "WEEKLY",
      items: ["Day 1 • 09:00-11:00 | Physics — Mechanics"],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").set({
      userId: ALICE_UID,
      label: "Morning Revision",
      hour: 7,
      minute: 15,
      enabled: true,
      triggerAtMillis: Date.now() + 7200000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/chatMessages`).doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Write a Kotlin binary search function",
      mode: "CODING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject role mutation on chatMessage
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/chatMessages`).doc("msg_1").update({
      role: "model",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
