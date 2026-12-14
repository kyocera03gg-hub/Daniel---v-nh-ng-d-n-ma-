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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_1").set({
      userId: ALICE_UID,
      type: "expense",
      amount: 45000,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "An pho",
      conf: 0.9,
      why: ["an pho"],
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/wallets`).doc("w1").set({
      userId: ALICE_UID,
      name: "Tien mat",
      kind: "cash",
      open: 1000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/wallets`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/wallets`).doc("w1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/wallets`).doc("w1").update({ name: "Hijack", updatedAt: past }));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/wallets`).doc("w1").delete());
});

test("Owner CRUD & partial updates succeed across all entities", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 2000);
  const now = new Date(Date.now() - 500);

  // Settings
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/settings`).doc("ledger").set({
      userId: ALICE_UID,
      limit: 15000000,
      goal: 3000000,
      salary: 20000000,
      dayLimit: 300000,
      dismissedKeys: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/settings`).doc("ledger").update({
      dayLimit: 350000,
      updatedAt: now,
    })
  );

  // Wallet
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/wallets`).doc("w1").set({
      userId: ALICE_UID,
      name: "VCB",
      kind: "bank",
      open: 5000000,
      bank: "Vietcombank",
      tail: "1234",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Category
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/categories`).doc("an").set({
      userId: ALICE_UID,
      name: "An uong",
      type: "expense",
      color: "#f59e0b",
      kw: ["pho", "bun"],
      budget: 4000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Transaction
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx1").set({
      userId: ALICE_UID,
      type: "expense",
      amount: 55000,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "Pho bo",
      conf: 0.95,
      why: ["pho"],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx1").update({
      amount: 60000,
      cat: "an",
      updatedAt: now,
    })
  );

  // Debt
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("d1").set({
      userId: ALICE_UID,
      dir: "lend",
      name: "Minh",
      amt: 200000,
      paid: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("d1").update({
      paid: true,
      updatedAt: now,
    })
  );

  // Recurring
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/recurring`).doc("r1").set({
      userId: ALICE_UID,
      type: "expense",
      amt: 3500000,
      cat: "nha",
      wal: "w1",
      day: 5,
      note: "Tien nha",
      next: "2027-01-05",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Goal
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/goals`).doc("g1").set({
      userId: ALICE_UID,
      name: "Quy du phong",
      goalType: "emergency",
      target: 30000000,
      saved: 5000000,
      prio: 1,
      contrib: [{ date: "2026-12-14", amt: 1000000 }],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Campaign
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/campaigns`).doc("c1").set({
      userId: ALICE_UID,
      name: "Tiet kiem 30 ngay",
      campType: "goal",
      target: 3000000,
      unit: 0,
      days: 30,
      start: "2026-12-14",
      done: { "0": "2026-12-14" },
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Reject invalid payloads, extra @DocumentId id key, future timestamps, and immutable field mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  // Extra id field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_bad_id").set({
      id: "tx_bad_id",
      userId: ALICE_UID,
      type: "expense",
      amount: 10000,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "Test",
      conf: 0.9,
      why: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_future").set({
      userId: ALICE_UID,
      type: "expense",
      amount: 10000,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "Test",
      conf: 0.9,
      why: [],
      createdAt: future,
      updatedAt: future,
    })
  );

  // Negative amount
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_neg").set({
      userId: ALICE_UID,
      type: "expense",
      amount: -500,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "Test",
      conf: 0.9,
      why: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Mutating createdAt on update
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_imm").set({
      userId: ALICE_UID,
      type: "expense",
      amount: 20000,
      date: "2026-12-14",
      wallet: "w1",
      cat: "an",
      note: "Cafe",
      conf: 0.9,
      why: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_imm").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
