# Love Connect: Product and Engineering Specification

- **App Name and Package ID:** Love Connect (`com.loveconnect.app`, debug builds use `com.loveconnect.app.debug`)
- **Platform:** Native Android only (`minSdk 26` / Android 8.0+, `compileSdk 37`, `targetSdk 36` / Android 16)
- **Core Stack:** Kotlin 2.5.0, Jetpack Compose, Room + SQLCipher, Google Tink (E2EE), WebRTC + Cloudflare Realtime TURN, MapLibre Native + OpenFreeMap + OSM Photon, Firebase Spark ($0), Cloudflare Workers Free ($0), Google Drive API, and GitHub Releases auto-updates ($0)
- **Audience:** Built specifically for two paired partners who want a private, daily-driver companion app without subscriptions, ad SDKs, or cloud gallery leaks.

---

## 1. Core design goals

I started this project with four strict constraints that shaped every technical decision:

1. **Native Kotlin and Jetpack Compose only.** Since the app only targets Android, going fully native avoids wrapper headaches for Android 14 to 16 location foreground services, Android Keystore StrongBox wrapping, Media3 ExoPlayer in-memory encrypted video streaming, CameraX filters, `VibrationEffect` haptic waveforms, `Modifier.contentReceiver` keyboard GIF insertion, and Jetpack Glance widgets.
2. **Actually $0/month with no credit card walls.** Many "free Firebase" tutorials hit a billing wall because Firebase Cloud Storage, Cloud Functions, and Google Maps SDK require a card. Splitting responsibilities across Firebase Spark (Auth, Firestore, RTDB, FCM, Gemini free tier), Cloudflare Workers Free (push relay + 1 TB/month Realtime TURN), Google Drive API (your existing Drive storage), OpenFreeMap/OSM Photon, and GitHub Releases keeps monthly running cost at zero for two active users.
3. **End-to-end encrypted before leaving the phone.** Messages, chat media, vault photos and videos, cycle and pill logs, intimacy counts, live coordinates, and private notes are encrypted locally first. Firebase, Cloudflare, and Google Drive only see ciphertext.
4. **Clean, tactile UI instead of generic templates.** No loud background gradients, no fake glowing cards, and no technical security jargon cluttering the interface. Typography is locked to Manrope + Geist Mono (for counters, timers, and codes), iconography uses 84 bundled Phosphor Regular vector drawables, touch targets stay at or above 48 dp, and an OKLCH contrast compiler guarantees WCAG 2.2 AA legibility regardless of the custom color or wallpaper a couple picks.

---

## 2. Zero-cost ($0) live-service architecture

### 2.1 System flow

```mermaid
flowchart TD
    subgraph Devices["Android Devices (Partner A and Partner B)"]
        UI["Jetpack Compose UI + OKLCH Theme Compiler"]
        Room["Room + SQLCipher Local DB"]
        Crypto["Google Tink E2EE + Android Keystore"]
        Loc["Adaptive Location FGS + Live Battery Receiver"]
        Vault["App-Private Encrypted Vault + RAM ExoPlayer"]
        Maps["MapLibre Native + OpenFreeMap + OSM Photon"]
        Updater["GitHub Releases SHA-256 Auto-Updater"]
    end

    subgraph FreeCloud["Free Cloud Services ($0/mo)"]
        Auth["Firebase Auth (Google Sign-In)"]
        FS["Cloud Firestore (Spark)"]
        RTDB["Firebase Realtime DB (Spark)"]
        FCM["Firebase Cloud Messaging"]
        Worker["Cloudflare Worker (Push Relay + Free TURN)"]
        AI["Firebase AI Logic (Gemini Free Tier + Offline Fallback)"]
        GDrive["Google Drive API (drive.file + appDataFolder)"]
        GH["GitHub Releases (APK + update-manifest.json)"]
    end

    UI --> Room
    UI --> Crypto
    Crypto --> FS
    Crypto --> RTDB
    Crypto --> Vault
    Vault --> GDrive
    Loc --> RTDB
    Maps --> UI
    UI --> AI
    Updater --> GH
    Devices -->|"Firebase JWT"| Worker
    Worker -->|"FCM HTTP v1 Ciphertext Push"| FCM
    FCM --> Devices
    Devices --> Auth
```

