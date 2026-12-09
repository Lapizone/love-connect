# Love Connect

I built Love Connect for me and my partner because most couples apps we tried were annoying in one of three ways. Either they lock basic stuff behind a monthly subscription, store private photos on a random server where you just have to trust them, or drown the screen in loud pink gradients and cluttered menus.

So I built a native Android app in Kotlin and Jetpack Compose meant strictly for two people. Everything runs on free-tier infrastructure ($0/month, no credit card needed for Firebase or Cloudflare), and messages, photos, videos, health logs, and locations get encrypted on the phone before they ever touch the network.

For the full technical breakdown (crypto keys, database rules, feature specs, and the update pipeline), see [docs/SPECIFICATION.md](docs/SPECIFICATION.md).

## What it does

The main screen (Us) tracks how long you have been together, counts down monthsaries and anniversaries (with a setting for how to handle the 29th, 30th, or 31st on shorter months), shows your partner's current mood and real-time phone battery, and lets you send haptic heartbeats or warm squeezes that trigger a live reaction on the other phone. There is also a Home Screen Picture Widget so either of you can snap a filtered photo straight onto the other person's launcher.

Chat is end-to-end encrypted and sits in a clean rounded layout without a bottom bar crowding the keyboard. Messages split cleanly by calendar day (Today, Yesterday, or the date), tapping any bubble reveals its full date and time, and tapping and holding brings up animated emoji reactions. Scrolling up reveals a quick jump-to-latest arrow button that lights up when a new message arrives, and the Chat icon on the bottom bar shows an unread dot when your partner texts while you are on another tab. The header also tracks your daily chat streak with an animated flame that grows and evolves across milestones (from a kindling spark to a glowing heartflame, hollow violet, celestial blue, and crowned aurora) backed by Flame Shields and a 48-hour rekindle window. You can drop photos or videos with an optional view-once mode, shoot pictures through a built-in filtered camera with text and stickers, search real meme and reaction GIFs inside the GIF tray, or insert GIFs straight from Gboard, Samsung Keyboard, or SwiftKey.

There is also a shared couple puppy companion that floats on top of the app across screens (staying out of the way of your keyboard, camera, calls, and vault, with drag-to-snap and flick-to-tuck). Both of you raise the dog together: it grows every day through 6 visual stages, unlocks accessories and tricks, reacts to whatever screen you are on or actions you take with playful dialogues, and gives you a co-parent bonus when both of you feed or pet it on the same day.

Calls use native WebRTC with DTLS-SRTP encryption, picture-in-picture video, an OLED sleep-call bedside clock, custom ringtones, and Cloudflare Realtime TURN (1 TB/month free) so voice and video calls actually connect over 4G and 5G instead of failing behind mobile NATs.

Atlas combines live location tracking and a Memory Atlas on MapLibre + OpenFreeMap vector tiles (no Google Maps billing card). Both partners appear with their profile photo pins, location updates adapt to movement to save battery, and there is an honest "Pause for a surprise" timer that resumes sharing automatically. You can search places via OpenStreetMap Photon or tap anywhere on the map to pin memories.

Private Gallery (Vault) splits media into Shared, My Private, and For Partner spaces encrypted locally with Google Tink (`AES256_GCM_HKDF_1MB`) inside app-private storage with `.nomedia`. Photos and GIFs decrypt straight into RAM and videos stream into Media3 ExoPlayer without writing unencrypted temp files, so nothing leaks into Android Gallery or Google Photos unless you deliberately hit Download. The top card breaks down total storage used across every album plus optional Google Drive family storage backup.

The rest of Space covers a Cycle, Pills, and Intimacy suite (on-device period and ovulation ring, live-synced 4x7 pill blister pack with optional priority alarms, daily intimacy counter, and Full / Hints / Private partner sharing), a shared calendar, notes and time-locked "Open When" letters, shared tasks, couple rituals, and 7 playable co-op mini-games.

In Theme Studio and Settings you can pick any accent color and per-surface wallpaper (synced to both phones while an OKLCH compiler keeps text readable), switch between 4 procedural SoundPool sound packs (`Soft chimes`, `Warm kalimba`, `Music box`, `Playful pop`) or `Silent` with automatic Media/Notification routing, toggle global screen tap sparkles and the floating companion dog, choose your own call ringtone and notification tone, toggle button haptics, and switch between 12-hour AM/PM (default) and 24-hour time.

## Modules

