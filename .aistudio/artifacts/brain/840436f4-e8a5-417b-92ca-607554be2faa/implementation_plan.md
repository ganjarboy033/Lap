# NEXORA CLOUD — Phase 1 (Revised): Foundation, Custom Visual Engine, Fully Customizable Credentials & Local Database

Phase 1 establishes the standalone native Android core for **NEXORA CLOUD (by DEV BAGJA / KRUZENLAB)** using Kotlin, Jetpack Compose, SQLite, and **Telegram TDLib ONLY**, preserving all originally planned architecture while adding **Transparent Glassmorphism**, **Custom Gallery Background Themes**, and **100% User-Customizable Code/API/Hash/Parameter Controls**.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> All confirmed Phase 1 choices remain intact and are expanded with your latest visual and customization requirements:

- **Confirmed Application Identity & Package**: `com.kruzenlab.nexoracloud` across Gradle, Android Manifest, and all Kotlin packages (migrating legacy `dev.gsprasada.nexoracloud` references).
- **Confirmed Visual System + Expanded Theme Engine**: All 10 Lavender Material Expressive themes (`Butterfly`, `Apple`, `Mint`, `Cactus`, `DragonFruit`, `Apricot`, `Forest`, `Lemon`, `Ocean`, `Sunset`) with **Ocean / Butterfly** default, supporting **System**, **Light**, **Dark**, **Night AMOLED (`#000000`)**, **Transparent (Glassmorphism)**, and **Custom Gallery Background Wallpaper** with adjustable surface opacity, blur, and dim overlay.
- **Full Code, API & Hash Customization (Zero Forced Hardcoded Values)**: Every credential and technical code—`API ID`, `API Hash`, `App Title`, `Short Name`, `App URL`, `Device Model`, `System Version`, `App Version`, `Language Code`, `Test DC` toggle, `MTProto / SOCKS5 Proxy` host/port/secret/credentials, `DB Encryption Key` rotation/status, `Chunk Size (MB)`, and `Archive Date Pattern`—is directly editable in-app without locked hardcoded constants. Runtime user entries take top priority over optional `BuildConfig` defaults.
- **Confirmed Workspace Cleanup**: Remove legacy React/Vite web scaffolding and enforce a pure Android + TDLib-only codebase (zero references to Nexora Link, Vercel, Node.js, PostgreSQL, Google Drive, Google Photos, GitHub Storage, OneDrive, WebDAV, S3, or Immich).

> [!WARNING]
> **Build Environment Note**: The active container runtime provides Node.js only and lacks a local JDK 17 or Android SDK installation. Phase 1 deliverables will be authored as complete, syntactically verified Kotlin/Gradle/XML sources ready to build in Android Studio or GitHub Actions once your local `libtd` AAR/JNI binaries are placed in the native library directories.

---

## 1. Overview & Core Concept

- **What It Does**: Delivers a complete native Android shell with 6-tab navigation (`HOME`, `DRIVE`, `GALLERY`, `TRANSFERS`, `TOOLS`, `SETTINGS`), a multi-storage SQLite catalog isolated per Telegram `chatId`, a live **HOME Dashboard** backed strictly by SQLite queries, a full **Custom Theme & Gallery Wallpaper Engine** (including Transparent glass cards), and a **Full Code & Credential Customizer** for Telegram TDLib.
- **Target Audience**: Privacy-first users managing Telegram-backed cloud storage (Saved Messages, private channels, supergroups) who want complete control over both app aesthetics and technical TDLib API/hash/network parameters on their own device.
- **Key Value**: Combines Lavender's Material Expressive polish with transparent/wallpaper personalization, strict per-`chatId` data isolation, honest 0-file empty states, and zero locked or hidden credentials.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **First Launch (0-File Empty State & Custom Onboarding)**:
   - Opens on the **HOME** tab in the default **Ocean** Lavender theme.
   - **Storage Overview** reports `0 files · 0 B` with empty category meters (Images, Videos, Audio, Documents, Archives) and direct Quick Actions to pick files/folders or configure Telegram credentials.
   - **Active Transfers**, **Recent Files**, and **Recent Activities** display helpful empty states—never fake or mock records.
