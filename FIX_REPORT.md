# OneClickFiberAndroid — A-to-Z Fix Report

**Date:** 2027-01-01  
**Scope:** `OneClickFiberAndroid` (`OneClickAdmin_Sync` and `OneClickNetWebsite` are separate external repositories and were not modified in this workspace.)

## Completed Phases

### Phase 1 & 3 — Strict Customer Ownership & Session Cleanup
- Scoped `BillingLedgerRepository.observeCustomerLedger` strictly to `customerUid == cleanUid` (removed phone-number fallback query).
- Verified owner identity inside `BillingLedgerRepository.payRemainingBalance` and `CustomerDashboardViewModel.payRemainingBalance`.
- Enforced an explicit router command action allow-list (`WifiRouterCommandStatus.ALLOWED_ACTIONS`: `update_wifi`, `refresh_router`, `reboot_router`, `set_gaming_mode`, `forward_camera`) in both `RouterCommandRepository` and `firestore.rules`.
- On logout (`performFullLogout` / `CustomerDashboardViewModel.clearSession`), cancelled active Firestore listener jobs, deleted the active FCM token (`FirebaseProvider.deleteActiveFcmToken`), and cleared local cached files and preferences (`FirebaseProvider.clearLocalAccountCaches`).
- Updated `firestore.rules` for `area_outages`, `billing_ledger` (immutable owner and total amount; client updates limited to `status == 'Pending Verification'`), `used_utrs` (12-digit write-once), `customer_router_status`, and `router_commands` (allow-listed actions, `status == 'pending'`).

### Phase 4 — Sticky Navigation Headers
- Confirmed `CustomerDashboardScreen` keeps a sticky `← Back` header outside the scrollable body above a `HorizontalDivider`.

### Phase 5 — Live Billing, Anti-Fake Payment State Machine & White PDF Invoices
- `BillingLedgerCard` displays active plan with bonus months (`Speed + Base + Extra Free Months`), Paid, Balance Due (`₹`), and Due Date, always opening a full-screen white PDF invoice preview first (`BALANCE DUE` in red, `PAID` in emerald).
- Remaining balance submission validates strict 12-digit numeric UTRs, checks server verification (`/api/verify-payment-utr`), and otherwise locks `used_utrs/{utr}` atomically while marking `status = "Pending Verification"`.
- Added `PayUCheckoutClient.verifyPaymentWithServer` (`POST /api/payu/verify`) and updated `PlansAndPaymentsRepository.upsertVerifiedPayUReturnPayment` and `MainActivity` so non-Razorpay PayU deep-link returns never self-mark a bill `Paid` without server confirmation; unverified returns remain `"Pending Verification"` with a user notice.

### Phase 6 — PII Redaction & Android Release Security
- Centralized masking in `PiiRedactor` for phone numbers, emails, OTPs, verification IDs, and RTSP/HTTP credentials.
- Redacted Logcat error/warning output across `FirestoreErrorHandler`, `OtpAuthClient`, `ReceiptAlertClient`, `FirebaseProvider`, `SingleDeviceSessionManager`, `CustomerLogTracker`, `CustomerDashboardViewModel`, `HomeHubViewModel`, `ReceiptViewModel`, `WifiRadarViewModel`, `SupportViewModel`, `InstallationTrackerViewModel`, and `CustomerProfileViewModel`.
- Hardened `AndroidManifest.xml` (`android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, removed `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, removed `QUICKBOOT_POWERON`).
- Restricted cleartext HTTP in `network_security_config.xml` strictly to `192.168.0.0/16` gateways and `45.195.129.231`.
- Restricted `file_paths.xml` to specific subdirectories (removed root `path="."` entries) and excluded all domains in `backup_rules.xml` and `data_extraction_rules.xml`.
- Hardened WebViews in `InAppPaymentScreen`, `CctvMedia3Player`, `SmartCctvHubCard`, `RouterPasswordChangerScreen`, and `OoklaSpeedTestScreen` (blocked file/content access and non-`http`/`https` schemes, `MIXED_CONTENT_NEVER_ALLOW`, intent redirection restrictions with `CATEGORY_BROWSABLE`). Verified no `addJavascriptInterface` usages exist.
- Enabled R8 minification (`isMinifyEnabled = true`) in `release` buildType with ProGuard keep rules and `Log.v`/`Log.d` stripping (`signingConfigs` untouched).

### Phase 8 — Real-Time Area Outages
- `AreaOutageRepository` and `AreaOutageBroadcastCard` listen to `area_outages` (`isActive == true`) in real time and show a high-visibility amber/red top banner on Home and Dashboard screens.

### Phase 9, 10 & 12 — Reliability States, Cleanup & Documentation
- Added `isOffline`, `isLoadingBillingLedger`, `billingLedgerError`, and `retryBillingLedger()` to `CustomerDashboardViewModel`, backed by `ConnectivityManager` / `NetworkCapabilities`.
- Updated `BillingLedgerCard`, `CustomerDashboardScreen`, and `HomeScreen` to display clear offline banners, loading spinners, error messages with `48.dp` **Retry** buttons, and empty states.
- Removed unused placeholder file and confirmed zero `TODO`/`FIXME`/`HACK`/`NotImplemented` markers remain in `app/src/main/`.
- Generated `FIX_REPORT.md` and `TEST_REPORT.md`.

## External Action Items
- Deploy updated `firestore.rules` to the Firebase project if not yet pushed.
- Ensure backend endpoints `POST /api/verify-payment-utr` and `POST /api/payu/verify` are live on `oneclickinternetbroadbandservices.com` (outside this repository).
- Apply matching ownership, UTR, and outage changes in `OneClickAdmin_Sync` and `OneClickNetWebsite` separately.
