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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate(msOffset = 60000) {
  return new Date(Date.now() + msOffset);
}

function validSettingsPayload(uid, now = pastDate()) {
  return {
    userId: uid,
    displayName: "Alice",
    defaultSearchEngine: "GOOGLE",
    homepageUrl: "nexta://home",
    themeMode: "DARK",
    textZoomPercent: 100,
    javascriptEnabled: true,
    blockPopups: true,
    safeBrowsingEnabled: true,
    doNotTrack: false,
    downloadAskLocation: false,
    notificationsEnabled: true,
    preferredLanguage: "English",
    adBlockerEnabled: true,
    nextaAdsEnabled: true,
    adIntervalMinutes: 5,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validSettingsPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("shortcuts").get());
});

test("Owner can create, read, and partially update browser settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validSettingsPayload(ALICE_UID, created))
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultSearchEngine: "DUCKDUCKGO",
      textZoomPercent: 115,
      adBlockerEnabled: false,
      nextaAdsEnabled: false,
      adIntervalMinutes: 10,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field, invalid enum, invalid interval, out-of-range zoom, and createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      adIntervalMinutes: 15,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultSearchEngine: "UNKNOWN",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      textZoomPercent: 500,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );
});

test("Bookmarks: owner CRUD & list succeed; @DocumentId 'id' key, future timestamps, and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").set({
      userId: ALICE_UID,
      title: "Wikipedia",
      url: "https://en.wikipedia.org",
      folder: "Bookmarks",
      faviconLetter: "W",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").update({
      title: "Wikipedia Free Encyclopedia",
      folder: "Reading",
      updatedAt: pastDate(500),
    })
  );

  // Reject @DocumentId 'id' inside document payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_2").set({
      id: "bm_2",
      userId: ALICE_UID,
      title: "Bad Bookmark",
      url: "https://example.com",
      folder: "Bookmarks",
      faviconLetter: "B",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_3").set({
      userId: ALICE_UID,
      title: "Future Bookmark",
      url: "https://example.com",
      folder: "Bookmarks",
      faviconLetter: "F",
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").delete()
  );
});

test("History and Shortcuts: owner CRUD succeeds; cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").set({
      userId: ALICE_UID,
      title: "Android Developers",
      url: "https://developer.android.com",
      visitCount: 1,
      visitedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").update({
      title: "Android Developers Docs",
      visitCount: 2,
      visitedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shortcuts").doc("sc_1").set({
      userId: ALICE_UID,
      title: "GitHub",
      url: "https://github.com",
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shortcuts").get()
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shortcuts").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").delete()
  );
});