2. **Customizing Theme, Transparency & Gallery Background**:
   - In **SETTINGS → Personalization & Theme Engine**, users can:
     - Select any of the **10 Lavender color palettes**.
     - Choose theme mode: **System**, **Light**, **Dark**, **Night AMOLED (`#000000`)**, or **Transparent**.
     - Tap **Pick Background from Gallery** (via Android Photo Picker / SAF `image/*`) to copy any custom image into app-private theme storage as the full-screen root backdrop behind all 6 tabs and sheets.
     - Fine-tune live sliders: **Surface Transparency / Alpha (`15%–95%`)**, **Frosted Blur Radius (`0–32 dp`, RenderEffect on Android 12+ with translucent fallback on older Android)**, **Backdrop Dim Overlay (`0%–85%`)**, **Wallpaper Fit Mode (`Crop` / `Fit`)**, and **Text Contrast (`Auto` / `Light` / `Dark`)** so content stays crisp on any wallpaper.
     - Remove or reset the custom gallery background at any time with one tap.
3. **Full Custom Configuration of API, Hash & Technical Codes**:
   - In **SETTINGS → TDLib & System Parameters (Custom Config)**, users have unrestricted custom input fields (with `👁️` reveal/hide secret toggles, copy buttons, validation hints, and instant apply/reset):
     - **Telegram App Credentials**: Custom `API ID` (numeric), `API Hash` (32-char hex), `App Title`, `Short Name`, `App URL`—**prioritizing user-entered values over any optional build defaults**, with zero non-editable hardcoded hash locks.
     - **Device & Client Identity Codes**: Custom `Device Model`, `System Version`, `Application Version`, and `System Language Code` passed directly to `TdApi.SetTdlibParameters`.
     - **Network, Server & Proxy Codes**: `Test Server (Test DC)` toggle, `Custom Production/Test DC Reference Notes`, and full **MTProto / SOCKS5 Proxy** config (`Type`, `Host`, `Port`, `Hex Secret`, `Username`, `Password`) applied via `TdApi.AddProxy` / `TdApi.DisableProxy`.
     - **Storage & Security Codes**: Custom `Upload Chunk Size (50–1900 MB)`, `Default Folder Archive Pattern` (`yyyy/MM/dd`, `yyyy/MM`, `yyyy`, `flat`, or custom pattern), `Custom Database Encryption Key Mode` (auto Keystore AES-GCM or user-custom passphrase-derived key verification), plus JSON **Import / Export Custom Parameters** (excluding raw secrets unless explicitly unlocked).
4. **Storage Source Switching & Quick Actions**:
   - Switching between *Saved Messages* (`0L`), registered Telegram channels/supergroups, or *Local Vault* updates active `chatId` in SQLite and immediately scopes all HOME metrics, files, and activities.
   - All 7 Quick Actions (`Upload File`, `Upload Folder`, `Download`, `Browse Drive`, `Open Gallery`, `Switch Storage`, `View Transfers`) execute real SAF pickers, SQLite indexing (SHA-256, MIME, dimensions, duration, `Asia/Jakarta` WIB timestamps), or tab transitions.

### Visual Identity & Theme Architecture

- **Aesthetic Direction**: Lavender Material Expressive geometry (`16.dp`–`24.dp` cards, crisp zero-pill stat boxes, clean tonal elevation) seamlessly extended into **Transparent Frosted Glass** layering (`1.dp` luminous hairline borders + translucent tonal surfaces) when **Transparent** mode or a **Custom Gallery Wallpaper** is active.
- **Color Palette & Mood**: Complete 28-token Material 3 `ColorScheme` definitions for all 10 Lavender palettes, pure `#000000` Night AMOLED overrides, and dynamic alpha-modulated glass tokens computed from the active palette + user transparency slider.
- **Typography & Hierarchy**: Distinct `NEXORA CLOUD` / `DEV BAGJA · KRUZENLAB` header identity, monospace (`FontFamily.Monospace`) for editable API IDs, hashes, SHA-256 digests, and proxy secrets, and tabular numerals (`tnum`) for sizes, counts, and `Asia/Jakarta` timestamps.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Gallery Wallpaper Persistence via Private Storage Copy**
  - *Chosen Approach*: Copy the selected Gallery/SAF image stream into private app storage and store the internal file path + visual parameters (`alpha`, `blurDp`, `dimAlpha`, `scaleMode`, `contrastMode`) in SQLite `app_settings`.
  - *Why*: External Android `content://` URIs frequently lose read permissions after reboots or scoped storage updates; copying to private storage guarantees instant, offline, zero-permission-loss rendering across all 6 tabs.
  - *Alternatives Considered*: Holding persistable URI permissions alone, which breaks if the user moves or clears the original photo in Gallery.

