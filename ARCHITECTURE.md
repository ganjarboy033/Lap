# NEXORA CLOUD — Architecture

Built by **DEV BAGJA / KRUZENLAB** (`com.kruzenlab.nexoracloud`), **NEXORA CLOUD** is a single-module native Android Jetpack Compose application (`minSdk 26`, `targetSdk 35`, JDK 17).

---

## 1. High-Level Package Structure

```text
app/src/main/java/com/kruzenlab/nexoracloud/
├── MainActivity.kt                  # FragmentActivity host, BiometricPrompt lock gate, SAF launchers, overlays
├── core/
│   ├── AppLog.kt                    # Structured runtime diagnostic ring buffer
│   ├── BiometricLockHelper.kt       # AndroidX BiometricManager + BiometricPrompt lock guard
│   ├── SecretStore.kt               # Android Keystore AES-256-GCM encrypted preference wrapper
│   └── TelegramAppConfiguration.kt  # Runtime API ID/Hash, DB key, device model, chunking, proxy & JSON portability
├── data/
│   ├── local/
│   │   ├── LocalFileDatabase.kt     # SQLiteOpenHelper (v3) schema, chatId isolation, search, analytics, maintenance
│   │   └── LocalStorageInspector.kt # StatFs + StorageManager (Internal/SD/OTG) & persisted SAF tree inspector
│   ├── cache/
│   │   ├── ThumbnailCacheManager.kt # LRU jpeg thumbnail disk cache under cacheDir/nexora_thumbs
│   │   └── NexoraCacheManager.kt    # Multi-bucket cache inspector/cleaner + SHA-256 integrity scanner
│   └── backup/
│       └── NexoraBackup.kt          # AES-256-GCM + PBKDF2WithHmacSHA256 .nexora backup codec
├── tdlib/
│   ├── TelegramCloudContract.kt     # Pure Kotlin domain models & TdNativeExtensionHook interface
│   ├── TdClient.kt                  # org.drinkless.tdlib.Client lifecycle, auth state machine & keystore DB key
│   ├── TdCloud.kt                   # Chat/topic pagination, document indexing, chunked upload/download
│   └── TelegramAuthViewModel.kt     # Auth screen MVVM state holder
├── transfer/
│   ├── CloudTransferWorker.kt       # CoroutineWorker executing uploads/downloads, throughput & SHA-256 checks
│   ├── NexoraTransferControl.kt     # Concurrency gate, pause/resume/cancel signaling, SAF helpers & diagnostics
│   └── NexoraTransfers.kt           # Batch upload staging (SHA-256 dup check) & WorkManager scheduler
└── ui/
    ├── components/NexoraComponents.kt
    ├── theme/{LavenderThemes.kt, NexoraTheme.kt}
    ├── navigation/NexoraNavigation.kt
    ├── home/{HomeViewModel.kt, HomeScreen.kt}
    ├── drive/{DriveViewModel.kt, DriveScreen.kt}
    ├── gallery/{GalleryViewModel.kt, GalleryScreen.kt}
    ├── viewer/{ViewerViewModel.kt, NexoraViewer.kt}
    ├── transfers/{TransferViewModel.kt, BatchUploadReviewScreen.kt, TransferCenterScreen.kt}
    ├── telegram/{TelegramAuthScreen.kt, TelegramExplorerViewModel.kt, TelegramExplorerScreen.kt}
    ├── tools/{ToolsViewModel.kt, GlobalSearchPanel.kt, StorageAndDuplicatePanels.kt, BackupAndIntegrityPanels.kt, ToolsSuiteScreen.kt}
    └── screens/{LocalStorageManagerCard.kt, SettingsScreen.kt}
```

---

## 2. Multi-Storage Isolation & SQLite Schema (`LocalFileDatabase` v3)

All cloud files, virtual folders, labels, favorites, transfers, and activity entries are scoped by `chat_id` (`0L` = Saved Messages, negative/group/channel IDs = isolated Telegram chats):

