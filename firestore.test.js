const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_admin_123";
const BOB_UID = "bob_admin_456";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user cannot read or write any Xtream Core collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauth.collection(`users/${ALICE_UID}/channels`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/subscribers`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/bouquets`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/categories`).get());
  await assertFails(unauth.doc(`users/${ALICE_UID}/settings/panel`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/categories/cat_1`).set({
      name: "Esportes",
      sortOrder: 1,
      categoryType: "LIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Cross-user isolation blocks Bob from accessing Alice's panel data", async () => {
  const ts = pastDate();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/channels/ch_1`).set({
      name: "Canal Alice HD",
      streamUrl: "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
      categoryId: "cat_1",
      categoryName: "Testes",
      streamType: "HLS",
      status: "ONLINE",
      bitrateKbps: 4500,
      resolution: "FHD",
      activeViewers: 0,
      transcodeEnabled: false,
      recordEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await ctx.firestore().doc(`users/${ALICE_UID}/subscribers/sub_1`).set({
      username: "alice_line",
      password: "Password123",
      status: "ACTIVE",
      maxConnections: 2,
      activeConnections: 0,
      expiresAtEpochMs: Date.now() + 86400000,
      bouquetIds: [],
      outputFormat: "m3u8",
      autoRenewEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.doc(`users/${ALICE_UID}/channels/ch_1`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/channels`).get());
  await assertFails(bob.doc(`users/${ALICE_UID}/subscribers/sub_1`).get());
  await assertFails(
    bob.doc(`users/${ALICE_UID}/channels/ch_1`).update({ status: "OFFLINE", updatedAt: pastDate(1000) })
  );
});

test("PanelConfig create, partial update, and validation guards match Kotlin repository", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();
  const ref = alice.doc(`users/${ALICE_UID}/settings/panel`);

  await assertSucceeds(
    ref.set({
      serverName: "Xtream Core BR-01",
      serverHost: "https://panel.xtreamcore.tv",
      serverPort: 8080,
      rtmpPort: 1935,
      defaultOutputFormat: "m3u8",
      maxTotalConnections: 5000,
      autoExpireEnabled: true,
      defaultTrialHours: 24,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid partial update preserving createdAt including external access & panel login
  await assertSucceeds(
    ref.update({
      serverName: "Xtream Core SP-02",
      webhookUrl: "https://example.com/hook",
      externalAccessEnabled: true,
      externalHost: "meu-servidor.ddns.net",
      externalPort: 8443,
      useHttpsExternal: true,
      panelLoginRequired: true,
      panelUsername: "admin_master",
      panelPasswordHash: "a3f5c8e9102b3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e",
      panelPasswordSalt: "9f8e7d6c5b4a3210",
      updatedAt: pastDate(1000),
    })
  );

  // Invalid external port fails
  await assertFails(
    ref.update({
      externalPort: 70000,
      updatedAt: pastDate(600),
    })
  );

  // Invalid port fails
  await assertFails(
    ref.update({
      serverPort: 99999,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    ref.update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("ChannelCategory and ChannelStream CRUD match Kotlin payloads (no id field)", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  // Empty list allowed for owner
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/categories`).get());
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/channels`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/categories/cat_hls`).set({
      name: "Testes HLS",
      sortOrder: 1,
      categoryType: "LIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const chRef = alice.doc(`users/${ALICE_UID}/channels/ch_mux`);
  await assertSucceeds(
    chRef.set({
      name: "Mux Adaptive Live",
      streamUrl: "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
      categoryId: "cat_hls",
      categoryName: "Testes HLS",
      epgChannelId: "mux.test.hd",
      streamType: "HLS",
      status: "ONLINE",
      bitrateKbps: 4500,
      resolution: "FHD",
      activeViewers: 0,
      transcodeEnabled: false,
      recordEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Status toggle partial update
  await assertSucceeds(
    chRef.update({
      status: "STANDBY",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field / @DocumentId `id` injection on create
  await assertFails(
    alice.doc(`users/${ALICE_UID}/channels/ch_bad`).set({
      id: "ch_bad",
      name: "Bad Channel",
      streamUrl: "https://example.com/a.m3u8",
      categoryId: "cat_hls",
      categoryName: "Testes HLS",
      streamType: "HLS",
      status: "ONLINE",
      bitrateKbps: 1000,
      resolution: "HD",
      activeViewers: 0,
      transcodeEnabled: false,
      recordEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    chRef.update({
      status: "OFFLINE",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(chRef.delete());
});

test("Bouquet, SubscriberLine, and immutable ActivityLog enforce strict schema", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/bouquets/bq_full`).set({
      name: "Full HD Premium",
      description: "Todos os canais HD",
      channelIds: ["ch_1", "ch_2"],
      activeEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const subRef = alice.doc(`users/${ALICE_UID}/subscribers/sub_demo`);
  await assertSucceeds(
    subRef.set({
      username: "xc_client01",
      password: "SecurePass99",
      fullName: "Cliente Teste",
      status: "ACTIVE",
      maxConnections: 2,
      activeConnections: 1,
      expiresAtEpochMs: Date.now() + 86400000 * 30,
      bouquetIds: ["bq_full"],
      outputFormat: "m3u8",
      autoRenewEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid extend (+30d) partial update
  await assertSucceeds(
    subRef.update({
      expiresAtEpochMs: Date.now() + 86400000 * 60,
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );

  // Invalid username characters rejected
  await assertFails(
    alice.doc(`users/${ALICE_UID}/subscribers/sub_bad`).set({
      username: "invalid user!",
      password: "SecurePass99",
      status: "ACTIVE",
      maxConnections: 1,
      activeConnections: 0,
      expiresAtEpochMs: Date.now() + 86400000,
      bouquetIds: [],
      outputFormat: "m3u8",
      autoRenewEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ActivityLog is create/read/delete only (no updates allowed)
  const logRef = alice.doc(`users/${ALICE_UID}/logs/log_1`);
  await assertSucceeds(
    logRef.set({
      action: "ASSINANTE_CRIADO",
      detail: "Linha 'xc_client01' provisionada",
      severity: "SUCCESS",
      createdAt: ts,
    })
  );
  await assertFails(
    logRef.update({
      detail: "Tampered log entry",
    })
  );
});