- **Decision 2: Runtime User-First Precedence for API ID, Hash & TDLib Parameters**
  - *Chosen Approach*: Resolve `TdCredentials` and client parameters from **user-customized runtime settings first** (`SecretStore` + `app_settings`), falling back to optional `BuildConfig` values only when runtime fields are unset—removing any fixed hardcoded `apiHash` constant from source.
  - *Why*: Directly satisfies full customization of every code/API/hash without forcing users to recompile the APK when rotating Telegram developer apps, device identifiers, or proxy secrets.
  - *Alternatives Considered*: Prioritizing compile-time `BuildConfig` over runtime input, which prevents in-app API/Hash overrides.

- **Decision 3: Multi-Storage Isolation Keyed by `chatId` in SQLite (`SQLiteOpenHelper`)**
  - *Chosen Approach*: Partition `files`, `virtual_folders`, `favorites`, `labels`, `trash`, `transfers`, and `activity_log` by `chat_id` alongside `storage_sources` and `app_settings` using WAL-enabled `SQLiteOpenHelper`.
  - *Why*: Guarantees zero cross-contamination between Telegram channels, Saved Messages, and Local Vault while keeping real-time SQL aggregations fast and backup-friendly without Room/KSP build overhead.
  - *Alternatives Considered*: Unpartitioned flat file tables or `SharedPreferences`-only storage, which fails isolation and aggregate analytics.

---

## 4. Technical Architecture & Data Strategy

### System, Theme & Configuration Architecture

```
┌──────────────────────────────────────────────────────────────────────┐
│                         MainActivity (Compose)                       │
│   SAF File/Folder Pickers  ·  Gallery Wallpaper Picker  ·  TDLib     │
└──────────────────────────────────┬───────────────────────────────────┘
                                   │
┌──────────────────────────────────▼───────────────────────────────────┐
│              Custom Backdrop & Lavender Theme Compositor             │
│  [Gallery Image + Blur + Dim] ──► [10 Palettes + Night/Transparent]  │
└──────────────────────────────────┬───────────────────────────────────┘
                                   │
┌──────────────────────────────────▼───────────────────────────────────┐
│                  NexoraNavigationShell (6 Main Tabs)                 │
│  ┌────────┐  ┌─────────┐  ┌───────────┐  ┌───────────┐  ┌─────────┐  │
│  │  HOME  │  │  DRIVE  │  │  GALLERY  │  │ TRANSFERS │  │  TOOLS  │  │
│  └────┬───┘  └────┬────┘  └─────┬─────┘  └─────┬─────┘  └────┬────┘  │
│       │           └─────────────┴───────┬──────┴─────────────┘       │
│  ┌────▼──────────────┐          ┌───────▼────────┐   ┌────────────┐  │
│  │   HomeViewModel   │          │ Phase 2+ Hosts │   │  SETTINGS  │  │
│  │   (SQLite Flows)  │          │ (DB-Connected) │   │ (Theme/API)│  │
│  └────────┬──────────┘          └───────┬────────┘   └──────┬─────┘  │
└───────────┼─────────────────────────────┼───────────────────┼────────┘
            │                             │                   │
┌───────────▼─────────────────────────────▼───────────────────▼────────┐
│              LocalFileDatabase (SQLite · Asia/Jakarta)               │
│  storage_sources │ virtual_folders │ files │ favorites │ labels      │
│  trash           │ transfers       │ activity_log      │ app_settings│
└──────────────────────────────────┬───────────────────────────────────┘
                                   │
┌──────────────────────────────────▼───────────────────────────────────┐
│          Customizable TDLib & Encrypted Secrets Core Layer           │
│  SecretStore (Keystore AES-GCM: API Hash, Proxy Secret, DB Key)      │
│       ──► TelegramAppConfiguration (User-Editable) ──► TdClient      │
└──────────────────────────────────────────────────────────────────────┘
```

### Upgraded SQLite Schema (`LocalFileDatabase`)

