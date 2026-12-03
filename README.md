# NEXORA CLOUD

**NEXORA CLOUD** by **DEV BAGJA / KRUZENLAB** (`com.kruzenlab.nexoracloud`) is a native Android personal & multi-chat Telegram cloud workspace built with **Kotlin**, **Jetpack Compose (Material 3)**, **SQLite**, **WorkManager**, **Storage Access Framework (SAF)**, and **Telegram TDLib (`org.drinkless.tdlib`)**.

## Core Capabilities

- **Pure Telegram TDLib Integration (No External Server)**
  - Clean TDLib contract layer (`TdClient.kt`, `TdCloud.kt`, `TelegramCloudContract.kt`, `TelegramAuthViewModel.kt`) for API ID/Hash auth, phone/SMS/Telegram code/2FA password/QR states, SOCKS5 & MTProto proxies, Test DC mode, and graceful unlinked fallback (`TdAuthState.NativeUnavailable`) when `libtdjni.so` / `tdlib.aar` is absent.
  - Paginated **Telegram Chat & Channel Explorer** (no 300-chat cap) spanning All Chats, Private Chats, Basic Groups, Supergroups, Channels, Saved Messages, Forum Groups, and Archived Chats with posting-permission enforcement.
  - **Forum Topic Explorer** for listing topics, IDs, icons, browsing topic messages, and importing topics as virtual folders.
  - **Multi-Storage Isolation**: Add, switch, or remove isolated Telegram `chatId` storage sources without deleting remote Telegram messages.

- **Cloud Drive, Smart Gallery & Media Viewer**
  - **Cloud Drive**: Categories (`All Files`, `Recent`, `Favorites`, `Starred`, `Archived`, `Labels`, `Images`, `Videos`, `Audio`, `Documents`, `Archives`, `Other`, `Trash`), nested virtual folders, rename, move, cross-source copy, soft delete/restore, multi-select batch actions, sort, and custom color labels.
  - **Smart Gallery & Timeline**: Category tabs (`All Media`, `Photos`, `Videos`, `Audio`, `Documents`, `Other Files`), configurable Grid (`Compact` 4-col / `Standard` 3-col / `Comfortable` 2-col) & List views, LRU thumbnail disk cache (`ThumbnailCacheManager`), and automatic **Year → Month → Day → Hour** grouping in `Asia/Jakarta` (`WIB`) or configured timezone.
  - **Media & File Viewer (`NexoraViewer.kt`)**: Pinch/double-tap image zoom, video/audio playback via `VideoView` / `MediaPlayer`, sibling filmstrip, SAF export, OS share/open, and full metadata inspector (size, MIME, dimensions, duration, SHA-256, source chat, virtual folder).

- **SAF Upload/Download Engine & Transfer Center**
  - Single-file, multi-file, and SAF folder tree uploads routed through a mandatory **Batch Upload Review Screen** showing thumbnails, MIME/extension, SHA-256 duplicate warnings, destination source/folder, chunk estimates (`50–1900 MiB`), and per-item checkboxes.
  - SAF downloads to Internal Storage, SD Card, or USB OTG with streaming **SHA-256 integrity verification** on completion.
  - Live **Transfer Center** with WorkManager concurrency gates (`1x–4x`), exponential backoff auto-retry, pause/resume/cancel/retry controls, and real-byte throughput, elapsed time, and ETA metrics.

- **Tools Suite & Security**
  - **Global Indexed Search**: Filter local SQLite across filename, extension, MIME, size, date presets/custom range, source, folder, favorites, labels, and SHA-256 duplicates.
  - **Storage Analyzer**: Live SQLite breakdown across file categories, source comparison, and largest indexed files.
  - **Duplicate Manager**: SHA-256 duplicate grouping with local index removal or explicit-confirmation TDLib deletion (never auto-deletes).
  - **Encrypted `.nexora` Backups (`NexoraBackup.kt`)**: `AES-256-GCM` + `PBKDF2-HMAC-SHA256` encrypted export/import covering sources, folders, files, favorites, labels, and non-secret settings (explicitly excluding TDLib auth/API secrets).
  - **Integrity Checker & Cache Manager**: Local-vs-indexed SHA-256 scanner and disk cache cleanup (`nexora_thumbs`, `nexora_preview`, `nexora_staging`, `td_chunks`).
  - **Settings & Local Storage Manager**: 6 structured domains (`Telegram`, `Storage`, `Transfers`, `Security`, `Interface`, `Maintenance`), `BiometricPrompt` lock, physical Internal / SD Card / USB OTG capacity viewer (`LocalStorageInspector`), and 10 Lavender Material 3 palettes with Transparent Glass & custom gallery wallpaper theming.

## Build & Setup Prerequisites

- **JDK**: Java 17 (`temurin-17` recommended)
- **Android SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`
- **Gradle**: Wrapper included (`gradle-9.3.1`, AGP `8.7.3`, Kotlin `2.0.21`)

1. **TDLib Bindings & Native Engine (`app/libs/classes3.jar` + `app/src/main/jniLibs/arm64-v8a/libtdjni.so`)**: Prebuilt `org.drinkless.tdlib.*` Java bindings and the compiled `arm64-v8a` native `libtdjni.so` engine are bundled directly in the repository, alongside official C++/NDK build scripts under `third_party/tdlib/`. Gradle links them automatically in priority order:
   1. Generated `third_party/tdlib/example/android/tdlib/{java,libs}`,
   2. Bundled `app/libs/classes3.jar` (`app/libs/*.aar` / `*.jar`) + `app/src/main/jniLibs/arm64-v8a/libtdjni.so`,
   3. Conditional `compileOnly(:tdlib-contract)` signature module (only used if external JAR/source bindings are removed).
2. *(Optional)* Pass build defaults or leave blank to enter everything at runtime inside **Settings -> Telegram**:
   ```bash
   ./gradlew assembleDebug
   ```
3. CI builds run via [`.github/workflows/build.yml`](./.github/workflows/build.yml) on JDK 17 (using the bundled prebuilt TDLib binaries directly when present, or compiling `third_party/tdlib` on demand).

## Documentation

- [Architecture Guide](./ARCHITECTURE.md)
- [Honest Feature Status Report](./FEATURE_STATUS.md)
- [License (GPL-3.0)](./LICENSE.md)