### 2.2 Service breakdown and why each free tier works for 2 users

| Role | Service | Free quota | Card needed? | Notes |
| :--- | :--- | :--- | :--- | :--- |
| Login and identity | Firebase Auth (Spark) | 50,000 MAU | No | Credential Manager Google Sign-In and JWT verification for Firestore, RTDB, and Worker. |
| Structured encrypted records | Cloud Firestore (Spark) | 1 GiB storage, 50k reads/day, 20k writes/day | No | Offline persistence for messages, calendar plans, health logs, notes, tasks, places, and vault metadata. |
| High-frequency live state | Firebase Realtime Database (Spark) | 1 GB stored, 100 concurrent connections, 10 GB/mo | No | Handles live GPS, presence, pokes, WebRTC signaling, co-op games, and chunked small media transfers without burning daily Firestore write quotas. |
| Encrypted media storage | Google Drive API (`drive.file` + `appDataFolder`) | Uses your existing Google Drive space (e.g. 5 TB family plan) | No | Stores client-side Tink-encrypted `.lcvault` blobs invisible to Google Photos and Android Gallery. |
| Push wakeups and WebRTC TURN | Cloudflare Workers Free + Realtime TURN | 100k Worker requests/day + 1 TB/month TURN | No | Replaces Firebase Cloud Functions (Blaze) for FCM HTTP v1 pushes and relays WebRTC voice/video calls over 4G/5G NATs. |
| Maps and place search | MapLibre Native + OpenFreeMap + OSM Photon | Unlimited vector tiles, keyless geocoding | No | 60 FPS vector maps with custom circular partner avatar pins, tap-to-pin reverse geocoding, and live POI autocomplete. |
| Meme GIFs and stickers | Keyless meme/GIF feeds + Noto WebP (+ optional KLIPY/GIPHY) | Free keyless feeds out of the box | No | Live SFW reaction GIFs, cat GIFs, couple memes, animated love/funny clips, meme template search, Noto stickers, plus optional KLIPY/GIPHY key support via `local.properties`. |
| Daily love notes | Firebase AI Logic (Gemini free tier) + offline literary bank | Free tier on Spark | No | Non-sensitive context only (tone, time of day, countdown). Never sends chats, health logs, or locations. |
| Automatic in-app updates | GitHub Releases (`releases/latest`) + `update-manifest.json` | Unlimited public release assets | No | Checked on launch and every 12 hours. Strict HTTPS + mandatory SHA-256 verification before in-place upgrade via `FileProvider`. |

---

## 3. Cryptography, pairing, and private vault isolation

### 3.1 Pairing and key exchange

```mermaid
sequenceDiagram
    participant A as Partner A
    participant FS as Firestore (Signaling)
    participant B as Partner B

    Note over A: Signs in with Google and generates X25519 keypair in Android Keystore
    A->>FS: Create /pairing_codes/{8-char-code} (pubKeyA, coupleSalt)
    Note over A: Shows QR code and 8-char Crockford Base32 manual code
    B->>A: Scans QR with CameraX + ML Kit or enters code manually
    B->>FS: Uploads pubKeyB and claims pairing
    Note over A,B: Both derive Master Couple Secret via X25519 + HKDF-SHA256
    Note over A,B: Displays matching 6-word Safety Seal to verify out of band
    A->>FS: Locks /couples/{coupleId} permanently to [uidA, uidB]
```

### 3.2 Key hierarchy

- **Identity keypair:** `X25519` stored with Android Keystore wrapping (StrongBox when available, TEE fallback). Key material is excluded from Android Auto Backup (`android:allowBackup="false"`).
- **HKDF-SHA256 domain subkeys:** Separate derived keys isolate chat envelopes, shared vault DEK wrapping, health/intimacy records, and live location payloads.
- **Local database encryption:** Room + SQLCipher (`version = 2` with `MIGRATION_1_2`) using a 32-byte random passphrase wrapped by an Android Keystore AES-256-GCM key with package-bound AAD.

### 3.3 Private gallery (Vault) isolation

To guarantee vault photos, GIFs, and videos never appear in Android Gallery or Google Photos unless exported on purpose:

