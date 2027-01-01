const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

/**
 * Local Firestore Security Rules Characterization & Regression Suite
 * ------------------------------------------------------------------
 * Covers all 16 Firestore collections referenced by the OneClick Fiber Android app
 * (`com.oneclick.customer`) against the local repo `firestore.rules`.
 *
 * NOTE: Requires Node.js (v18+) with `@firebase/rules-unit-testing` and the
 * Firebase Firestore Emulator to execute:
 *   firebase emulators:exec --only firestore "node --test firestore.test.js"
 *
 * SECURITY GAP TESTS are marked explicitly as characterization tests of the
 * CURRENT repo rules so they accurately reflect deployed-repo rule behavior
 * without modifying `firestore.rules` or live Firebase. When tightening rules
 * in a future phase, flip those assertions to `assertFails` / scoped-auth checks.
 */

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
    documentType: "Aadhaar Card",
    documentUrl: "Show at Installation",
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

// ---------------------------------------------------------------------------
// 1. bookings
// ---------------------------------------------------------------------------
test("[bookings] valid create succeeds (with and without optional GPS/technician fields)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    db.collection("bookings").doc("booking_001").set(validBookingPayload())
  );

  const minimal = validBookingPayload({ txnId: "OCF-1734850001-5678" });
  delete minimal.googleMapsUrl;
  delete minimal.latitude;
  delete minimal.longitude;
  await assertSucceeds(db.collection("bookings").doc("booking_002").set(minimal));
});

test("[bookings] required schema fields enforced (email, documentType, documentUrl)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();

  const missingEmail = validBookingPayload({ txnId: "OCF-1734850002-1111" });
  delete missingEmail.email;
  await assertFails(db.collection("bookings").doc("no_email").set(missingEmail));

  const missingDocType = validBookingPayload({ txnId: "OCF-1734850002-2222" });
  delete missingDocType.documentType;
  await assertFails(db.collection("bookings").doc("no_doctype").set(missingDocType));

  const missingDocUrl = validBookingPayload({ txnId: "OCF-1734850002-3333" });
  delete missingDocUrl.documentUrl;
  await assertFails(db.collection("bookings").doc("no_docurl").set(missingDocUrl));
});

test("[bookings] get/list allowed (SECURITY GAP), update/delete denied (APP DRIFT: markBookingPaymentPaid)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("bookings").doc("booking_seed").set(validBookingPayload());
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const authDb = testEnv.authenticatedContext("user_123").firestore();

  // SECURITY GAP: currently open PII + completionOtp read/list
  await assertSucceeds(unauthDb.collection("bookings").doc("booking_seed").get());
  await assertSucceeds(unauthDb.collection("bookings").get());

  // Blocked by repo rules (app calls merge updates on payment state transitions)
  await assertFails(unauthDb.collection("bookings").doc("booking_seed").update({ status: "Paid" }));
  await assertFails(unauthDb.collection("bookings").doc("booking_seed").delete());
  await assertFails(authDb.collection("bookings").doc("booking_seed").update({ status: "Paid" }));
  await assertFails(authDb.collection("bookings").doc("booking_seed").delete());
});

test("[bookings] rejects tampered amount, status, phone, pin, future timestamp, invalid doc ID", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("bookings").doc("bad_amount").set(validBookingPayload({ amount: 1 })));
  await assertFails(db.collection("bookings").doc("bad_status").set(validBookingPayload({ status: "Paid" })));
  await assertFails(db.collection("bookings").doc("bad_phone").set(validBookingPayload({ mobile: "12345" })));
  await assertFails(db.collection("bookings").doc("bad_pin").set(validBookingPayload({ pin: "400001" })));
  await assertFails(db.collection("bookings").doc("bad id!").set(validBookingPayload()));
  await assertFails(
    db.collection("bookings").doc("future_ts").set(validBookingPayload({ createdAt: new Date(Date.now() + 60000) }))
  );
});

