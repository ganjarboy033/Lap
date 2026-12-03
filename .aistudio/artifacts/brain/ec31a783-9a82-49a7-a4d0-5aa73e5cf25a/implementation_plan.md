# NEXORA CLOUD — Prebuilt Telegram TDLib (`classes3.jar` + `libtdjni.so`) Integration

Integrate the prebuilt Telegram TDLib Java bindings (`classes3.jar`) and native JNI engine (`libtdjni.so`) from the `ganjarboy033/lib` repository into NEXORA CLOUD so Telegram authentication, chat/channel/forum browsing, and real cloud file transfers run natively inside the Android APK without requiring a 30+ minute C++ NDK build.

### User Review & Critical Decisions

> [!IMPORTANT]
> All core integration choices were confirmed during clarification:
> - **Confirmed Decision 1 (Primary TDLib Binding)**: Bundle `classes3.jar` as the primary TDLib Java binding in the Android application module, automatically bypassing the compile-only stub contract.
> - **Confirmed Decision 2 (ELF Auto-Detection & ABI Placement)**: Auto-detect the binary architecture of `libtdjni.so` (inspected as **ELF64 AArch64 / `arm64-v8a`**, ~18.04 MB) and place it strictly under the matching native ABI directory with synchronized Gradle `abiFilters` to prevent `UnsatisfiedLinkError` on mismatched devices.
> - **Confirmed Decision 3 (Gateway Adaptation)**: Inspect all exact class signatures inside `classes3.jar` (verified to contain pure `org.drinkless.tdlib` Java classes matching modern TDLib 1.8.x APIs) and adapt the Telegram client wrapper and cloud gateway wherever method signatures or initialization behavior differ.

### 1. Overview & Core Concept

- **What It Does**: Replaces the compile-only TDLib stub state with the real compiled Telegram Database Library runtime, bundling pure `org.drinkless.tdlib` bytecode alongside the matching `arm64-v8a` native engine inside the generated Android APK.
- **Target Audience / Persona**: Android users running NEXORA CLOUD on modern 64-bit (`arm64-v8a`) devices who want out-of-the-box Telegram MTProto login, multi-chat storage indexing, and resumable encrypted uploads/downloads without compiling C++ locally.
- **Key Value**: Moves NEXORA CLOUD from "integration required" to a directly runnable native TDLib client while keeping clean error diagnostics when executed on non-`arm64-v8a` architectures (such as `x86_64` emulators or 32-bit `armeabi-v7a` devices).

### 2. User Experience & Visual Design

- **Key User Flows**:
  1. Opening **Telegram Auth** or **Telegram Explorer** on a supported `arm64-v8a` device immediately initializes the live TDLib session (`WaitPhone`, `WaitQr`, `WaitCode`, `WaitPassword`, `Ready`) instead of displaying the native-library-unlinked notice.
  2. Launching the APK on an unsupported ABI (e.g., an `x86_64` desktop emulator without `arm64-v8a` translation) gracefully catches native linkage failure inside the client status check and presents a clear architecture notice without crashing.
  3. All upload, download, channel explorer, forum topic import, and multi-storage workflows continue seamlessly inside the existing **Lavender Cloud** and **Transparent Wallpaper** Jetpack Compose UI.
- **Visual Identity & Theme**: Preserves all existing Material 3 Lavender palettes, Night AMOLED/Transparent Glass surfaces, custom gallery wallpaper overlay, and clean badge hierarchy (`Active Storage`, `Available`, `Read Only`, `No Posting Permission`).
- **Interactive Feedback & Motion**: Existing Compose loading banners, SnackBar/toast messages, live transfer progress metrics, and error cards remain unchanged and reflect real TDLib authentication/network events.

### 3. Key Product Decisions & Trade-Offs

- **Decision 1: Auto-Align Native ABI Filters with Bundled `.so` Binaries**
  - *Chosen Approach*: Inspecting `libtdjni.so` confirmed a single `ELF64 AArch64` (`e_machine = 0xb7`) binary (`arm64-v8a`, ~18 MB). Instead of declaring multi-ABI filters (`armeabi-v7a`, `x86_64`) that lack matching `.so` files, Gradle ABI packaging should align automatically with the ABI directories present in local `jniLibs`.
  - *Why*: Including `armeabi-v7a` or `x86_64` without `.so` binaries causes Android's package installer on certain devices to load a 32-bit process and fail `System.loadLibrary("tdjni")` even on 64-bit hardware.
  - *Alternatives Considered*: Keeping fixed multi-ABI filters was rejected because shipping an APK claiming `x86_64` or `armeabi-v7a` support without native binaries produces runtime `UnsatisfiedLinkError` crashes.