1. **Internal storage only:** Encrypted blobs live strictly under `context.filesDir/vault_blobs/` with `.nomedia` markers, never in shared external storage or `MediaStore`.
2. **Seekable streaming encryption:** Files use Google Tink `StreamingAead` (`AES256_GCM_HKDF_1MB`), allowing random-access video scrubbing while authenticating every chunk.
3. **Zero plaintext temp files during viewing:** Photos and keyboard GIFs decrypt directly to RAM byte arrays for Compose/Coil 3. Videos stream straight from disk ciphertext into Media3 ExoPlayer via `TinkStreamingAeadDataSource`.
4. **Screen and biometric lock:** `FLAG_SECURE` prevents screenshots and blanks Android Recents previews inside the Vault and view-once lightbox. Biometric lock re-engages automatically on `ON_STOP`.
5. **Storage usage visibility:** The Vault displays total storage used across all items, item counts by type (photos, videos, GIFs), a segmented breakdown across `Shared`, `My private`, and `For partner`, local on-phone cache size, and Google Drive backup progress.
6. **Explicit export only:** Tapping Download to gallery decrypts a single chosen file into `Pictures/LoveConnect` and confirms the export clearly.

---

## 4. Implemented feature specifications

### 4.1 Us dashboard (Home)
- Compact couple header with live-synced partner avatars and live partner mood directly beneath their name.
- Live monthsary, anniversary, and total days-together counter (`MonthsaryCalculator` handles 29th/30th/31st month-end policies: `Last day` or `1st of next`, plus leap years).
- Partner telemetry card showing encrypted live location status, Open-Meteo weather, distance, movement state, and real-time battery percentage (driven by `ACTION_BATTERY_CHANGED`, `POWER_CONNECTED`, and `POWER_DISCONNECTED` broadcast receivers plus periodic heartbeat).
- Quick 4-tile spring-animated dock (`Voice`, `Video`, `Widget`, `Rituals`), tactile Heartbeat and Warm Squeeze poke pads with full-screen incoming reaction overlays, live Picture Widget preview card, Shared "Our Bloom" companion plant, and a top-center floating toast overlay.

### 4.2 Messaging, meme GIFs, keyboard GIFs, and reactions
- Seamless full-screen rounded chat layout (hides bottom nav bar on Chat so the rounded composer sits flush above the keyboard/navigation bar).
- **Tap-and-hold animated reactions:** Pressing and holding any bubble compresses it slightly, triggers a heavy haptic pop and sound effect, lifts the bubble with an accent border, and bounces in 6 emoji reactions sequentially with spring physics.
- **Real meme and reaction GIF tray:** Built-in search bar (`Search meme GIFs`) plus live tabs (`Reaction GIFs`, `Cat GIFs`, `Couple memes`, `Love & hugs`, `Funny`, and `Stickers`) backed by `MemeGifSearchClient` (SFW-filtered keyless feeds with optional KLIPY/GIPHY key support).
- **Android keyboard GIF support:** Uses Compose Foundation `BasicTextField(TextFieldState)` with `Modifier.contentReceiver` so GIFs, stickers, and images tapped in Gboard, Samsung Keyboard, or SwiftKey are read via `ParcelFileDescriptor`, encrypted without flattening animation frames, synced to the partner, and rendered inline as animated GIFs in RAM.
- **In-app filtered camera and photo editor:** 7 live `ColorMatrix` filters (`Natural`, `Warm film`, `Rosy glow`, `Golden`, `Dreamy`, `B&W film`, `Moonlit`), draggable styled text overlay (`Aa` + 5 colors), and draggable stickers. Can deliver simultaneously to Chat, Home Picture Widget, Both, or Private Gallery.
- **View-once media:** Protected by `FLAG_SECURE` and permanently shredded locally and from RTDB `media_blobs` once viewed.

### 4.3 Voice and video calls
- Native WebRTC P2P calls (`DTLS-SRTP`) with RTDB signaling and Cloudflare Realtime TURN credentials for 4G/5G connectivity.
- Continuous looping custom call ringtone (using the ringtone picked in Settings), gentle outgoing ringback cadence, instant dual-sided hangup synchronization, Android Picture-in-Picture for video calls, and an OLED-black Sleep Call bedside clock mode.

