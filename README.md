# PocketPal

Android-first animated companion that floats over other apps and nudges you toward healthier phone habits.
React Native CLI (TypeScript) + Kotlin native modules. Offline-only: no backend, no API keys, no account.

## Status

| Phase | Scope | State |
|---|---|---|
| 1 | Project setup, design system, navigation, SQLite schema + migrations | **Done, verified** (tsc clean; 6 migration tests against real SQLite) |
| 2 | Native floating overlay PoC (service, window, drag, snap, lock-hide, stop, permissions) | **Written, NOT yet compiled or run** — see below |
| Spider-Man upgrade | Capability-based movement engine (swing/hang/crawl/jump), web rendering, behaviours, gestures, customization UI | Engine **tested on JVM**; Android integration **uncompiled/unrun** — see [docs/SPIDERMAN.md](docs/SPIDERMAN.md) |
| 3–8 | Usage monitor, reminders, analytics, focus, quiet hours, release | Not started |

### What has not been verified
No Android SDK / JDK 17 / device was available when this was written, so **no Kotlin has been compiled and
the overlay has never run on a device**. Treat Phase 2 as unvalidated source until the checklist below passes.

## Tests
```bash
npm test                          # Jest: migrations, personality, config (14 tests)
npx tsc --noEmit                  # type-check
./android/engine-tests/run.sh     # headless character-engine simulation (needs: brew install kotlin)
```

## Build prerequisites
- JDK 17 (Gradle/AGP for RN 0.88 does not support JDK 26)
- Android SDK: platform 36/37, build-tools 37.0.0, NDK 27.1.12297006 (≈ 8–10 GB total)
- Node ≥ 22.11

```bash
npm install
npm test                 # unit tests
npx tsc --noEmit         # type-check
npm start                # Metro
npm run android          # debug build to a connected device
cd android && ./gradlew assembleDebug   # APK: android/app/build/outputs/apk/debug/
```

## Phase 2 real-device validation checklist
1. Install debug APK; open app; toggle **Floating companion** → system settings opens; grant "Display over other apps"; return, toggle again.
2. Companion appears over the home screen and another app (browser). Touches elsewhere on screen still work.
3. Drag anywhere; release near edge → snaps; kill and relaunch app → position restored.
4. Single tap → happy hop. Long press → red × badge for 4 s; tapping it stops the companion. Notification **Stop** also works.
5. Lock/unlock → hidden while locked, back after unlock. Rotate → stays on-screen, inside insets/cutout.
6. Swipe PocketPal from recents → companion persists. Revoke overlay permission while running → service stops without crash.
7. Android 13+: notification prompt appears once; deny, toggle again → not re-prompted.

## Architecture (as built)
- **Source of truth for reminders (Phase 5 design):** SQLite is canonical on the JS side. Native services must not need JS, so JS
  pushes a denormalised schedule snapshot to native (`scheduleReminders`), which Kotlin persists and uses for
  AlarmManager/WorkManager and boot restore. Overlay settings already follow this pattern (`OverlayPrefs`).
- **Overlay:** `FloatingPetService` (foreground, `specialUse`) → `OverlayWindowManager` (one character-sized
  `TYPE_APPLICATION_OVERLAY` window; `NOT_FOCUSABLE | NOT_TOUCH_MODAL`, never full-screen) → `CharacterView` +
  `CharacterAnimationController` (frame-capped, stopped when screen off).
- **Position** is stored as fractions of the free area, clamped to system bars + cutout, so rotation and other screens work.
- **JS ↔ native:** `NativeModules.PocketPal` (promises) and `NativeEventBridge` (events, dropped when JS is not running).
- **Permissions:** only `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE(+_SPECIAL_USE)`, `POST_NOTIFICATIONS`, `PACKAGE_USAGE_STATS`.
  `INTERNET` exists only in the debug manifest (Metro). minSdk is 26 (`TYPE_APPLICATION_OVERLAY`).

## Known limitations
- Overlay cannot survive force-stop, and some OEM battery managers kill foreground services; users may need to exempt PocketPal from battery optimisation.
- Android hides overlays on some protected system screens (permission dialogs, etc.); this is by design and not bypassed.
- Phase 2 art is procedural placeholder drawing; display modes beyond "bubble" are stored but not yet rendered.
- `specialUse` foreground services require a Play Console declaration at publish time.
