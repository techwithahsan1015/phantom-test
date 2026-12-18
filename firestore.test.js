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
const CAROL_UID = "carol_uid_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    callsign: "Phantom01",
    avatarKey: "phantom",
    level: 1,
    xp: 0,
    wins: 0,
    losses: 0,
    eliminations: 0,
    shotsFired: 0,
    shotsHit: 0,
    soundEnabled: true,
    hapticsEnabled: true,
    arOverlayIntensity: 85,
    onboardingDone: false,
    createdAt: ts,
    updatedAt: ts,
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauth.collection("leaderboard").get());
  await assertFails(unauth.collection("rooms").doc("PS1234").get());
});

test("Owner can create, update, and isolate UserProfile; cross-user blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created)));
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      callsign: "ViperActual",
      avatarKey: "viper",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shotsHit > shotsFired cheat
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      shotsFired: 5,
      shotsHit: 10,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      callsign: "TimeTraveler",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ callsign: "Hijack" }));
});

test("Match history is owner-isolated and immutable", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("matches").doc("m1").set({
      userId: ALICE_UID,
      mode: "PRACTICE",
      roomCode: "",
      result: "VICTORY",
      eliminations: 5,
      deaths: 0,
      accuracyPct: 75,
      xpEarned: 442,
      durationSec: 65,
      createdAt: now,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("matches").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("matches").get());
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("matches").doc("m1").update({ eliminations: 99 })
  );
});

test("Leaderboard readable by signed-in users, writable only by owner", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Phantom01",
      avatarKey: "phantom",
      level: 3,
      xp: 1200,
      wins: 4,
      eliminations: 18,
      accuracyPct: 68,
      updatedAt: now,
    })
  );

  await assertSucceeds(bob.collection("leaderboard").orderBy("xp", "desc").limit(50).get());
  await assertFails(
    bob.collection("leaderboard").doc(ALICE_UID).update({ xp: 9999, updatedAt: now })
  );
});

test("Multiplayer rooms: create, join, filtered list, ready, hit event validation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const code = "PS7K2M";

  // Alice creates room + player doc
  await assertSucceeds(
    alice.collection("rooms").doc(code).set({
      roomCode: code,
      hostUid: ALICE_UID,
      mode: "DUEL_1V1",
      status: "WAITING",
      maxPlayers: 2,
      memberUids: [ALICE_UID],
      winnerUid: "",
      arenaCalibrated: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("rooms").doc(code).collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      roomCode: code,
      memberUids: [ALICE_UID],
      callsign: "Alice",
      avatarKey: "phantom",
      ready: false,
      connected: true,
      hp: 100,
      shield: 50,
      score: 0,
      eliminations: 0,
      posX: 0.3,
      posY: 0.5,
      updatedAt: ts,
    })
  );

  // Unfiltered room list rejected
  await assertFails(carol.collection("rooms").get());
  // Filtered room list matching Kotlin query succeeds
  await assertSucceeds(alice.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get());

  // Bob joins room
  await assertSucceeds(
    bob.collection("rooms").doc(code).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bob.collection("rooms").doc(code).collection("players").doc(BOB_UID).set({
      userId: BOB_UID,
      roomCode: code,
      memberUids: [ALICE_UID, BOB_UID],
      callsign: "Bob",
      avatarKey: "viper",
      ready: false,
      connected: true,
      hp: 100,
      shield: 50,
      score: 0,
      eliminations: 0,
      posX: 0.7,
      posY: 0.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Bob syncs memberUids onto Alice player doc
  await assertSucceeds(
    bob.collection("rooms").doc(code).collection("players").doc(ALICE_UID).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Carol cannot join full 2-player room
  await assertFails(
    carol.collection("rooms").doc(code).update({
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid 20-damage hit event succeeds
  await assertSucceeds(
    alice.collection("rooms").doc(code).collection("events").doc("ev1").set({
      roomCode: code,
      memberUids: [ALICE_UID, BOB_UID],
      shooterUid: ALICE_UID,
      targetUid: BOB_UID,
      damage: 20,
      eventType: "HIT",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Tampered 100-damage hit event fails anti-cheat check
  await assertFails(
    alice.collection("rooms").doc(code).collection("events").doc("ev_cheat").set({
      roomCode: code,
      memberUids: [ALICE_UID, BOB_UID],
      shooterUid: ALICE_UID,
      targetUid: BOB_UID,
      damage: 100,
      eventType: "HIT",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Self-hit event rejected
  await assertFails(
    alice.collection("rooms").doc(code).collection("events").doc("ev_self").set({
      roomCode: code,
      memberUids: [ALICE_UID, BOB_UID],
      shooterUid: ALICE_UID,
      targetUid: ALICE_UID,
      damage: 20,
      eventType: "HIT",
      createdAt: new Date(Date.now() - 500),
    })
  );
});
