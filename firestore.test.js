const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_01";
const BOB = "bob_uid_02";
const EVE = "eve_uid_03";
const MATCH_ID = `${ALICE}_${BOB}`;

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMemberPayload(uid, name, city = "Austin", cityKey = "austin") {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    displayName: name,
    age: 29,
    bio: "Ready for real coffee and conversation.",
    intentTag: "Real meetup this week",
    city,
    cityKey,
    neighborhood: "Downtown",
    humanVerified: true,
    verificationCode: "4821",
    pledgeAccepted: true,
    pledgeAcceptedAt: past,
    deviceLabel: "Pixel 9 Pro",
    liveSharingActive: true,
    accountStatus: "active",
    createdAt: past,
    updatedAt: past,
  };
}

function validMatchPayload() {
  const past = new Date(Date.now() - 5000);
  return {
    memberUids: [ALICE, BOB],
    memberAId: ALICE,
    memberBId: BOB,
    memberAName: "Alice",
    memberBName: "Bob",
    memberADevice: "Pixel 9 Pro",
    memberBDevice: "Galaxy S25",
    cityKey: "austin",
    lastMessageText: "",
    lastMessageSenderId: "",
    meetupStatus: "none",
    createdAt: past,
    updatedAt: past,
  };
}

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("members").where("cityKey", "==", "austin").get());
  await assertFails(unauth.collection("members").doc(ALICE).set(validMemberPayload(ALICE, "Alice")));
  await assertFails(unauth.collection("matches").where("memberUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("reports").where("reporterId", "==", ALICE).get());
});

test("Members: verified human with pledge can create, update own card, and query same city", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(aliceDb.collection("members").doc(ALICE).set(validMemberPayload(ALICE, "Alice")));
  await assertSucceeds(bobDb.collection("members").doc(BOB).set(validMemberPayload(BOB, "Bob")));

  // City-aligned list query succeeds
  await assertSucceeds(
    aliceDb.collection("members")
      .where("cityKey", "==", "austin")
      .where("humanVerified", "==", true)
      .where("pledgeAccepted", "==", true)
      .where("accountStatus", "==", "active")
      .get()
  );

  // Unfiltered list query fails
  await assertFails(aliceDb.collection("members").get());

  // Partial update allowed on non-immutable fields
  await assertSucceeds(
    aliceDb.collection("members").doc(ALICE).update({
      bio: "Updated bio for weekend dinner meetup.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow update with extra field rejected
  await assertFails(
    aliceDb.collection("members").doc(ALICE).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot create unverified or non-pledged member
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  await assertFails(
    eveDb.collection("members").doc(EVE).set({
      ...validMemberPayload(EVE, "Eve"),
      pledgeAccepted: false,
    })
  );

  // Cannot include @DocumentId `id` field
  await assertFails(
    eveDb.collection("members").doc(EVE).set({
      id: EVE,
      ...validMemberPayload(EVE, "Eve"),
    })
  );

  // Cross-user update rejected
  await assertFails(
    aliceDb.collection("members").doc(BOB).update({ bio: "Hijack" })
  );

  // Banned user cannot un-ban themselves
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("members").doc(EVE).set({
      ...validMemberPayload(EVE, "Eve"),
      accountStatus: "banned",
    });
  });
  await assertFails(
    eveDb.collection("members").doc(EVE).update({
      accountStatus: "active",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Private device PII is strictly isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("private").doc("device").set({
      userId: ALICE,
      email: "alice@example.com",
      installDeviceId: "dev_abc12345",
      deviceManufacturer: "Google",
      deviceModel: "Pixel 9 Pro",
      osVersion: "Android 16",
      latitude: 30.2672,
      longitude: -97.7431,
      accuracyMeters: 12.5,
      city: "Austin",
      cityKey: "austin",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("private").doc("device").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("private").doc("device").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("private").get());
});

test("Matches, messages, liveLocations, and calls enforce strict pair isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  const past = new Date(Date.now() - 4000);

  // Create match
  await assertSucceeds(aliceDb.collection("matches").doc(MATCH_ID).set(validMatchPayload()));

  // Participant list query succeeds; unfiltered fails; outsider fails
  await assertSucceeds(aliceDb.collection("matches").where("memberUids", "array-contains", ALICE).get());
  await assertFails(aliceDb.collection("matches").get());
  await assertFails(eveDb.collection("matches").doc(MATCH_ID).get());

  // Send message & meetup invite
  await assertSucceeds(
    aliceDb.collection("matches").doc(MATCH_ID).collection("messages").doc("msg_1").set({
      senderId: ALICE,
      memberUids: [ALICE, BOB],
      messageType: "meetup",
      text: "Coffee this Saturday?",
      meetupSpot: "Houndstooth Coffee",
      meetupTimeLabel: "Sat 10:30 AM",
      meetupResponse: "pending",
      createdAt: past,
    })
  );

  // Bob responds to meetup invite
  await assertSucceeds(
    bobDb.collection("matches").doc(MATCH_ID).collection("messages").doc("msg_1").update({
      meetupResponse: "accepted",
    })
  );

  // Outsider Eve cannot read messages
  await assertFails(
    eveDb.collection("matches").doc(MATCH_ID).collection("messages")
      .where("memberUids", "array-contains", ALICE).get()
  );

  // Opt-in live location sharing
  await assertSucceeds(
    aliceDb.collection("matches").doc(MATCH_ID).collection("liveLocations").doc(ALICE).set({
      userId: ALICE,
      memberUids: [ALICE, BOB],
      sharingEnabled: true,
      deviceLabel: "Pixel 9 Pro",
      latitude: 30.2672,
      longitude: -97.7431,
      accuracyMeters: 15.0,
      city: "Austin",
      updatedAt: past,
    })
  );

  await assertSucceeds(
    bobDb.collection("matches").doc(MATCH_ID).collection("liveLocations").doc(ALICE).get()
  );
  // Bob cannot overwrite Alice's live location
  await assertFails(
    bobDb.collection("matches").doc(MATCH_ID).collection("liveLocations").doc(ALICE).update({
      latitude: 31.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Free video call signaling
  await assertSucceeds(
    aliceDb.collection("matches").doc(MATCH_ID).collection("calls").doc("call_1").set({
      callerId: ALICE,
      calleeId: BOB,
      memberUids: [ALICE, BOB],
      callerName: "Alice",
      callerDevice: "Pixel 9 Pro",
      status: "ringing",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc(MATCH_ID).collection("calls").doc("call_1").update({
      status: "ended",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Terminal call state cannot be reopened
  await assertFails(
    aliceDb.collection("matches").doc(MATCH_ID).collection("calls").doc("call_1").update({
      status: "connected",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Reports are immutable, scoped to reporter, and block self-reporting", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE,
      reportedUserId: BOB,
      reportedUserName: "Bob",
      reason: "AI, bot, or automated account",
      details: "Suspected automated script messages.",
      status: "submitted",
      createdAt: past,
    })
  );

  // Self-report rejected
  await assertFails(
    aliceDb.collection("reports").doc("rep_self").set({
      reporterId: ALICE,
      reportedUserId: ALICE,
      reportedUserName: "Alice",
      reason: "No-show to agreed meetup",
      details: "Self",
      status: "submitted",
      createdAt: past,
    })
  );

  // Bob cannot read Alice's report
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  // Alice can list her own reports
  await assertSucceeds(aliceDb.collection("reports").where("reporterId", "==", ALICE).get());
  // Reports cannot be updated or deleted
  await assertFails(aliceDb.collection("reports").doc("rep_1").delete());
});
