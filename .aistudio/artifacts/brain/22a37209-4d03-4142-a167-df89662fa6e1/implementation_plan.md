# NEXORA CLOUD (by DEV BAGJA / KRUZENLAB) — Phase 0 Audit & Migration Plan

A standalone Android (Kotlin, Jetpack Compose, and SQLite) cloud storage and media gallery app combining the Material Expressive Lavender UI foundation with Telegram TDLib as the sole cloud provider.

## User Review & Critical Decisions

> [!IMPORTANT]
> **Repository Audit Finding & Next Gate**: Currently, this workspace contains only the React + Vite web rewrite of Lavender Photos and static screenshot/branding assets. Neither the original Android Kotlin/Jetpack Compose Lavender sources nor the NEXORA TDLib reference sources (`TdClient`, `TdCloud`, `LocalFileDatabase`, `NexoraTransfers`, `NexoraBackup`) or TDLib AAR/JNI binaries are present on disk yet. Per your confirmed decision, no TDLib bindings will be fabricated and Phase 1 will not start until you provide or upload those source files and binaries and approve this Phase 0 plan.

- **Confirmed Decision 1 (Source Provisioning)**: Wait for your upload of the NEXORA TDLib reference files, local `libtd` AAR/JNI binaries, and any custom Android Lavender base files before migrating or removing the current web workspace.
- **Confirmed Decision 2 (TDLib Packaging)**: Integrate Telegram TDLib via a local prebuilt AAR and native `jniLibs` (`arm64-v8a`, `armeabi-v7a`, `x86_64`) without rebuilding TDLib from source or fabricating bindings.
- **Confirmed Decision 3 (Android SDK & Toolchain)**: Configure the Gradle Android build for **JDK 17**, **Compile / Target SDK 35**, and **Min SDK 26**, using local SQLite, WorkManager, and Storage Access Framework (SAF).
- **Strict Scope Boundary**: Completely exclude any references, dependencies, or modules related to Nexora Link, Vercel, Node.js backends, PostgreSQL, Google Drive, Google Photos, GitHub Storage, or external token servers.

---

## 1. Overview & Core Concept

- **What It Does**: Provides a privacy-first native Android gallery and cloud vault where users browse local device media alongside encrypted/backed-up files stored exclusively via Telegram TDLib (`Saved Messages` / dedicated cloud channels), backed by a local SQLite metadata index and WorkManager transfer queue.
- **Target Audience / Persona**: Privacy-conscious Android users and self-sovereign creators who want an expressive native gallery experience without relying on centralized third-party cloud APIs or external relay servers.
- **Key Value**: Zero external backend infrastructure—authentication, chunked uploads/downloads, and album backups execute directly on-device between Kotlin/SQLite and the official Telegram TDLib native library.

---

## 2. User Experience & Visual Design

- **Key User Flows**:
  - **TDLib Onboarding & Session Gate**: Native Compose login flow supporting Telegram phone number, verification code, and 2FA password states directly via TDLib authorization callbacks.
  - **Unified Media Timeline & Albums**: Lavender's date-grouped photo/video grid, album views, album groups, tag search, favourites, and trash bin extended with cloud sync indicators and on-demand TDLib streaming/downloading.
  - **Transfers & Auto-Backup Center**: Live upload/download queue driven by WorkManager + foreground notification progress, plus SAF folder selection for automatic background backup.
- **Visual Identity & Theme**:
  - *Aesthetic Direction*: Material Expressive gallery aesthetic inherited from Lavender Photos—clean edge-to-edge grids, floating bottom navigation capsule, modal action sheets, and tactile rounded containers.
  - *Color Palette & Mood*: Preserve Lavender's 10 signature Material 3 themes (`Butterfly`, `Apple`, `Mint`, `Cactus`, `Dragon Fruit`, `Apricot`, `Forest`, `Lemon`, `Ocean`, `Sunset`) with System, Light, Dark, and pure-black AMOLED Night modes.
  - *Typography & Hierarchy*: High-legibility sans-serif display headings paired with tabular numeric monospace counters for file sizes, transfer speeds, and EXIF metadata.
- **Interactive Feedback & Motion**: Smooth shared-element viewer transitions, deterministic WorkManager progress bars for TDLib uploads/downloads, and clear non-blocking snackbar confirmations.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Pause Destructive Cleanup Until Source Upload**
  - *Chosen Approach*: Keep the current workspace intact until your Android Lavender + NEXORA TDLib sources are uploaded, then execute Phase 0 cleanup (removing web/Node artifacts and any legacy non-TDLib cloud references) alongside applying the Android Gradle and Manifest setup.
  - *Why*: Deleting the current web workspace before receiving the Android/TDLib sources would leave an empty project unable to compile or preview.
  - *Alternatives Considered*: Scaffolding empty TDLib stubs immediately—rejected because fabricating TDLib methods violates the strict constraint.
- **Decision 2: Local `libtd` AAR + Prebuilt `jniLibs` Over Remote Wrappers**
  - *Chosen Approach*: Configure Gradle to consume a local AAR / JNI library bundle directly (`implementation(files(...))` or local module) with ABI packaging rules for Kotlin + TDLib JNI.
  - *Why*: Guarantees exact method-signature compatibility with your existing `TdClient` and `TdCloud` code without unverified third-party Maven wrappers.
  - *Alternatives Considered*: Building TDLib C++ from source via NDK or using third-party Maven artifacts—rejected due to build overhead and constraint against rebuilding TDLib.
