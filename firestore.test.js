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

function validProfilePayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId,
    name: "Halo Bumper Jumper",
    gameGenre: "Shooter",
    deadzone: 0.06,
    triggerHairline: 0.45,
    curve: "PRECISION",
    hapticStrength: "CRISP",
    turboButtons: ["X"],
    turboRateHz: 14,
    buttonRemap: { LB: "A", A: "LB" },
    customKeyRemap: { START: 66 },
    clientUpdatedAtMs: Date.now() - 2000,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validSyncStatePayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId,
    activeProfileId: "fps_bumper_jumper",
    playerSlot: 1,
    deviceName: "Pixel 9 Pro",
    clientUpdatedAtMs: Date.now() - 2000,
    deletedPresetTombstones: { custom_old_1: 1700000000000 },
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validCommunityPayload(authorUid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    authorUid,
    authorName: "MasterChief360",
    name: "Pro Halo Setup",
    gameGenre: "Shooter",
    description: "Zero deadzone drift with crisp haptics.",
    deadzone: 0.05,
    triggerHairline: 0.5,
    curve: "PRECISION",
    hapticStrength: "CRISP",
    turboButtons: [],
    turboRateHz: 12,
    buttonRemap: { LB: "A" },
    customKeyRemap: {},
    downloads: 0,
    isPublic: true,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validRelayRoomPayload(hostUid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    hostUid,
    hostName: "Pixel 9 Pro",
    status: "waiting",
    playerSlot: 1,
    buttonMask: 0,
    lx: 0.0,
    ly: 0.0,
    rx: 0.0,
    ry: 0.0,
    lt: 0.0,
    rt: 0.0,
    seq: 0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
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

// --- 1. PRIVATE USER PROFILES (/users/{userId}/profiles/{profileId}) ---

test("Unauthenticated user cannot read or write user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("profiles").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("p1")
      .set(validProfilePayload(ALICE_UID))
  );
});

test("Owner can create, list, update, and delete own profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("profiles")
    .doc("preset_1");

  await assertSucceeds(ref.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").get()
  );
  await assertSucceeds(
    ref.update({
      name: "Updated Halo Setup",
      deadzone: 0.09,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(ref.delete());
});

test("Cross-user access to another user's profile fails", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("preset_1")
      .set(validProfilePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("preset_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("preset_2")
      .set(validProfilePayload(BOB_UID))
  );
});

test("Shadow field injection or invalid deadzone on profile fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("bad_1")
      .set(validProfilePayload(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("bad_2")
      .set(validProfilePayload(ALICE_UID, { deadzone: 0.99 }))
  );
});

test("Owner can manage sync_state while cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceSyncRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sync_state")
    .doc("current");

  await assertSucceeds(aliceSyncRef.set(validSyncStatePayload(ALICE_UID)));
  await assertSucceeds(
    aliceSyncRef.update({
      activeProfileId: "retro_keyboard",
      playerSlot: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sync_state").doc("current").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sync_state")
      .doc("current")
      .set(validSyncStatePayload(BOB_UID))
  );

  // Invalid playerSlot or ghost field rejected
  await assertFails(
    aliceSyncRef.update({
      playerSlot: 9,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceSyncRef.set(validSyncStatePayload(ALICE_UID, { isAdmin: true }))
  );
});

// --- 2. COMMUNITY PRESET HUB (/community_presets/{presetId}) ---

test("Signed-in user can publish and query public community presets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("community_presets")
      .doc("comm_1")
      .set(validCommunityPayload(ALICE_UID))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(
    bobDb.collection("community_presets").where("isPublic", "==", true).get()
  );
  // Unfiltered list without isPublic == true must fail
  await assertFails(bobDb.collection("community_presets").get());
});

test("Community preset rejects non-zero initial downloads and identity spoofing", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("community_presets")
      .doc("spoof_1")
      .set(validCommunityPayload(ALICE_UID))
  );
  await assertFails(
    bobDb
      .collection("community_presets")
      .doc("inflated_1")
      .set(validCommunityPayload(BOB_UID, { downloads: 999 }))
  );
});

test("Community user can increment downloads by +1 but cannot mutate author fields", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("community_presets")
      .doc("comm_1")
      .set(validCommunityPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = bobDb.collection("community_presets").doc("comm_1");

  await assertSucceeds(
    ref.update({ downloads: 1, updatedAt: new Date(Date.now() - 500) })
  );
  // Jumping by +5 fails
  await assertFails(
    ref.update({ downloads: 6, updatedAt: new Date(Date.now() - 200) })
  );
  // Modifying preset name by non-author fails
  await assertFails(
    ref.update({ name: "Hijacked", updatedAt: new Date(Date.now() - 200) })
  );
  // Non-author delete fails
  await assertFails(ref.delete());
});

// --- 3. CLOUD RELAY ROOMS (/relay_rooms/{roomCode}) ---

test("Host creates waiting relay room, guest joins, host streams input and closes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceRoom = aliceDb.collection("relay_rooms").doc("X360AB");
  await assertSucceeds(aliceRoom.set(validRelayRoomPayload(ALICE_UID)));

  // Host can list own rooms; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("relay_rooms").where("hostUid", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("relay_rooms").get());

  // Guest joins waiting room
  const bobRoom = bobDb.collection("relay_rooms").doc("X360AB");
  await assertSucceeds(bobRoom.get());
  await assertSucceeds(
    bobRoom.update({
      guestUid: BOB_UID,
      status: "active",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Host streams controller state
  await assertSucceeds(
    aliceRoom.update({
      buttonMask: 17,
      lx: 0.75,
      lt: 0.9,
      seq: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Guest cannot mutate stick values
  await assertFails(
    bobRoom.update({
      lx: -1.0,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Host closes room; terminal lock prevents subsequent updates
  await assertSucceeds(
    aliceRoom.update({
      status: "closed",
      updatedAt: new Date(Date.now() - 50),
    })
  );
  await assertFails(
    aliceRoom.update({
      seq: 2,
      updatedAt: new Date(Date.now()),
    })
  );
});

test("Invalid roomCode or unauthenticated relay access fails", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("relay_rooms").doc("X360AB").get());

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("relay_rooms")
      .doc("lowercase")
      .set(validRelayRoomPayload(ALICE_UID))
  );
});
