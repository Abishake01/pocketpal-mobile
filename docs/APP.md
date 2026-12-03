# PocketPal app: what is built, how it works, what is not

## Screens
| Tab | What it does |
|---|---|
| **Home** | Live companion (walks the bottom saying hi; tap head = star ring, body = tickle), floating ON/OFF, drink / break / add-reminder buttons, water ring, screen time + "in a row now", next reminder, habits done, daily summary (real numbers only), focus timer, permission cards |
| **Companions** | Live stage, character picker (9 characters + a separate Marvel heroes section: 13 heroes with powers), try every animation and expression, name, display mode, auto-movement frequency, size, transparency, speeds, web settings (Spider-Man), toggles. Changes apply to the floating companion immediately |
| **Reminders** | 8 built-in habit templates (only screen-time and water on by default) + your own reminders: once / every X min / every X hours / daily / weekly / selected days / after X min of phone use, active hours, priority, snooze, sound, vibration, custom message, character action, "send test now" |
| **Insights** | Today's screen time, week chart, longest run, breaks, top apps, water week, completion rate, focus sessions, plain-language comparison vs yesterday. Empty / permission-denied / error states. Only recorded data, never invented |
| **Settings** | Name, personality, theme, quiet hours, water goal + glass size, screen-time threshold (15/30/45/60/custom) + break length, excluded apps, battery saver, reduced motion, permission status + fixes, privacy (clear usage history, reset all data) |
| **Onboarding** | Meet your companion → how it helps → pick one + name → three permissions explained one by one (all skippable, never re-requested) |

## Floating companion (native, Kotlin)
Foreground service + one character-sized overlay window (touches elsewhere pass through) + a separate non-touchable window for web lines + a small bubble window.
Walk cycle in side view, front view for hi / taps / expressions, 9 expressions, tap reactions, drag / flick / double-tap, long-press quick menu
(drink water, take a break, hide 30 min, open PocketPal, stop), speech bubble with Done / Snooze / Dismiss buttons.

## Reminders and usage without the JS runtime
- JS (SQLite) owns your data and pushes a snapshot to native storage. Native then runs **AlarmManager** (inexact, Doze-friendly; no exact-alarm permission), notifications with action buttons,
  boot / time-zone / date-change recovery, missed-reminder handling (fires once if recent), notification cooldown (3 min), priority folding of simultaneous reminders, quiet hours, focus pausing.
- **Screen time** comes from `UsageStatsManager` events (screen on/off + keyguard + app foreground). Screen-off and locked time never count. A gap shorter than the break length does not end a continuous run.
  One adaptive alarm checks only when a threshold could be reached (≤ 10 min apart when idle). No AccessibilityService, no polling loop.
- Native queues events (done / snoozed / skipped / water / missed) that the app imports on next open.

## Permissions
`SYSTEM_ALERT_WINDOW` (draw the companion), `FOREGROUND_SERVICE` + `_SPECIAL_USE` (keep it alive), `POST_NOTIFICATIONS` (reminders), `PACKAGE_USAGE_STATS` (Usage access, special setting),
`RECEIVE_BOOT_COMPLETED` (restore reminders), `VIBRATE`. **No internet permission in release builds** (the debug manifest has it for Metro). No exact-alarm, no accessibility, no storage, no location.
Android 13+ blocks overlay/usage permissions for apps installed from an APK ("restricted setting"): App info → ⋮ → *Allow restricted settings*. The app explains this where it asks.

## App icon
`npm run icon -- cat` (default). Others: `panda`, `spiderman`, `bunny`, `dragon`, `penguin`. Previews: `branding/icons/<name>/preview.png`. Rebuild afterwards.

## Build
EAS: `npx eas-cli build -p android --profile preview`. Local (needs JDK 17 + Android SDK + NDK 27.1.12297006): `cd android && ./gradlew assembleRelease` (arm64 only; see `reactNativeArchitectures`).
APK: `android/app/build/outputs/apk/release/app-release.apk`. If Gradle cannot download its distribution (Java redirect problem), download it with curl and point `distributionUrl` at the file.

## Tests
- `npm test`: 25 Jest tests (migrations on real SQLite, reminder CRUD/validation/snapshot, water, history import with duplicate protection, completion stats, focus, usage history, privacy reset, time helpers, personality).
- `./android/wellbeing-tests/run.sh`: reminder schedule (daily / weekly / weekdays / intervals / active hours / quiet hours / DST / time-zone change / no duplicates / priority folding) and usage analysis
  (breaks, locked time excluded, midnight split, excluded apps, fallback without screen events, continuous across app switches).
- Character engine: `../pocketpal-companion/engine-tests/run.sh`.

## Not built / known limits (read before relying on it)
- **Never run on a device by me.** Everything native compiles, and logic is unit-tested, but overlay, alarms, notifications, usage numbers and the bubble have not been exercised on a phone. Expect first-run fixes.
- Hide-in-fullscreen / games / video / sensitive-app rules are **not implemented** (they need foreground-app polling). "Excluded apps" only removes apps from screen-time numbers.
- No sound effects (toggle exists in the engine, no audio files).
- Reminders may arrive a few minutes late in Doze or on aggressive battery managers; force-stop and some OEM task killers stop everything until the app is opened again.
- Android keeps ~a week of usage events, so history before access was granted is unknown. Numbers can differ slightly from Digital Wellbeing.
- Character art is drawn in code (placeholder quality), not hand-animated sprites. "Spider-Man" is a trademark; rename or replace the art before any public release.
- Cloud sync is not implemented (the data layer is local-first and sync-ready).
