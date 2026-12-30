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

const past = (ms = 5000) => new Date(Date.now() - ms);
const future = (ms = 60000) => new Date(Date.now() + ms);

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

test("Unauthenticated user: denied across all user subcollections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/templates`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/offerClicks`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/scripts`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/emails`).get());
  await assertFails(unauth.doc(`users/${ALICE_UID}/settings/preferences`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/tasks/task_1`).set({
      userId: ALICE_UID,
      name: "Unauth Task",
      url: "https://example.com",
      mode: "mode1",
      status: "pending",
      enabled: true,
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("Tasks: owner CRUD, partial update, immutability, ghost field, @DocumentId id rejection", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = past(10000);

  // Valid create mirroring CloudTask.toCreateMap() (no "id" key)
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/tasks/task_1`).set({
      userId: ALICE_UID,
      name: "Gdfqo Blogspot",
      url: "https://gdfqo.blogspot.com",
      referer: "https://www.google.com",
      userAgent: "random",
      mode: "mode1",
      repeatCount: 5,
      completedRuns: 0,
      status: "pending",
      enabled: true,
      browserDuration: 45,
      mode1RepeatCount: 1,
      taskDuration: 60,
      taskRepeatCount: 3,
      operationRepeatCount: 1,
      completionKeywords: "thank you, success",
      categories: "Offer Click",
      sequentialProxyRotation: true,
      clearCacheOnRepeat: true,
      newIdentityOnRepeat: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List own tasks (no existing() inside allow list)
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/tasks`).get());

  // Valid partial update
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      name: "Updated Task",
      status: "completed",
      completedRuns: 2,
      updatedAt: past(1000),
    })
  );

  // Reject immutable createdAt tamper
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      createdAt: past(500),
      updatedAt: past(500),
    })
  );

  // Reject ghost field on update
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      isAdmin: true,
      updatedAt: past(500),
    })
  );

  // Reject @DocumentId "id" key on create
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/task_2`).set({
      id: "task_2",
      userId: ALICE_UID,
      name: "Bad ID Field",
      url: "https://example.com",
      mode: "mode1",
      status: "pending",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/task_3`).set({
      userId: ALICE_UID,
      name: "Future TS",
      url: "https://example.com",
      mode: "mode1",
      status: "pending",
      enabled: true,
      createdAt: future(),
      updatedAt: future(),
    })
  );

  // Reject invalid enum mode
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/task_4`).set({
      userId: ALICE_UID,
      name: "Bad Mode",
      url: "https://example.com",
      mode: "mode99",
      status: "pending",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Delete own task
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/tasks/task_1`).delete());
});

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${BOB_UID}/tasks/bob_task`).set({
      userId: BOB_UID,
      name: "Bob Private",
      url: "https://example.com/bob",
      mode: "mode1",
      status: "pending",
      enabled: true,
      createdAt: past(10000),
      updatedAt: past(10000),
    });
    await db.doc(`users/${BOB_UID}/emails/bob_email`).set({
      userId: BOB_UID,
      email: "bob@example.com",
      createdAt: past(10000),
      updatedAt: past(10000),
    });
    await db.doc(`users/${BOB_UID}/settings/preferences`).set({
      userId: BOB_UID,
      waitBetweenTasks: 5,
      webrtcMode: "spoof",
      trackerMode: "deceive",
      humanSimulationProfile: "natural",
      updatedAt: past(10000),
    });
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(alice.collection(`users/${BOB_UID}/tasks`).get());
  await assertFails(alice.doc(`users/${BOB_UID}/tasks/bob_task`).get());
  await assertFails(alice.doc(`users/${BOB_UID}/tasks/bob_task`).update({ name: "Hijack", updatedAt: past() }));
  await assertFails(alice.doc(`users/${BOB_UID}/tasks/bob_task`).delete());
  await assertFails(alice.doc(`users/${BOB_UID}/emails/bob_email`).get());
  await assertFails(alice.doc(`users/${BOB_UID}/settings/preferences`).get());

  // Identity spoofing inside Alice's path must also fail
  await assertFails(
    alice.doc(`users/${ALICE_UID}/tasks/spoof_task`).set({
      userId: BOB_UID,
      name: "Spoof",
      url: "https://example.com",
      mode: "mode1",
      status: "pending",
      enabled: true,
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("Templates, OfferClicks, Scripts, Emails, and Preferences: valid & invalid checks", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = past(5000);

  // Template valid & oversized reject
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/templates/tmpl_1`).set({
      userId: ALICE_UID,
      name: "Smart Auto",
      description: "Auto steps",
      targetCategory: "Smart Auto",
      autoGenerated: false,
      stepsJson: "[]",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/templates/tmpl_bad`).set({
      userId: ALICE_UID,
      name: "X".repeat(201),
      targetCategory: "Smart Auto",
      autoGenerated: false,
      stepsJson: "[]",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // OfferClick valid
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/offerClicks/click_1`).set({
      userId: ALICE_UID,
      text: "Get a $100 Nike Gift Card!",
      enabled: true,
      orderIndex: 0,
      clickCount: 3,
      showCount: 5,
      tagOrNote: "Nike",
      targetUrlFilter: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Script valid & invalid timing reject
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/scripts/scr_1`).set({
      userId: ALICE_UID,
      name: "Disable WebRTC",
      timing: "before",
      execMode: "sequential",
      code: "true;",
      enabled: true,
      systemPreset: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/scripts/scr_bad`).set({
      userId: ALICE_UID,
      name: "Bad Timing",
      timing: "never",
      execMode: "sequential",
      code: "true;",
      enabled: true,
      systemPreset: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Email valid & malformed email reject
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/emails/em_1`).set({
      userId: ALICE_UID,
      email: "user@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/emails/em_bad`).set({
      userId: ALICE_UID,
      email: "not-an-email",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Preferences valid doc ID & invalid doc ID reject
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/settings/preferences`).set({
      userId: ALICE_UID,
      waitBetweenTasks: 5,
      cycleIntervalMinSec: 15,
      cycleIntervalMaxSec: 25,
      proxyAutoRotate: false,
      webrtcMode: "spoof",
      disableWebRtc: false,
      forceProxyDns: true,
      cpaLockerAutoTrigger: true,
      cpaLockerDefaultId: "1741238",
      cpaLockerAutoInjectIfMissing: false,
      humanSimulationEnabled: true,
      humanSimulationProfile: "natural",
      stageTransitionWaitMinSec: 3,
      stageTransitionWaitMaxSec: 7,
      humanTypingSimulation: true,
      humanPointerAndTouchPaths: true,
      humanReadingPauseBeforeAction: true,
      humanScrollAndGazeSimulation: true,
      trackerShieldEnabled: true,
      trackerMode: "deceive",
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/settings/other_doc`).set({
      userId: ALICE_UID,
      waitBetweenTasks: 5,
      webrtcMode: "spoof",
      trackerMode: "deceive",
      humanSimulationProfile: "natural",
      updatedAt: ts,
    })
  );

  // Unknown collection blocked by global safety net
  await assertFails(alice.doc("admins/alice_123").get());
  await assertFails(alice.doc(`users/${ALICE_UID}/tasks/bad!id$chars`).set({
    userId: ALICE_UID,
    name: "Bad Path ID",
    url: "https://example.com",
    mode: "mode1",
    status: "pending",
    enabled: true,
    createdAt: ts,
    updatedAt: ts,
  }));
});
