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

function validTaskPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Draft sprint roadmap",
    notes: "Focus on top 3 milestones",
    dateKey: "2026-12-08",
    completed: false,
    priority: "HIGH",
    timeBlock: "MORNING",
    category: "WORK",
    estimatedMinutes: 30,
    focusMinutesSpent: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validHabitPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Morning stretch & water",
    timeBlock: "MORNING",
    category: "HEALTH",
    estimatedMinutes: 15,
    streakCount: 0,
    lastCompletedDateKey: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write tasks or habits", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/habits`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/tasks`).doc("task_1").set(validTaskPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/habits`).doc("habit_1").set(validHabitPayload(ALICE_UID))
  );
});

test("Authenticated owner: valid task create, list, partial updates, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksRef = aliceDb.collection(`users/${ALICE_UID}/tasks`);

  // Empty list query succeeds
  await assertSucceeds(tasksRef.where("dateKey", "==", "2026-12-08").get());
  await assertSucceeds(tasksRef.get());

  // Create without optional notes (Kotlin omits null)
  const payloadNoNotes = validTaskPayload(ALICE_UID);
  delete payloadNoNotes.notes;
  await assertSucceeds(tasksRef.doc("task_1").set(payloadNoNotes));

  // Create with optional notes
  await assertSucceeds(tasksRef.doc("task_2").set(validTaskPayload(ALICE_UID)));

  // Action: toggle completion (set completed = true + completedAt)
  await assertSucceeds(
    tasksRef.doc("task_1").update({
      completed: true,
      completedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action: log focus minutes
  await assertSucceeds(
    tasksRef.doc("task_2").update({
      focusMinutesSpent: 25,
      completed: true,
      completedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Action: edit task details / reschedule
  await assertSucceeds(
    tasksRef.doc("task_2").update({
      title: "Finalize Q1 roadmap",
      notes: "Send to team",
      dateKey: "2026-12-09",
      priority: "MEDIUM",
      timeBlock: "AFTERNOON",
      category: "WORK",
      estimatedMinutes: 45,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(tasksRef.doc("task_1").delete());
});

test("Authenticated owner: valid habit create, check-in, edit, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const habitsRef = aliceDb.collection(`users/${ALICE_UID}/habits`);

  await assertSucceeds(habitsRef.get());
  await assertSucceeds(habitsRef.doc("habit_1").set(validHabitPayload(ALICE_UID)));

  // Check-in habit for today
  await assertSucceeds(
    habitsRef.doc("habit_1").update({
      lastCompletedDateKey: "2026-12-08",
      streakCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Edit habit details
  await assertSucceeds(
    habitsRef.doc("habit_1").update({
      title: "Morning stretch & green tea",
      timeBlock: "MORNING",
      category: "HEALTH",
      estimatedMinutes: 20,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(habitsRef.doc("habit_1").delete());
});

test("Security bounds: reject cross-user access, ghost fields, immutable edits, invalid enums, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_alice").set(validTaskPayload(ALICE_UID))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).doc("task_alice").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/tasks`).doc("task_alice").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).doc("task_alice").delete());

  // Reject ghost 'id' field (DocumentId collision guard)
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_ghost").set(
      validTaskPayload(ALICE_UID, { id: "task_ghost" })
    )
  );

  // Reject identity spoofing
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_spoof").set(
      validTaskPayload(BOB_UID)
    )
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_alice").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid priority/dateKey/size/future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_bad_enum").set(
      validTaskPayload(ALICE_UID, { priority: "URGENT" })
    )
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_bad_date").set(
      validTaskPayload(ALICE_UID, { dateKey: "12-08-2026" })
    )
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tasks`).doc("task_future").set(
      validTaskPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
});