### 4.4 Atlas (Live location and Memory Atlas)
- 3-tier adaptive location foreground service (`Ambient`, `On the Move`, `Live Watch` on-demand precision) plus honest **Pause for a surprise** with configurable auto-resume timer (`GpsAutoResumeWorker`).
- Circular partner avatar teardrop pins rendered on MapLibre `SymbolLayer`.
- Free OpenStreetMap Photon live place autocomplete (`OpenPlaceSearchClient`), tap-anywhere pin drop with reverse geocoding, labeled POI pins, visited-date wheel picker, and Couple Passport stats.

### 4.5 Cycle, pills, and daily intimacy suite
- 36-day scrollable date strip, animated 360-degree radial cycle dial (`Menstrual`, `Follicular`, `Ovulatory`, `Luteal`), on-device rolling 6-cycle trimmed mean predictor (`CyclePredictionEngine`), 1-tap period logging, and real start-date wheel picker.
- Live-synced 4x7 birth-control pill blister pack with weekday alignment headers, break-week visual separation, missed-pill check, and optional **Priority Pill Alarm** (`AlarmManager.setAlarmClock` + `USAGE_ALARM` + Android 14+ full-screen intent guard + Snooze/Dismiss).
- Daily intimacy counter with spring-animated counter pop, protection method chips, fertile window overlay, 14-day activity strip, and `Full | Hints | Private` sharing segmented control.

### 4.6 Shared calendar, notes, tasks, rituals, and co-op games
- Shared Calendar with cycle and fertile overlays, wheel date/time pickers, monthsary milestones, and offline-safe deletion tombstones.
- Notes and Tasks with fridge notes, partner cheat sheet, time-locked "Open When" letters, shared task assignments, and offline-safe deletion tombstones.
- Couple Rituals hub and 7 playable Compose Canvas co-op mini-games and puzzles.

### 4.7 Audio, haptics, time format, and Theme Studio
- **Custom Theme Studio:** Arbitrary color picker with OKLCH WCAG 2.2 AA contrast enforcement, 5 curated presets, per-surface wallpapers with blur and scrim controls, and bi-directional encrypted wallpaper sync.
- **Custom sounds and haptics:** `LoveSoundEffects` synthesizes 4 distinct multi-harmonic sound packs (`Soft chimes`, `Warm kalimba`, `Music box`, `Playful pop`) plus `Silent`, routed on `USAGE_MEDIA` while respecting the phone's Silent/Vibrate ringer mode and suppressing Android's generic OS tap click so custom packs stay clean. Changing the Notification Sound creates a dedicated Android 8+ notification channel so the chosen tone applies immediately.
- **Switchable 12-hour / 24-hour clock:** Defaults to 12-hour AM/PM (`7:30 PM`, `9:00 PM`) across chat, calendar, pill reminders, quiet hours, bedside call clock, widgets, and wheel time pickers, with an instant 12h / 24h toggle in Settings.

---

## 5. Realtime Database and Firestore security rules

Both `firestore.rules` and `database.rules.json` use default-deny security:

- **Firestore:** `/users_private/{uid}` is strictly private to `request.auth.uid == uid`. All `/couples/{coupleId}/**` documents verify strict 2-member couple membership, enforce field size limits, validate enums on create and update, and store sensitive payloads as opaque ciphertext envelopes.
- **Realtime Database (`database.rules.json`):**
  - `/app_releases`: read-only for signed-in users (`".write": false`), optional fallback for update manifests.
  - `/couple_members/{coupleId}/{uid}`: read-only membership index enrolled via the push relay worker.
  - `/live/{coupleId}/presence/{uid}`: online status, last seen, typing state.
  - `/live/{coupleId}/location/{uid}`: encrypted GPS + live battery telemetry.
  - `/live/{coupleId}/pokes/{pokeId}`: encrypted poke payloads.
  - `/live/{coupleId}/games/{sessionId}`: live co-op game state.
  - `/live/{coupleId}/calls/{callId}`: WebRTC signaling with immutable caller/SDP rules and strict status state-machine validation.
  - `/live/{coupleId}/media_blobs/{itemId}`: chunked E2EE direct binary relay for avatars, wallpapers, chat photos, keyboard GIFs, and widget snaps.

---

