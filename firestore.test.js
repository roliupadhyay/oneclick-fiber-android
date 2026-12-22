const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validBookingPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    fullName: "Rohan Sharma",
    mobile: "9876543210",
    whatsapp: "9876543210",
    email: "rohan@example.com",
    area: "Katemanivali (421306)",
    building: "Sai Krupa Apt",
    flatNo: "B-304",
    pin: "421306",
    amount: 300,
    status: "Pending Payment",
    txnId: "OCF-1734850000-1234",
    googleMapsUrl: "https://www.google.com/maps?q=19.2241,73.1362",
    latitude: 19.2241,
    longitude: 73.1362,
    createdAt: now,
    updatedAt: now,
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

test("Public customer: valid booking create succeeds (with and without optional fields)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    db.collection("bookings").doc("booking_001").set(validBookingPayload())
  );

  const minimal = validBookingPayload({ txnId: "OCF-1734850001-5678" });
  delete minimal.email;
  delete minimal.googleMapsUrl;
  delete minimal.latitude;
  delete minimal.longitude;
  await assertSucceeds(db.collection("bookings").doc("booking_002").set(minimal));
});

test("Public customer: can track bookings by query, cannot update or delete bookings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("bookings").doc("booking_seed").set(validBookingPayload());
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const authDb = testEnv.authenticatedContext("user_123").firestore();

  await assertSucceeds(unauthDb.collection("bookings").doc("booking_seed").get());
  await assertSucceeds(unauthDb.collection("bookings").get());
  await assertFails(
    unauthDb.collection("bookings").doc("booking_seed").update({ status: "Paid" })
  );
  await assertFails(unauthDb.collection("bookings").doc("booking_seed").delete());
  await assertFails(
    authDb.collection("bookings").doc("booking_seed").update({ status: "Paid" })
  );
  await assertFails(authDb.collection("bookings").doc("booking_seed").delete());
});

test("Security bounds: rejects tampered amount, wrong status, invalid phone, ghost keys, id field, and future timestamp", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    db.collection("bookings").doc("bad_amount").set(validBookingPayload({ amount: 1 }))
  );
  await assertFails(
    db.collection("bookings").doc("bad_status").set(validBookingPayload({ status: "Paid" }))
  );
  await assertFails(
    db.collection("bookings").doc("bad_phone").set(validBookingPayload({ mobile: "12345" }))
  );
  await assertFails(
    db.collection("bookings").doc("bad_pin").set(validBookingPayload({ pin: "400001" }))
  );
  await assertFails(
    db
      .collection("bookings")
      .doc("ghost_key")
      .set(validBookingPayload({ isVerified: true }))
  );
  await assertFails(
    db
      .collection("bookings")
      .doc("with_id")
      .set(validBookingPayload({ id: "with_id" }))
  );
  await assertFails(
    db
      .collection("bookings")
      .doc("future_ts")
      .set(validBookingPayload({ createdAt: new Date(Date.now() + 60000) }))
  );
});

test("Public notices: read/list allowed, all client writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("notices").doc("notice_001").set({
      title: "Scheduled Maintenance",
      body: "Fiber check in Kalyan East from 2 AM to 3 AM.",
      createdAt: new Date(Date.now() - 5000),
    });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("notices").doc("notice_001").get());
  await assertSucceeds(db.collection("notices").get());
  await assertFails(
    db.collection("notices").doc("notice_002").set({ title: "Spoof", body: "Fake" })
  );
  await assertFails(
    db.collection("notices").doc("notice_001").update({ title: "Edited" })
  );
  await assertFails(db.collection("notices").doc("notice_001").delete());
});

test("App update config: only customer_android_update get allowed; list and writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("app_config").doc("customer_android_update").set({
      versionCode: 2,
      versionLabel: "v2",
      apkUrl: "https://github.com/roliupadhyay/oneclick-fiber-android/releases/latest/download/OneClickFiber-latest.apk",
    });
    await ctx.firestore().collection("app_config").doc("internal_secret").set({
      key: "restricted",
    });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("app_config").doc("customer_android_update").get());
  await assertFails(db.collection("app_config").doc("internal_secret").get());
  await assertFails(db.collection("app_config").get());
  await assertFails(
    db.collection("app_config").doc("customer_android_update").set({ versionCode: 999 })
  );
  await assertFails(db.collection("app_config").doc("customer_android_update").delete());
});
