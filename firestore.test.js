const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

function makeUserPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId,
    displayName: "Alice",
    role: "MEMBER",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeReportPayload(userId, reportType = "LOST", overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId,
    reportType,
    itemName: reportType === "LOST" ? "Navy Commuter Backpack" : "Dark Blue Backpack",
    description: "Minimalist dark navy backpack with silver zippers and luggage tag.",
    category: "Bags",
    location: "Blue Bottle Cafe, 3rd St",
    dateTimeText: "Dec 9, 2026 • 2:15 PM",
    imageKey: "sample_backpack",
    status: "OPEN",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeMatchPayload(userId, lostId, foundId, overrides = {}) {
  const now = new Date(Date.now() - 3000);
  return {
    userId,
    lostReportId: lostId,
    foundReportId: foundId,
    lostItemName: "Navy Commuter Backpack",
    foundItemName: "Dark Blue Backpack",
    lostImageKey: "sample_backpack",
    foundImageKey: "sample_backpack",
    lostLocation: "Blue Bottle Cafe, 3rd St",
    foundLocation: "3rd St Coffee Bench",
    category: "Bags",
    matchScore: 92,
    matchExplanation: "Both items are navy commuter backpacks with silver zippers found near 3rd St.",
    matchedSignals: ["Navy color", "Silver zippers", "3rd St proximity"],
    verificationStatus: "UNVERIFIED",
    aiQuestions: [],
    userAnswers: [],
    aiVerificationNote: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeVerificationPayload(userId, matchId, lostId, foundId, overrides = {}) {
  const now = new Date(Date.now() - 2500);
  return {
    userId,
    matchId,
    lostReportId: lostId,
    foundReportId: foundId,
    status: "UNVERIFIED",
    aiQuestions: [
      "What text is printed on the attached luggage tag?",
      "Which two items were inside the front pocket?",
      "What laptop sleeve size is inside?",
    ],
    hiddenAnswerRubric: [
      "City Commuter woven tag",
      "Notebook and charger cables",
      "15-inch padded sleeve",
    ],
    userAnswers: [],
    aiVerificationNote: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeNotificationPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    notificationType: "POTENTIAL_MATCH",
    title: "Potential Match Found (92%)",
    message: "Your Navy Commuter Backpack matches a found report on 3rd St.",
    relatedMatchId: "match_1",
    readStatus: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeWorkflowPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    triggerType: "NEW_REPORT",
    triggerTitle: "Lost: Navy Commuter Backpack",
    relatedReportId: "lost_1",
    relatedMatchId: "match_1",
    overallStatus: "RUNNING",
    currentStage: "Image Analysis",
    recoveryStatusSummary: "Workflow started",
    steps: [
      {
        stepId: "image_analysis",
        stageName: "Image Analysis",
        agentName: "Image Analysis Agent",
        currentTask: "Extract visual features from uploaded photo",
        status: "RUNNING",
        resultSummary: "",
        errorMessage: "",
      },
    ],
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any of the 7 collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("lostItems").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("foundItems").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("matches").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("notifications").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("verification").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("workflows").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.doc("lostItems/lost_1").set(makeReportPayload(ALICE_UID, "LOST")));
});

test("Private user isolation blocks Bob from reading Alice's profile or any private records, and blocks unfiltered queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${ALICE_UID}`).set(makeUserPayload(ALICE_UID));
    await adminDb.doc("lostItems/lost_1").set(makeReportPayload(ALICE_UID, "LOST"));
    await adminDb.doc("foundItems/found_1").set(makeReportPayload(ALICE_UID, "FOUND"));
    await adminDb.doc("matches/match_1").set(makeMatchPayload(ALICE_UID, "lost_1", "found_1"));
    await adminDb.doc("verification/match_1").set(makeVerificationPayload(ALICE_UID, "match_1", "lost_1", "found_1"));
    await adminDb.doc("notifications/notif_1").set(makeNotificationPayload(ALICE_UID));
    await adminDb.doc("workflows/wf_1").set(makeWorkflowPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Users collection blocks listing even by signed-in users and blocks cross-user reads
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(aliceDb.collection("users").get());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).get());

  // Cross-user get/list/update blocked across all collections
  await assertFails(bobDb.doc("lostItems/lost_1").get());
  await assertFails(bobDb.collection("lostItems").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.doc("foundItems/found_1").get());
  await assertFails(bobDb.doc("matches/match_1").get());
  await assertFails(bobDb.doc("verification/match_1").get());
  await assertFails(bobDb.doc("notifications/notif_1").get());
  await assertFails(bobDb.doc("workflows/wf_1").get());

  // Unfiltered list queries rejected on top-level collections (Query Enforcer)
  await assertFails(aliceDb.collection("lostItems").get());
  await assertFails(aliceDb.collection("foundItems").get());
  await assertFails(aliceDb.collection("matches").get());
  await assertFails(aliceDb.collection("notifications").get());
  await assertFails(aliceDb.collection("verification").get());
  await assertFails(aliceDb.collection("workflows").get());
});