| Entity | Key Columns & Purpose |
| :--- | :--- |
| `storage_sources` | `chat_id` (PK), `title`, `kind` (`saved_messages`, `channel`, `supergroup`, `local`), `is_active`, `added_at_wib`, `last_synced_at` |
| `virtual_folders` | `id`, `chat_id`, `path` (unique per `chat_id`), `parent_path`, `name`, `created_at_ms`, `created_at_wib` (`Asia/Jakarta`) |
| `files` | `id`, `chat_id`, `td_message_id`, `td_file_id`, `folder_path`, `name`, `mime_type`, `category` (`image`, `video`, `audio`, `document`, `archive`, `other`), `size_bytes`, `sha256`, `width`, `height`, `duration_ms`, `local_path`, `source`, `created_at_ms`, `modified_at_ms`, `imported_at_ms`, `timestamp_wib`, `is_trashed`, `trashed_at_ms` |
| `favorites` | `file_id` (FK -> `files.id`), `chat_id`, `created_at_ms` |
| `labels` & `file_labels` | `labels(id, chat_id, name, color_hex)` + `file_labels(file_id, label_id)` |
| `transfers` | `id`, `chat_id`, `file_name`, `direction` (`UPLOAD`, `DOWNLOAD`), `status` (`QUEUED`, `RUNNING`, `PAUSED`, `COMPLETED`, `FAILED`, `CANCELLED`), `progress`, `bytes_done`, `bytes_total`, `folder_path`, `local_uri`, `work_id`, `message`, `created_at_ms`, `finished_at_ms`, `timestamp_wib` |
| `activity_log` | `id`, `chat_id`, `action`, `target_name`, `detail_json`, `created_at_ms`, `timestamp_wib` (`Asia/Jakarta`) |
| `app_settings` | `key` (PK), `value`, `updated_at_ms` — stores active Lavender theme, `app_style` (`System`/`Light`/`Dark`/`Night`/`Transparent`), transparency alpha, blur dp, backdrop dim, wallpaper local path & fit/contrast modes, active `chat_id`, chunk MB, archive pattern, and custom TDLib non-secret identity codes |

### Interactive Component & State Mapping

- **Theme & Custom Background State (`ThemeSettings` -> `NexoraTheme`)**:
  - Reads/writes theme palette, `AppStyle` (including `Transparent`), `surfaceAlpha` (`0.15f..0.95f`), `backdropBlurDp` (`0f..32f`), `backdropDimAlpha` (`0f..0.85f`), `wallpaperPath`, `wallpaperScale`, and `contrastMode` via SQLite `app_settings`.
  - When `Transparent` or a custom `wallpaperPath` is active, renders the decoded background bitmap beneath the Scaffold with hardware blur (`Modifier.blur` on API 31+) + dim scrim and derives translucent `surface`, `surfaceContainer*`, and hairline outline tokens cleanly from the selected Lavender palette.
- **Full Custom Code & Credential Manager (`TelegramAppConfiguration` + `SecretStore` + `SettingsScreen`)**:
  - Stores sensitive credentials (`api_hash`, `proxy_secret`, `proxy_password`, `tdlib_db_key`, optional custom verification salt/passphrase) inside Android Keystore AES-256-GCM (`SecretStore`).
  - Stores editable public codes (`api_id`, `app_title`, `short_name`, `app_url`, `device_model`, `system_version`, `app_version`, `language_code`, `use_test_dc`, `proxy_type`, `proxy_host`, `proxy_port`, `proxy_user`, `chunk_mb`, `archive_pattern`) in preferences/SQLite with live apply, validation, reset-to-defaults, and TDLib restart triggers.
- **HOME Dashboard (`HomeViewModel` -> `HomeScreen`)**:
  - Queries `LocalFileDatabase` strictly scoped to `activeChatId` for Storage Overview (total count, total bytes, Images/Videos/Audio/Documents/Archives breakdown), Active Transfers summary, Recent Files, Recent Activities (`Asia/Jakarta`), Storage Sources switcher, and all 7 working Quick Actions.
- **Gradle, ProGuard & Manifest Updates**:
  - Keep optional `BuildConfig.TELEGRAM_API_ID` (default `0`) and `BuildConfig.TELEGRAM_API_HASH` (default `""`) hooks cleanly without hardcoding secrets, update ProGuard rules for `org.drinkless.tdlib.**`, and configure `FileProvider` for local file sharing & custom theme operations.
