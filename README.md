# Love Connect

I built Love Connect for me and my partner because most couples apps we tried were annoying in one of three ways. Either they lock basic stuff behind a monthly subscription, store private photos on a random server where you just have to trust them, or drown the screen in loud pink gradients and cluttered menus.

So I built a native Android app in Kotlin and Jetpack Compose meant strictly for two people. Everything runs on free-tier infrastructure ($0/month, no credit card needed for Firebase or Cloudflare), and messages, photos, videos, health logs, and locations get encrypted on the phone before they ever touch the network.

For the full technical breakdown (crypto keys, database rules, feature specs, and the update pipeline), see [docs/SPECIFICATION.md](docs/SPECIFICATION.md).

## What it does

The main screen (Us) tracks how long you have been together, counts down monthsaries and anniversaries (with a setting for how to handle the 29th, 30th, or 31st on shorter months), surfaces upcoming calendar events and Settings-configured birthdays persistently from the day before until the end of the event day, shows your partner's live Active/Offline presence, mood, and real-time phone battery, and lets you send haptic heartbeats or warm squeezes that trigger a live reaction on the other phone. Our Bloom renders a living animated garden (swaying grass, blooming flowers, climbing rose arch, fluttering butterflies, fireflies, and drifting petals) that grows strictly through real couple interactions: chatting (+1), sending picture widgets (+3), taking care of Mochi (+2), and sending heartbeats (+2). Home Screen Picture Widgets are strictly directional so snapping a photo updates only your partner's widget without overwriting yours, while still archiving into the encrypted Shared Vault automatically.

Chat is end-to-end encrypted and sits in a clean rounded layout without a bottom bar crowding the keyboard. Tapping your partner's profile in the header opens a Partner Info popup with live Active/Offline presence, Private Vault access, Pinned Messages (tap to jump straight to the message), and auto-collected Shared Links. Messages split cleanly by calendar day (Today, Yesterday, or the date), render clickable links, support Meta Messenger-style horizontal swipe-to-reply, message editing (`edited` tag), message bumping, pinning, encrypted AAC voice messages with live waveform playback, native Android keyboard GIFs, live typing hearts, per-message Sent, Delivered, and Seen indicators, full timestamps on tap, and customizable 6-slot animated emoji reactions on tap-and-hold (with a `+` picker to react with more emojis or edit your main 6 tray). Ongoing and ended calls also appear right inside Chat as Meta Messenger/Instagram-style live banners and tappable call-log cards with 1-tap Call Back. Scrolling up reveals a quick jump-to-latest arrow button that lights up when a new message arrives, and the Chat icon on the bottom bar shows an unread dot when your partner texts while you are on another tab. Your daily chat streak floats as a draggable flame inside Chat (keeping the header clean) and evolves across milestones with Flame Shields and a 48-hour rekindle window. The built-in Meta-style camera studio offers 13 live GPU and artistic filters (including Heart Bokeh, Retro VHS, Polaroid, 35mm Film, Starburst, and Sketch), countdown timer, tap-to-focus heart reticle, freehand doodle brushes (Marker, Neon, Heart, and Sparkle stamps), multi-sticker and couple badge transforms, styled text modes, real meme GIF search, and keyboard GIF insertion.

There is also a cel-shaded couple puppy companion that floats on top of the app across screens (staying out of the way of your keyboard, camera, calls, and vault, with drag-to-snap and flick-to-tuck). Both of you raise the dog together through 6 growth stages across 6 breed coats and 3 independent wardrobe slots (headwear, neckwear, and eyewear or aura), with 120+ contextual dialogues, a 5-treat snack bar, an interactive belly-rub combo pad, a playable Fetch the Hearts mini-game, a daily Puppy Fortune and Couple Dare deck, and Paw-Mail note delivery in a consistent, compact care window.

Calls use native WebRTC with DTLS-SRTP encryption, TextureView-backed hardware video rendering so the local camera frame stays cleanly clipped inside its rounded border, a Call Ended summary screen with partner avatar and 1-tap Call Back, a draggable in-app floating PiP window so you can browse the rest of the app while staying on call, Android system PiP pop-out, an OLED sleep-call bedside clock, custom ringtones, and Cloudflare Realtime TURN (1 TB/month free) so voice and video calls actually connect over 4G and 5G instead of failing behind mobile NATs.

Atlas combines live location tracking and a Memory Atlas on MapLibre + OpenFreeMap vector tiles (no Google Maps billing card). Both partners appear with their account profile photo pins and live relative freshness labels ("Just now", "5m ago", etc.) directly underneath each pin, touching or focusing the map locks page scrolling so panning stays smooth, an anti-sleep-drift sanity filter blocks phantom indoor cell-tower jumps while asleep, you can toggle between Normal (accurate battery-saver) and Precise Smooth Live (car-style interpolated pin tracking), and there is an honest "Pause for a surprise" timer that resumes sharing automatically. You can search places via OpenStreetMap Photon, tap anywhere on the map to pin memories, filter by status or category, and delete saved or starter pins across both phones.

Private Gallery (Vault) splits media into Shared, My Private, and For Partner spaces encrypted locally with Google Tink (`AES256_GCM_HKDF_1MB`) inside app-private storage with `.nomedia`. Photos and GIFs decrypt straight into RAM and videos stream into Media3 ExoPlayer without writing unencrypted temp files, so nothing leaks into Android Gallery or Google Photos unless you deliberately hit Download. The top card breaks down total storage used across every album plus optional Google Drive family storage backup.

The rest of Space covers a live bi-directionally synced Cycle, Pills, and Intimacy suite (on-device period ring with automatic ovulation suppression while on birth control pills, live-synced 4x7 pill blister pack showing real calendar dates, both-phone lockscreen pill alarms with Mark Taken, Snooze, and Dismiss, a missed-pill quick guide, daily intimacy counter, and Full / Hints / Private partner sharing), a shared calendar that automatically includes both partners' recurring birthdays from Settings, notes and time-locked "Open When" letters, shared tasks, couple rituals (Daily Q with searchable/filterable Past Answers history, customizable Date Wheel synced across both phones, and Redeemable vs Used Love Coupons with exact timestamps), and 7 playable co-op mini-games. Notifications show exact partner updates, partner avatars, and inline chat replies directly from the shade (with an optional discreet lockscreen toggle in Settings), and layouts adapt cleanly to landscape orientation, Android screen/font sizes, and the software keyboard.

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