- **Decision 3: Direct Local SQLite + WorkManager Persistence**
  - *Chosen Approach*: Store local media indexes, TDLib message/file mappings, and transfer states in local SQLite, orchestrated by Android WorkManager for reliable background uploads and SAF directory sync.
  - *Why*: Eliminates any dependency on external Node.js, PostgreSQL, or token servers while surviving process death and network interruptions.

---

## 4. Technical Architecture & Data Strategy

### Architecture & Component Diagram

```
┌─────────────────────────────────────────────────────────────────────────┐
│                     NEXORA CLOUD (Android APK)                          │
│  Compose Material 3 Expressive Shell · Navigation · 10 Lavender Themes  │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
          ┌─────────────────────────┼─────────────────────────┐
          ▼                         ▼                         ▼
┌───────────────────┐   ┌───────────────────────┐   ┌───────────────────┐
│   Lavender UI     │   │  NEXORA Cloud & Sync  │   │  Device & Media   │
│  Timeline, Grid,  │   │  Auth, Transfers UI,  │   │  MediaStore, SAF  │
│  Viewer, Search   │   │  Backup Preferences   │   │  Directory Grants │
└─────────┬─────────┘   └───────────┬───────────┘   └─────────┬─────────┘
          │                         │                         │
          └─────────────────────────┼─────────────────────────┘
                                    ▼
                    ┌───────────────────────────────┐
                    │   WorkManager & Coordinators  │
                    │  NexoraTransfers · Backup     │
                    └───────┬───────────────┬───────┘
                            │               │
                            ▼               ▼
             ┌──────────────────┐       ┌────────────────────────┐
             │      SQLite      │       │  Telegram TDLib Layer  │
             │ LocalFileDatabase│       │  TdClient  ·  TdCloud  │
             │ Indexes & Queue  │       │  Local libtd AAR + JNI │
             └──────────────────┘       └───────────┬────────────┘
                                                    │
                                                    ▼
                                        ┌────────────────────────┐
                                        │   Telegram MTProto     │
                                        │   (Cloud Storage Only) │
                                        └────────────────────────┘
```

### Phase 0 Audit & Migration Matrix

| Domain / Layer | Current Workspace Status | Phase 0 Action Upon Approval & Source Upload |
| :--- | :--- | :--- |
| **Web / Node Artifacts** | Active React + Vite + Tailwind app present | Remove Vite/npm web shell once Android project base and TDLib sources are restored |
| **Lavender Android UI Base** | Removed during prior web port; design tokens preserved | Restore Kotlin + Compose theme, navigation, grids, viewer, and settings screens |
| **NEXORA TDLib Core** | Not present on disk yet | Import your `TdClient`, `TdCloud`, `LocalFileDatabase`, `NexoraTransfers`, and `NexoraBackup` sources verbatim |
| **TDLib Native Binary** | Not present on disk yet | Place local `libtd` AAR / `jniLibs` into the Android app module libs/jni directory |
| **Obsolete Cloud & Backend Refs** | Immich references exist in current UI data | Purge all Immich, Nexora Link, Vercel, Node.js, PostgreSQL, Google Drive/Photos, GitHub Storage, and token server code/dependencies |
| **Android Build & Manifest** | Not present on disk yet | Generate & configure Gradle version catalog, build scripts, and `AndroidManifest.xml` for Target SDK 35 / Min SDK 26 / JDK 17 |

### Target Build & Manifest Specification (Ready to Apply on Confirmation)

- **Toolchain & SDKs**: Android Gradle Plugin compatible with JDK 17 (`JavaVersion.VERSION_17`, `jvmTarget = "17"`), `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`, Kotlin + Compose Compiler plugin.
- **Approved Libraries**: Jetpack Compose Material 3 & Navigation, AndroidX Core / Lifecycle / Activity Compose, AndroidX WorkManager (`work-runtime-ktx`), SQLite (`androidx.sqlite` / platform `SQLiteOpenHelper`), Kotlin Coroutines, and local TDLib AAR + `jniLibs`.
- **AndroidManifest Permissions & Components**:
  - `INTERNET`, `ACCESS_NETWORK_STATE` (TDLib MTProto transport).
  - Media & SAF permissions: `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` (API 33+), `READ_EXTERNAL_STORAGE` (maxSdkVersion 32), `ACTION_OPEN_DOCUMENT_TREE` persistable URI grants for SAF backup folders.
  - Background execution: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS` (API 33+), and `WorkManager` foreground service declaration (`android:foregroundServiceType="dataSync"`).
  - Explicitly omitted: Google Play Services Drive/Photos auth scopes, custom OAuth redirect intents, or external backend network security configs.

### Next Step Gate

> [!WARNING]
> **Action Required Before Phase 0 Execution**: Please review this plan and either **upload/paste your NEXORA TDLib files** (`TdClient`, `TdCloud`, `LocalFileDatabase`, `NexoraTransfers`, `NexoraBackup`, and `libtd` AAR details) or confirm if you want me to write the clean Android `build.gradle.kts`, `libs.versions.toml`, and `AndroidManifest.xml` scaffold first while awaiting your TDLib classes.