| Path | Responsibility |
| :--- | :--- |
| `:app` | Compose screens, navigation, Hilt DI, Glance home widgets, camera editor, and the in-app updater |
| `:core:common` | Pure Kotlin logic: monthsary math, cycle prediction, pairing codes, GPS pause policy, time formatting, chat streaks, couple pet growth/dialogue, and vault storage math |
| `:core:designsystem` | Manrope and Geist Mono typography, spacing/radius tokens, OKLCH WCAG theme compiler, rolling odometer counters, wheel pickers, and 85 bundled Phosphor Regular icons |
| `:core:crypto` | Tink X25519 key agreement, HKDF-SHA256 subkeys, AES-256-GCM envelopes, Safety Seal, and `TinkStreamingAeadDataSource` for ExoPlayer |
| `:core:database` | Room + SQLCipher encrypted offline database (Android Keystore hardware-wrapped passphrase) and DataStore preferences |
| `:core:network` | Firebase sync, GitHub Releases update client, Google Drive vault store, WebRTC calls, OSM Photon search, Open-Meteo weather, meme GIF search, procedural SFX, haptics, and location service |
| `cloudflare-worker/` | Stateless Cloudflare Worker for FCM HTTP v1 push wakeups and Realtime TURN credentials |
| `scripts/` | `publish_github_release.ps1` (one-command GitHub Release updater) and `publish_update.ps1` (optional RTDB manifest publisher) |

## Building it yourself

You will need JDK 17 and the Android SDK (API 36/37). Private config files (`app/google-services.json`, `local.properties`, keystores, and service account JSONs) are gitignored on purpose.

1. Create `local.properties` in the root folder:
   ```properties
   sdk.dir=C\:\\path\\to\\Android\\Sdk
   loveconnect.githubUpdatesRepo=YOUR_GITHUB_USER/love-connect
   # Optional: your Cloudflare Worker URL for push wakeups and 4G/5G TURN calls
   loveconnect.pushRelayUrl=https://your-worker.workers.dev
   # Optional: free KLIPY or GIPHY key if you want expanded GIF search beyond the built-in keyless meme feeds
   # loveconnect.klipyApiKey=
   # loveconnect.giphyApiKey=
   ```
2. Run the unit tests across all 4 core modules:
   ```powershell
   .\gradlew.bat :core:common:test :core:designsystem:testDebugUnitTest :core:crypto:testDebugUnitTest :core:network:testDebugUnitTest
   ```
3. Build a slim `arm64-v8a` APK for real phones:
   ```powershell
   .\gradlew.bat :app:assembleDebug -PphoneAbiOnly=true
   ```
4. Install over USB debugging without wiping local data:
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

## Wiring up the $0 cloud backend

The app opens in local encrypted mode right away. To sync live between two phones for free:

1. Create a free Firebase Spark project (no billing card), add Android package `com.loveconnect.app` (and `com.loveconnect.app.debug`) with your keystore SHA-1, enable Google Sign-In, Firestore, Realtime Database, and Firebase AI Logic, drop `google-services.json` into `app/google-services.json`, and deploy the included rules:
   ```powershell
   npx -y firebase-tools@latest deploy --only firestore:rules,firestore:indexes,database
   ```
2. If you want encrypted photo and video backups on your existing Google Drive storage, enable `drive.googleapis.com` in the same Google Cloud project, add the `drive.file` and `drive.appdata` scopes, and list both partners' emails as OAuth Test Users.
3. For background push wakeups and 4G/5G TURN calls, copy your project ID and RTDB URL into a local `cloudflare-worker/wrangler.jsonc`, upload your Firebase service account credentials with `npx wrangler secret put`, and deploy with `npx wrangler deploy`.

## Automatic updates through GitHub Releases

Both phones check `https://api.github.com/repos/<owner>/<repo>/releases/latest` automatically when the app opens, every 12 hours in the background via WorkManager, and anytime you tap Check for updates in Settings.

Whenever a release goes up with `LoveConnect-Phone-arm64.apk` and `update-manifest.json`, the app checks if `versionCode` is newer than the installed build, streams the APK over HTTPS, verifies the SHA-256 hash byte by byte, and hands it off to Android's native installer through `FileProvider`. Once both phones flip Android's one-time "Allow from this source" toggle, every future update is a single tap and preserves all chats and vault media.

To push a new update from your PC after bumping `versionCode` and `versionName` in `app/build.gradle.kts`:

```powershell
.\scripts\publish_release.bat -Notes "Short summary of what changed"
```

If you prefer cloud builds on git tags (`v*`), `.github/workflows/release-apk.yml` handles tests, APK assembly, `update-manifest.json` generation, and release publishing automatically once you add your base64 signing keystore (`LOVE_CONNECT_DEBUG_KEYSTORE_B64`) and optional `google-services.json` (`LOVE_CONNECT_GOOGLE_SERVICES_B64`) under GitHub Repository Secrets.