## 6. Automated GitHub Releases update pipeline

Love Connect ships with a zero-cost, self-hosted update flow built around public GitHub Releases:

1. **Client check (`AppUpdateClient` + `AppUpdateManager` + `AppUpdateCheckWorker`):**
   - Queries `https://api.github.com/repos/<owner>/<repo>/releases/latest` automatically on app launch, every 12 hours in WorkManager, and manually in Settings.
   - Prefers the release's `update-manifest.json` asset (strictly verified on `github.com` / `githubusercontent.com` over HTTPS with a 64 KB cap and UTF-8 BOM stripping), with a fallback parser for direct APK assets using GitHub's native `digest: sha256:...` field.
   - Only surfaces updates where `versionCode > BuildConfig.VERSION_CODE`.
2. **Download and cryptographic verification:**
   - Streams the APK to `cacheDir/updates/*.tmp` with `.followSslRedirects(false)` and a 250 MB cap, calculates SHA-256 incrementally, and deletes the temp file immediately on any mismatch.
   - Re-verifies canonical directory containment and SHA-256 off the Main thread right before opening Android's native PackageInstaller via scoped `FileProvider`.
3. **Publishing updates:**
   - **Local 1-command publish:** Bump `versionCode` and `versionName` in `app/build.gradle.kts`, then run `.\scripts\publish_github_release.ps1 -Notes "Your release notes"`. The script runs all 4 unit test suites, builds the slim `arm64-v8a` APK signed with your registered keystore, computes the SHA-256 and byte size, writes BOM-free `update-manifest.json`, and uploads both assets to GitHub Releases.
   - **Automated tag CI (`.github/workflows/release-apk.yml`):** Pushing any `v*` tag triggers GitHub Actions to restore your signing keystore and optional config from encrypted Repository Secrets, run all tests, build the signed APK, generate `update-manifest.json` via `jq`, and publish the release automatically.

---

## 7. Multi-module layout

```text
Love Connect/
├── app/                                 # Compose UI, Hilt DI, Navigation, Glance widgets, Auto-Updater
│   └── src/main/kotlin/com/loveconnect/app/feature/
│       ├── atlas/                       # MapLibre live GPS + OSM Photon Memory Atlas
│       ├── calendar/                    # Shared calendar, milestones, wheel pickers
│       ├── call/                        # Native WebRTC voice/video overlay + sleep call clock
│       ├── camera/                      # In-app 7-filter CameraX + text & sticker editor
│       ├── chat/                        # Rounded E2EE chat, hold reactions, meme & keyboard GIFs
│       ├── games/                       # 7 co-op mini-games and puzzles
│       ├── health/                      # Radial cycle dial, 4x7 pill blister pack, priority alarm, intimacy log
│       ├── home/                        # Us pulse dashboard, mood, pokes, widget preview, Our Bloom
│       ├── notes_tasks/                 # Shared notes, time-locked letters, tasks
│       ├── onboarding/                  # Google Sign-In, QR & manual pairing, Safety Seal
│       ├── overlays/                    # Splash reveal, incoming poke waves, confetti, top toast, update modal
│       ├── rituals/                     # Couple rituals hub
│       ├── settings/                    # Readiness, Drive sync, audio/haptics, time format, app updates
│       ├── space/                       # Space hub navigation
│       ├── theme_studio/                # OKLCH custom color + synced per-surface wallpaper studio
│       └── vault/                       # Private gallery, storage usage dashboard, RAM ExoPlayer
├── core/
│   ├── common/                          # Pure Kotlin engines and unit tests
│   ├── designsystem/                    # Tokens, OKLCH compiler, spring components, wheel pickers, 84 Phosphor icons
│   ├── crypto/                          # Tink X25519, HKDF, AES-GCM, StreamingAeadDataSource
│   ├── database/                        # Room + SQLCipher v2 + DataStore prefs
│   └── network/                         # Firebase sync, GitHub updater, Meme GIFs, Drive, WebRTC, OSM Photon, SFX, Haptics
├── cloudflare-worker/                   # Stateless FCM push relay and Cloudflare Realtime TURN broker
├── scripts/                             # publish_github_release.ps1 and publish_update.ps1
└── .github/workflows/                   # android-ci.yml and release-apk.yml
```