| Table | Purpose |
|---|---|
| `storage_sources` | Isolated Telegram storage targets (`chat_id`, title, type, active flag, indexed counters) |
| `virtual_folders` | Hierarchical `/` paths keyed by `(chat_id, path)` |
| `files` | Indexed metadata (`unique_key`, `td_message_id`, `td_file_id`, `sha256`, MIME, category, width/height/duration, chunk info, trash/star/archive flags) |
| `favorites`, `labels`, `file_labels` | Per-chat favorites and color-coded tag relations |
| `transfers` | Persistent queue/history with `bytes_done`, `bytes_total`, `speed_bps`, `started_at_ms`, `chunk_index/total`, `tree_uri`, `error_detail` |
| `activity_log` | Timestamped audit events formatted in `Asia/Jakarta` (`WIB`) |
| `app_settings` | Key/value UI, transfer, cache, security & interface preferences |

State changes emit ticks through `LocalFileDatabase.mutationTick` (`SharedFlow<Long>`), causing reactive refreshes across Home, Drive, Gallery, Transfers, Tools, and Settings ViewModels without polling loops.

---

## 3. Security & Encryption Architecture

1. **Keystore Secrets (`SecretStore`)**: Sensitive Telegram parameters (`telegram_app_api_hash`, `telegram_custom_db_key`, `proxy_password`, `proxy_secret`, auto-generated `tdlib_db_key`) are encrypted at rest via Android Keystore `AES/GCM/NoPadding`.
2. **TDLib Database Encryption**: `TdClient` supplies a 32-byte key (either user-derived via SHA-256/64-hex or Keystore-backed `SecureRandom`) to `TdApi.SetTdlibParameters.databaseEncryptionKey`.
3. **Encrypted `.nexora` Backups (`NexoraBackup`)**: Uses a random 16-byte salt, 120,000-iteration `PBKDF2WithHmacSHA256` key derivation, and `AES-256-GCM` with 12-byte IV. Export payloads explicitly scrub API hashes, proxy passwords, custom DB keys, and session tokens.
4. **App Lock (`BiometricLockHelper`)**: Gates `MainActivity` (`FragmentActivity`) with AndroidX `BiometricPrompt` before rendering the main navigation shell when enabled.

---

## 4. Upload, Chunking & SAF Transfer Pipeline

1. **Mandatory Review (`NexoraUploadStaging`)**: SAF files/folder trees are inspected via `ContentResolver` + `MediaMetadataRetriever` + streaming `SHA-256` before any upload starts. Duplicate hashes inside the target `chat_id` raise explicit warnings.
2. **WorkManager Execution (`CloudTransferWorker`)**: Enforces `SETTING_TRANSFER_CONCURRENCY` (`1..4` active slots via `NexoraTransferControl`), configurable network (`CONNECTED` / `UNMETERED`), charging, battery-not-low constraints, and exponential backoff retries.
3. **Chunking Rules**: Large files exceeding the user-configured chunk size (`50–1900 MiB`, validated against Telegram's `2000 MiB` document cap) store chunk group IDs, part indices, and resume offsets so interrupted uploads can recover cleanly.
4. **SAF Downloads**: Outputs write directly to user-selected SAF `DocumentFile` trees (Internal, SD Card, or USB OTG) and verify computed bytes against indexed `SHA-256` hashes before marking `COMPLETED`.

---

## 5. Verification & Build Constraints

- **Node Container (`preview-server.mjs` + `verify-android-tree.mjs`)**: Verifies structural completeness of all Kotlin/Gradle manifests and serves a status preview on port `3000`.
- **Android APK Build (`:app` + conditional `compileOnly(:tdlib-contract)`)**: `./gradlew assembleDebug` compiles cleanly on JDK 17 + SDK 35 even before `tdlib.aar`/`.jar` or `libtdjni.so` binaries are added (`compileOnly` keeps `:tdlib-contract` out of DEX/APK so `TdClient.isNativeLibraryLinked()` honestly reports unavailable until real TDLib binaries are supplied). GitHub Actions workflow `.github/workflows/build.yml` runs on JDK 17 cleanly without failing when `.so` binaries are absent.