- **Decision 2: Isolate `classes3.jar` Cleanly & Preserve Honest `System.loadLibrary` Verification**
  - *Chosen Approach*: Verified that `classes3.jar` contains **only** `org/drinkless/tdlib/*` classes (~2.28 MB, zero duplicate AndroidX/Kotlin classes), and that its static class initializer swallows `UnsatisfiedLinkError`. Therefore, the client readiness check must still verify explicit `System.loadLibrary("tdjni")` success alongside class presence.
  - *Why*: If the readiness check relied solely on `Class.forName(...)`, unsupported devices would think native TDLib succeeded and crash later when calling JNI native methods.
  - *Alternatives Considered*: Extracting `.class` files as raw source was unnecessary because clean JAR packaging keeps the binary integrity of the compiled Java bindings intact and pairs cleanly with R8/ProGuard keep rules.
- **Decision 3: Smart CI Fallback Without Blocking Binary Builds**
  - *Chosen Approach*: Update build pipeline checks and packaging rules so debug/release builds prefer prebuilt local JAR + `jniLibs` binaries immediately when present, skipping redundant ~30-minute C++ source compilation while keeping existing source build scripts optional.
  - *Why*: Prebuilt binaries cut CI build time from ~40 minutes to ~2 minutes while preserving reproducible verification.

### 4. Technical Architecture & Data Strategy

```
┌──────────────────────────────────────────────────────────────────────┐
│                       NEXORA CLOUD Android App                       │
│     (Jetpack Compose UI · Home · Drive · Gallery · Transfers · Tools)│
└──────────────────────────────────┬───────────────────────────────────┘
                                   │ Calls TelegramCloudGateway
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│                   Telegram Gateway & Auth Layer                      │
│  TdClient (Auth State Machine, Native Probe) + TdCloud (Storage API) │
└───────────────────┬──────────────────────────────┬───────────────────┘
                    │ Compiled against JAR         │ JNI Native Bridge
                    ▼                              ▼
┌────────────────────────────────────┐ ┌───────────────────────────────┐
│   Prebuilt TDLib Java Bindings     │ │    Native TDLib Engine (.so)  │
│  Pure org.drinkless.tdlib.* (2.3MB)│ │ ELF64 arm64-v8a engine (18MB) │
└────────────────────────────────────┘ └───────────────────────────────┘
                                   │
                                   ▼
┌──────────────────────────────────────────────────────────────────────┐
│              Gradle Packaging & R8 ProGuard Preservation             │
│  • Skip compile-only stub automatically when external JAR is present │
│  • Dynamically align ndk.abiFilters to bundled jniLibs ABIs          │
│  • Preserve JNI reflection targets (-keep org.drinkless.tdlib.**)    │
└──────────────────────────────────────────────────────────────────────┘
```

- **State & Linkage Model**:
  - Startup and auth flows probe native library availability safely; when running on `arm64-v8a`, TDLib initializes client parameters (`api_id`, `api_hash`, Keystore-encrypted DB key, file/message/chat databases) directly against `Client.create(...)`.
  - When a signature mismatch or native linkage error occurs, the state machine transitions cleanly into `TdAuthState.NativeUnavailable` or `TdAuthState.Failed` without uncaught crashes.
- **Component & Build Pipeline Strategy**:
  1. Download and verify cryptographic/ELF integrity of `classes3.jar` (renamed descriptively or kept clearly under the local library folder) and `arm64-v8a` `libtdjni.so`.
  2. Audit all `TdApi` constructors/fields used across the auth layer, cloud gateway, chat/topic explorer, and foreground transfer worker against the exact bytecode in `classes3.jar` (resolving any constructor, field, or method signature differences).
  3. Adjust Gradle native packaging, ABI filtering, workspace verification checks, CI workflow caching/detection, and preview/APK build metadata so the generated `app-debug.apk` bundles both the Java bindings and uncompressed/aligned `arm64-v8a` `libtdjni.so` (~38–40 MB total signed APK).
  4. Verify full compilation (`assembleDebug`), Android Lint (`lintDebug`), ProGuard rule coverage, and APK archive inspection confirming both `classes` DEX entries for `org.drinkless.tdlib.*` and `lib/arm64-v8a/libtdjni.so` are present.