test("[bookings] SECURITY GAP: extra unvalidated keys currently pass (missing keys().hasOnly)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  // Repo firestore.rules lacks `incoming().keys().hasOnly([...])`.
  // Flip these to assertFails when tightening rules in a future phase.
  await assertSucceeds(
    db.collection("bookings").doc("ghost_key").set(validBookingPayload({ isVerified: true }))
  );
  await assertSucceeds(
    db.collection("bookings").doc("with_id").set(validBookingPayload({ id: "with_id" }))
  );
});

// ---------------------------------------------------------------------------
// 2. customers
// ---------------------------------------------------------------------------
test("[customers] create uses isValidBooking; get/list open (SECURITY GAP); update/delete denied (APP DRIFT)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("customers").doc("cust_001").set(validBookingPayload()));
  await assertFails(db.collection("customers").doc("cust_bad").set({ userId: "OCF001", mobile: "9876543210" }));

  // SECURITY GAP: open PII read/list
  await assertSucceeds(db.collection("customers").doc("cust_001").get());
  await assertSucceeds(db.collection("customers").get());

  // Blocked by repo rules (app SingleDeviceSessionManager updates activeAppSessionId)
  await assertFails(db.collection("customers").doc("cust_001").update({ activeAppSessionId: "sess_1" }));
  await assertFails(db.collection("customers").doc("cust_001").delete());
});

// ---------------------------------------------------------------------------
// 3. partial_leads
// ---------------------------------------------------------------------------
test("[partial_leads] write-only create/update for valid IDs (SECURITY GAP: no schema check); reads/deletes denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("partial_leads").doc("lead_001").set({ name: "Test Lead" }));
  await assertSucceeds(db.collection("partial_leads").doc("lead_001").update({ status: "Converted" }));
  await assertFails(db.collection("partial_leads").doc("bad id!").set({ name: "Invalid" }));

  await assertFails(db.collection("partial_leads").doc("lead_001").get());
  await assertFails(db.collection("partial_leads").get());
  await assertFails(db.collection("partial_leads").doc("lead_001").delete());
});

// ---------------------------------------------------------------------------
// 4. referrals (MISSING from repo firestore.rules -> default-deny)
// ---------------------------------------------------------------------------
test("[referrals] APP DRIFT: missing from repo firestore.rules (default-deny)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    db.collection("referrals").doc("ref_001").set({
      referralCode: "OCF-TEST1",
      referredMobile: "9876543210",
    })
  );
  await assertFails(db.collection("referrals").doc("ref_001").get());
  await assertFails(db.collection("referrals").get());
});

// ---------------------------------------------------------------------------
// 5. otp_sessions (MISSING from repo firestore.rules -> default-deny)
// ---------------------------------------------------------------------------
test("[otp_sessions] CRITICAL APP DRIFT: missing from repo firestore.rules (default-deny; move server-side)", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    db.collection("otp_sessions").doc("9876543210").set({
      identifier: "9876543210",
      otp: "123456",
      expiresAt: Date.now() + 300000,
    })
  );
  await assertFails(db.collection("otp_sessions").doc("9876543210").get());
  await assertFails(db.collection("otp_sessions").get());
});

// ---------------------------------------------------------------------------
// 6. notices
// ---------------------------------------------------------------------------
test("[notices] public read/list allowed, all client writes denied", async () => {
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
  await assertFails(db.collection("notices").doc("notice_002").set({ title: "Spoof", body: "Fake" }));
  await assertFails(db.collection("notices").doc("notice_001").update({ title: "Edited" }));
  await assertFails(db.collection("notices").doc("notice_001").delete());
});

// ---------------------------------------------------------------------------
// 7. app_config
// ---------------------------------------------------------------------------
test("[app_config] allows get for customer_android_update & payment_gateways; denies promo_banners (APP DRIFT), list & writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const col = ctx.firestore().collection("app_config");
    await col.doc("customer_android_update").set({ versionCode: 9, versionLabel: "v9" });
    await col.doc("payment_gateways").set({ payuEnabled: true });
    await col.doc("promo_banners").set({ active: true });
    await col.doc("internal_secret").set({ key: "restricted" });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("app_config").doc("customer_android_update").get());
  await assertSucceeds(db.collection("app_config").doc("payment_gateways").get());
  // APP DRIFT: HomeHub/FirebaseProvider prewarms & reads promo_banners, but repo rule denies it.
  await assertFails(db.collection("app_config").doc("promo_banners").get());
  await assertFails(db.collection("app_config").doc("internal_secret").get());
  await assertFails(db.collection("app_config").get());
  await assertFails(db.collection("app_config").doc("customer_android_update").set({ versionCode: 999 }));
  await assertFails(db.collection("app_config").doc("customer_android_update").delete());
});

