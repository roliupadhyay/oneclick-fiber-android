# Permanent AI Assistant Rules & Architectural Guidelines (`AI_RULES.md`)

This document establishes non-negotiable architectural rules, integration invariants, and preservation mandates for all future AI assistant or Google AI Studio sessions working on the **OneClick Fiber & IPTV Android Ecosystem** (`com.oneclick.customer` / `com.oneclick.adminsync`).

---

## 1. Firebase Project & Database Invariant
- **NEVER** create a new Firebase project, new Firebase App, or new Firestore database ID.
- **ALWAYS** use the existing pre-configured Firebase project `oneclick-internet` and its `(default)` Firestore database instance (`FirebaseProvider.DEFAULT_DATABASE_ID = "(default)"`).

## 2. No Renaming or Duplication of Codebase Files
- **NEVER** rename or duplicate existing files, Kotlin classes, Compose functions, or package names (`com.oneclick.customer` for Customer App, `com.oneclick.adminsync` for Admin Sync App).
- **ALWAYS** inspect and edit existing files in place using surgical edits (`replace_file_content` / `multi_replace_file_content`) to prevent `Redeclaration` errors, missing symbol resolution issues, or duplicate launcher icon resource conflicts.

## 3. Build Configuration & CI/CD Integrity
- **NEVER** modify `.github/workflows/build-apk.yml` signing secrets (`ANDROID_KEYSTORE_BASE64`) or release signing configurations (`debug.keystore`, `debug.keystore.base64`, `my-upload-key.jks`).
- **NEVER** add `foojay-resolver-convention` or arbitrary toolchain plugins to `settings.gradle.kts` or root `build.gradle.kts` that disrupt the stable Android SDK toolchain.

## 4. Business Logic & Feature Invariants
- **ALWAYS** preserve our exact Kalyan East (421306) Fiber (`50–500 Mbps`) & One IPTV plans, pricing structures, PayU & Easebuzz gateway toggles (`PaymentGatewaysConfig`), corporate A4 PDF Invoice layout (`PdfReceiptGenerator`, `MediaStore.Downloads`, `PrintManager`), bilingual notice pop-ups (`BilingualNoticeDialog`), and real-time `customer_logs` / `payments` / `admin_sync` telemetry.