test("User profile blocks privilege escalation and shadow PII fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject self-assigned admin role
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserPayload(ALICE_UID, { role: "ADMIN" }))
  );

  // Reject unapproved PII field like phone/email
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      ...makeUserPayload(ALICE_UID),
      email: "alice@example.com",
    })
  );

  // Valid create + displayName update succeed
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).set(makeUserPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      displayName: "Alice M.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("lostItems & foundItems enforce reportType isolation, bounds, shadow fields, and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject storing FOUND report inside lostItems and LOST inside foundItems
  await assertFails(aliceDb.doc("lostItems/bad_1").set(makeReportPayload(ALICE_UID, "FOUND")));
  await assertFails(aliceDb.doc("foundItems/bad_2").set(makeReportPayload(ALICE_UID, "LOST")));

  // Valid creates with AI visual traits
  await assertSucceeds(
    aliceDb.doc("lostItems/lost_1").set(
      makeReportPayload(ALICE_UID, "LOST", {
        detectedColor: "Dark Navy",
        detectedBrandOrMarkings: "City Commuter",
        visibleFeatures: ["Silver zippers", "Woven luggage tag"],
      })
    )
  );
  await assertSucceeds(
    aliceDb.doc("foundItems/found_1").set(makeReportPayload(ALICE_UID, "FOUND"))
  );

  // Filtered queries match Kotlin repository queries
  await assertSucceeds(aliceDb.collection("lostItems").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("foundItems").where("userId", "==", ALICE_UID).get());

  // Reject ghost @DocumentId field and future timestamps
  await assertFails(
    aliceDb.doc("lostItems/lost_ghost").set({
      ...makeReportPayload(ALICE_UID, "LOST"),
      id: "lost_ghost",
    })
  );
  await assertFails(
    aliceDb.doc("lostItems/lost_future").set(
      makeReportPayload(ALICE_UID, "LOST", { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Status transition to RECOVERED locks further updates
  await assertSucceeds(
    aliceDb.doc("lostItems/lost_1").update({
      status: "RECOVERED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc("lostItems/lost_1").update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("matches & verification enforce parent existence, answers, recovery updates, and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Orphan match without lostItems/foundItems fails
  await assertFails(
    aliceDb.doc("matches/match_orphan").set(makeMatchPayload(ALICE_UID, "missing_lost", "missing_found"))
  );

  // Atomic batch creating lostItems + foundItems + matches + verification succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc("lostItems/lost_1"), makeReportPayload(ALICE_UID, "LOST"));
  batch.set(aliceDb.doc("foundItems/found_1"), makeReportPayload(ALICE_UID, "FOUND"));
  batch.set(
    aliceDb.doc("matches/match_1"),
    makeMatchPayload(ALICE_UID, "lost_1", "found_1", {
      differencesOrUncertainties: ["Interior contents require owner confirmation"],
    })
  );
  batch.set(
    aliceDb.doc("verification/match_1"),
    makeVerificationPayload(ALICE_UID, "match_1", "lost_1", "found_1")
  );
  await assertSucceeds(batch.commit());

  // Submit answers atomically to verification + matches
  const answerBatch = aliceDb.batch();
  answerBatch.update(aliceDb.doc("verification/match_1"), {
    userAnswers: ["City Commuter tag", "Notebook and cables", "15 inch"],
    status: "PENDING",
    aiVerificationNote: "Answers submitted for review.",
    updatedAt: new Date(Date.now() - 1500),
  });
  answerBatch.update(aliceDb.doc("matches/match_1"), {
    userAnswers: ["City Commuter tag", "Notebook and cables", "15 inch"],
    verificationStatus: "PENDING",
    aiVerificationNote: "Answers submitted for review.",
    updatedAt: new Date(Date.now() - 1500),
  });
  await assertSucceeds(answerBatch.commit());

  // Mark recovered across verification, matches, lostItems, foundItems
  const recoverBatch = aliceDb.batch();
  recoverBatch.update(aliceDb.doc("verification/match_1"), {
    status: "RECOVERED",
    aiVerificationNote: "Confirmed recovered.",
    updatedAt: new Date(Date.now() - 500),
  });
  recoverBatch.update(aliceDb.doc("matches/match_1"), {
    verificationStatus: "RECOVERED",
    aiVerificationNote: "Confirmed recovered.",
    updatedAt: new Date(Date.now() - 500),
  });
  recoverBatch.update(aliceDb.doc("lostItems/lost_1"), {
    status: "RECOVERED",
    updatedAt: new Date(Date.now() - 500),
  });
  recoverBatch.update(aliceDb.doc("foundItems/found_1"), {
    status: "RECOVERED",
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(recoverBatch.commit());

  // Terminal lock prevents mutating recovered verification record
  await assertFails(
    aliceDb.doc("verification/match_1").update({
      status: "PENDING",
      aiVerificationNote: "Reopen",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Persistence across app refresh: fresh Firestore client retrieves all 6 collections + workflows intact", async () => {
  // Session 1: Alice writes to all 6 collections + workflows
  const session1Db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const batch = session1Db.batch();
  batch.set(session1Db.doc(`users/${ALICE_UID}`), makeUserPayload(ALICE_UID, { displayName: "Alice" }));
  batch.set(
    session1Db.doc("lostItems/lost_persist"),
    makeReportPayload(ALICE_UID, "LOST", {
      itemName: "Silver Keychain with Lavender Tag",
      imageKey: "file:///data/user/0/com.aistudio.findmateai/files/item_photos/keychain.jpg",
    })
  );
  batch.set(
    session1Db.doc("foundItems/found_persist"),
    makeReportPayload(ALICE_UID, "FOUND", {
      itemName: "House Keys with Purple Tracker",
      imageKey: "sample_keys",
    })
  );
  batch.set(
    session1Db.doc("matches/match_persist"),
    makeMatchPayload(ALICE_UID, "lost_persist", "found_persist", { matchScore: 91 })
  );
  batch.set(
    session1Db.doc("verification/match_persist"),
    makeVerificationPayload(ALICE_UID, "match_persist", "lost_persist", "found_persist")
  );
  batch.set(
    session1Db.doc("notifications/notif_persist"),
    makeNotificationPayload(ALICE_UID, { relatedMatchId: "match_persist" })
  );
  batch.set(
    session1Db.doc("workflows/wf_persist"),
    makeWorkflowPayload(ALICE_UID, { relatedReportId: "lost_persist", relatedMatchId: "match_persist" })
  );
  await assertSucceeds(batch.commit());

  // Session 2: Simulate app refresh/restart with a brand-new authenticated Firestore context
  const session2Db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userSnap = await assertSucceeds(session2Db.doc(`users/${ALICE_UID}`).get());
  const lostSnap = await assertSucceeds(
    session2Db.collection("lostItems").where("userId", "==", ALICE_UID).get()
  );
  const foundSnap = await assertSucceeds(
    session2Db.collection("foundItems").where("userId", "==", ALICE_UID).get()
  );
  const matchSnap = await assertSucceeds(
    session2Db.collection("matches").where("userId", "==", ALICE_UID).get()
  );
  const verifySnap = await assertSucceeds(
    session2Db.collection("verification").where("userId", "==", ALICE_UID).get()
  );
  const notifSnap = await assertSucceeds(
    session2Db.collection("notifications").where("userId", "==", ALICE_UID).get()
  );
  const wfSnap = await assertSucceeds(
    session2Db.collection("workflows").where("userId", "==", ALICE_UID).get()
  );

  assert.equal(userSnap.exists, true);
  assert.equal(userSnap.data().displayName, "Alice");
  assert.equal(lostSnap.size, 1);
  assert.equal(lostSnap.docs[0].data().itemName, "Silver Keychain with Lavender Tag");
  assert.equal(
    lostSnap.docs[0].data().imageKey,
    "file:///data/user/0/com.aistudio.findmateai/files/item_photos/keychain.jpg"
  );
  assert.equal(foundSnap.size, 1);
  assert.equal(matchSnap.size, 1);
  assert.equal(matchSnap.docs[0].data().matchScore, 91);
  assert.equal(verifySnap.size, 1);
  assert.equal(verifySnap.docs[0].data().aiQuestions.length, 3);
  assert.equal(notifSnap.size, 1);
  assert.equal(wfSnap.size, 1);
});