// ---------------------------------------------------------------------------
// 8. settings
// ---------------------------------------------------------------------------
test("[settings] allows get only for payment_gateways; denies other docs, list & writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("settings").doc("payment_gateways").set({ razorpayEnabled: false });
    await ctx.firestore().collection("settings").doc("other_config").set({ flag: true });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("settings").doc("payment_gateways").get());
  await assertFails(db.collection("settings").doc("other_config").get());
  await assertFails(db.collection("settings").get());
  await assertFails(db.collection("settings").doc("payment_gateways").set({ razorpayEnabled: true }));
  await assertFails(db.collection("settings").doc("payment_gateways").delete());
});

// ---------------------------------------------------------------------------
// 9. plans
// ---------------------------------------------------------------------------
test("[plans] public read/list allowed, all client writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("plans").doc("ocf_100mbps_30d").set({ speedMbps: 100, price: 499 });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("plans").doc("ocf_100mbps_30d").get());
  await assertSucceeds(db.collection("plans").get());
  await assertFails(db.collection("plans").doc("fake_plan").set({ speedMbps: 1000, price: 1 }));
  await assertFails(db.collection("plans").doc("ocf_100mbps_30d").update({ price: 1 }));
  await assertFails(db.collection("plans").doc("ocf_100mbps_30d").delete());
});

// ---------------------------------------------------------------------------
// 10. payments
// ---------------------------------------------------------------------------
test("[payments] get/list open (SECURITY GAP); all client writes denied (APP DRIFT: PlansAndPaymentsRepository)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("payments").doc("pay_001").set({
      invoiceNo: "INV-001",
      amount: 499,
      status: "Paid",
    });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  // SECURITY GAP: unauthenticated financial PII read/list
  await assertSucceeds(db.collection("payments").doc("pay_001").get());
  await assertSucceeds(db.collection("payments").get());

  // Blocked by repo rules (app calls .add() and merge .set() on checkout return)
  await assertFails(db.collection("payments").doc("pay_002").set({ amount: 1, status: "Paid" }));
  await assertFails(db.collection("payments").doc("pay_001").update({ status: "Failed" }));
  await assertFails(db.collection("payments").doc("pay_001").delete());
});

// ---------------------------------------------------------------------------
// 10b. extra_bills (legacy standalone add-on bills)
// ---------------------------------------------------------------------------
test("[extra_bills] historical get/list allowed for backward compatibility; all client writes denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("extra_bills").doc("xb_legacy_001").set({
      bill_no: "XB-2025-001",
      user_id: "cust_legacy",
      mobile_no: "9876543210",
      total_amount: 650,
      remarks: "Dual-band router replacement",
      status: "Paid",
    });
    await ctx.firestore().collection("customers").doc("cust_legacy").set({
      user_id: "cust_legacy",
      full_name: "Legacy Subscriber",
      mobile_no: "9876543210",
    });
    await ctx.firestore().collection("bookings").doc("bk_legacy").set({
      full_name: "Legacy Booking",
      phone: "9876543210",
      status: "Completed",
    });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("extra_bills").doc("xb_legacy_001").get());
  await assertSucceeds(db.collection("extra_bills").get());
  await assertSucceeds(db.collection("customers").doc("cust_legacy").get());
  await assertSucceeds(db.collection("bookings").doc("bk_legacy").get());

  await assertFails(db.collection("extra_bills").doc("xb_new").set({ amount: 100 }));
  await assertFails(db.collection("extra_bills").doc("xb_legacy_001").update({ status: "Unpaid" }));
  await assertFails(db.collection("extra_bills").doc("xb_legacy_001").delete());
});

// ---------------------------------------------------------------------------
// 11. customer_activities
// ---------------------------------------------------------------------------
test("[customer_activities] create/update open (SECURITY GAP: unvalidated); reads/deletes denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("customer_activities").doc("act_001").set({ type: "PARTIAL_LEAD" }));
  await assertSucceeds(db.collection("customer_activities").doc("act_001").update({ status: "Updated" }));
  await assertFails(db.collection("customer_activities").doc("act_001").get());
  await assertFails(db.collection("customer_activities").get());
  await assertFails(db.collection("customer_activities").doc("act_001").delete());
});

// ---------------------------------------------------------------------------
// 12. customer_logs
// ---------------------------------------------------------------------------
test("[customer_logs] create/update open (SECURITY GAP: unvalidated); reads/deletes denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("customer_logs").doc("log_001").set({ intent: "App Opened" }));
  await assertSucceeds(db.collection("customer_logs").doc("log_001").update({ intent: "Tampered" }));
  await assertFails(db.collection("customer_logs").doc("log_001").get());
  await assertFails(db.collection("customer_logs").get());
  await assertFails(db.collection("customer_logs").doc("log_001").delete());
});

// ---------------------------------------------------------------------------
// 13. customer_profiles
// ---------------------------------------------------------------------------
test("[customer_profiles] get/create/update open (SECURITY GAP: unauth overwrite); list/delete denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(db.collection("customer_profiles").doc("prof_001").set({ fullName: "Test" }));
  await assertSucceeds(db.collection("customer_profiles").doc("prof_001").get());
  await assertSucceeds(db.collection("customer_profiles").doc("prof_001").update({ fullName: "Overwritten" }));
  await assertFails(db.collection("customer_profiles").get());
  await assertFails(db.collection("customer_profiles").doc("prof_001").delete());
});

// ---------------------------------------------------------------------------
// 14. service_requests (includes plaintext newWifiPassword in current app)
// ---------------------------------------------------------------------------
test("[service_requests] create/get/list open (CRITICAL SECURITY GAP: plaintext newWifiPassword readable); update/delete denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    db.collection("service_requests").doc("req_001").set({
      type: "WIFI_PASSWORD_CHANGE",
      mobile: "9876543210",
      newWifiPassword: "ExamplePassword123",
      status: "Pending",
    })
  );
  // CRITICAL SECURITY GAP: unauthenticated read/list exposes submitted Wi-Fi passwords & PII
  await assertSucceeds(db.collection("service_requests").doc("req_001").get());
  await assertSucceeds(db.collection("service_requests").get());

  await assertFails(db.collection("service_requests").doc("req_001").update({ status: "Done" }));
  await assertFails(db.collection("service_requests").doc("req_001").delete());
});

// ---------------------------------------------------------------------------
// 15. support_tickets
// ---------------------------------------------------------------------------
test("[support_tickets] create/get/list open (SECURITY GAP: PII & closure OTP); update/delete denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    db.collection("support_tickets").doc("tkt_001").set({
      category: "Red LOS",
      mobile: "9876543210",
      completionOtp: "4829",
      status: "Open",
    })
  );
  await assertSucceeds(db.collection("support_tickets").doc("tkt_001").get());
  await assertSucceeds(db.collection("support_tickets").get());
  await assertFails(db.collection("support_tickets").doc("tkt_001").update({ status: "Resolved" }));
  await assertFails(db.collection("support_tickets").doc("tkt_001").delete());
});

// ---------------------------------------------------------------------------
// 16. tickets (legacy support tickets collection)
// ---------------------------------------------------------------------------
test("[tickets] create/get/list open (SECURITY GAP: PII & closure OTP); update/delete denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    db.collection("tickets").doc("legacy_tkt_001").set({
      category: "No Internet",
      mobile: "9876543210",
      status: "Open",
    })
  );
  await assertSucceeds(db.collection("tickets").doc("legacy_tkt_001").get());
  await assertSucceeds(db.collection("tickets").get());
  await assertFails(db.collection("tickets").doc("legacy_tkt_001").update({ status: "Closed" }));
  await assertFails(db.collection("tickets").doc("legacy_tkt_001").delete());
});
