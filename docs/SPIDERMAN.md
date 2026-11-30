# Spider-Man companion — implementation notes

## Verification status (read this first)

| Layer | Status |
|---|---|
| Movement engine (`android/app/src/main/java/com/pocketpal/character/`, pure Kotlin, no Android imports) | **Compiled and tested** on a JVM: `./android/engine-tests/run.sh` |
| Android integration (renderer, overlay manager, web window, preview view, service/module wiring) | **Written, never compiled with the real Android SDK and never run on a device.** Type-checked only against an old `android.jar`; the only remaining errors were stub API-level gaps. |
| JS/TS (screens, prefs, personality, config) | `tsc` clean, 14 Jest tests pass. UI never rendered. |
| CPU / memory / battery measurements | **Not measured.** No device. The frame budget is designed (below), not benchmarked. |
| APK | **Not built** (no SDK/JDK 17 here; ~0.5 GB disk free). |

### Engine test results (`engine-tests/run.sh`)
- Pendulum period 1.550 s vs theoretical 2π√(L/g) = 1.547 s (0.2 % error).
- 12 seeds × 20 min of autonomous play, every frame checked: no NaN, always inside screen bounds, no single-frame jump > 100 px
  (free-fall from the top reaches ~65 px/frame, which is real gravity, not teleporting), rotation never jumps > 40°/frame, web length equals
  pendulum length, **0 illegal state transitions**.
- All four example sequences from the brief ran (`swing_wall_crawl`, `hang_drop_sit`, `crawl_jump_swing_hang`, `wave_jump_ceiling_sleep`) and every
  required movement state was visited autonomously.
- Frequency presets over 1 simulated hour (counts include sequence time): CALM 14, NORMAL 37, ACTIVE 138, MANUAL 0; reduced motion 0.
- Speech bubble visible ⇒ no autonomous movement. Drag mid-swing grabs cleanly; tap waves; release mid-screen falls and lands; upward fling swings;
  double tap shoots a web.
- All seven reminder kinds reach their pose for Spider-Man **and** for a character with no swing ability (fallback), with no refused transitions.
- Display modes: Hanging ends hanging, Wall Crawler crawls, Web Swing swings, Floating never travels, Sleep sleeps.
- Rotation / resize mid-run keeps invariants; a no-capability character never enters a state it lacks the capability for.

Bugs the tests found and I fixed: swings impossible from the floor (now leap → web at apex), reminders lost when a swing aborted (now fall back and still
notify), hanging near a wall dropped the character (soft bounce), zero-speed hop at an edge attached to the wall, reel-in poking into the top inset.

## Architecture

```
FloatingPetService
 └─ OverlayController (interface)
     ├─ OverlayWindowManager      legacy floating bubble — used by all 8 original characters, behaviour unchanged
     └─ MovementOverlayManager    movement engine — used when CharacterCatalog says the character can move
          ├─ MovementCharacterView   character-sized touchable window (the only touchable window)
          ├─ WebRenderingView        full-screen window flagged NOT_TOUCHABLE, exists only while a web is on screen
          └─ CharacterSimulation     (pure Kotlin)
               ├─ CharacterStateMachine   22 states, legal-transition table, capability gating, 0.18 s pose blend
               ├─ CharacterPhysicsEngine  ballistic + damped pendulum, fixed sub-steps, web reel, soft wall bounce
               ├─ WebAnchorManager        virtual anchors on top edge or open screen space; arc must fit in bounds
               ├─ WebSwingController      shoot → attach → swing → predictive release (can aim at a wall) → retract
               ├─ ScreenBoundaryManager   usable area minus insets/cutouts; surfaces = display edges only
               ├─ CharacterBehaviorEngine weighted sequence templates per mode/surface/capability; reminder choreography
               ├─ CharacterMovementScheduler  when autonomy may start (presets, focus slowdown, paused by bubble)
               └─ Actions                  Hold, Crawl*, JumpTo, ShootAt, ApexWeb, Swing, PullTo, LowerHang, ReelUp, ReleaseWeb…
```

- **Capabilities, not names:** the engine asks `CAN_SWING`, `CAN_HANG`… and never mentions Spider-Man. A new character = a catalog/manifest entry;
  templates become eligible automatically. `CharacterCatalog.kt` (Kotlin) and `src/characters/catalog.ts` mirror each other.
- **No JS dependency:** the service, simulation, gestures, autonomy and `triggerReminder` all run natively. JS is only needed to *start* a reminder
  animation today, because the reminder scheduler does not exist yet (see gaps).
- **Battery:** frames only while moving (Choreographer, 30 fps travelling / 15 posing; 20/10 in battery saver; 12 in reduced motion). At rest a
  125 ms Handler tick (250 ms battery saver, 1 s reduced motion) keeps blinking and the autonomy clock alive; loops stop entirely while the screen is
  off or the overlay is hidden. The web window is removed 0.4 s after the web retracts. Position is saved only when settled.
- **Touch safety:** the character window is as small as the character. The web window is `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE` and also returns
  false from `onTouchEvent`. No screen content is read; "surfaces" are the display's own edges.

## Gestures
Tap → wave (+ occasional hop) and `characterTapped` event · Double tap → shoot web and swing across · Long press → stop badge (quick-action menu
not built) · Drag → manual placement, autonomy suspended 8 s · Release → falls/lands, attaches to a nearby wall/ceiling, or hangs (Hanging mode) · Fling →
upward = swing, otherwise a jump. "Gesture movement" off disables double-tap swing, fling and tap-hop.

## Display modes
Floating · Hanging · Wall Crawler · Web Swing · Free Roaming · Sleep. Modes with a resting stance (hanging, wall, sleep) return to it whenever idle.
Original modes map: `bubble`→Floating, `walking`→Wall Crawler.

## Assets
`app/src/main/assets/characters/spiderman/manifest.json` declares id, name, capabilities, per-animation state/duration/fps/loop, hand and feet
attachment points, collision bounds and defaults. `CharacterManifestLoader` validates it and reports what is real.
**All 22 animations are `procedural`:** drawn by `CharacterRenderer` from the state machine (distinct limb/eye/mouth poses per state, cross-faded).
They are original code art — not sprite sheets and **not production animation assets**. Playback of user-supplied animated WebP / sprite files
(`"source": "file"`) is **not implemented**; the loader only validates paths and lists missing ones (the customization screen shows the count).
`preview.webp` and the `animations/` folder from the brief's layout do not exist.

**IP caution:** the character is a red-and-blue chibi web-slinger drawn in code, with no third-party artwork. "Spider-Man" is a trademark; for public or
commercial release rename it (change `displayName` in the manifest and `src/characters/catalog.ts`) or swap in licensed/original art.

## Files
New (native): `character/{Capability,CharacterStateMachine,ScreenBoundaryManager,WebAnchorManager,CharacterPhysicsEngine,WebSwingController,
CharacterMovementScheduler,Actions,CharacterSimulation,CharacterBehaviorEngine,CharacterCatalog}.kt`, `MovementOverlayManager.kt`, `CharacterRenderer.kt`,
`WebRenderingView.kt`, `CompanionPreviewView.kt`, `CompanionPreviewManager.kt`, `OverlayController.kt`, `ScreenMetrics.kt`, `CharacterManifestLoader.kt`,
`assets/characters/spiderman/manifest.json`, `engine-tests/{SimTest.kt,run.sh}`.
Modified (native): `FloatingPetService.kt` (controller selection, reminder/focus/demo hooks), `OverlayWindowManager.kt` (implements `OverlayController`, otherwise
unchanged), `OverlayPrefs.kt` (new settings), `PocketPalModule.kt` (new methods), `PocketPalPackage.kt` (registers preview view).
New (JS): `src/characters/catalog.ts`, `src/personality/messages.ts`, `src/native/overlayConfig.ts`, `src/components/{CompanionPreview,controls}.tsx`,
`src/screens/{CompanionsScreen,SpiderManScreen}.tsx`, `__tests__/{personality,overlayConfig}.test.ts`.
Modified (JS): `src/store/preferences.ts`, `src/native/PocketPalNative.ts`, `src/screens/HomeScreen.tsx`, `src/navigation/index.tsx`.

## Not done / unresolved
1. **Existing features the brief says to preserve mostly do not exist yet.** This project only had the schema, navigation and the overlay PoC. There is no
   screen-time monitor, water/custom reminder engine, analytics, focus timer or quiet-hours code to integrate with. The reminder hooks
   (`triggerReminderAnimation`, `setReminderBubbleVisible`, `setFocusMode`, `reminderPoseReached` event) are in place and tested in the simulation, but nothing
   calls them until those phases are built.
2. **No speech bubble or quick-action menu.** Reminder poses and the tap/long-press events fire; no native bubble UI shows messages or the Done/Snooze/Dismiss
   actions. Personality messages exist (`src/personality/messages.ts`, tested) but are not displayed by the overlay yet.
3. Sound effects: the toggle is stored; no sounds exist.
4. Sprite/WebP asset playback and the user-asset import flow (see Assets).
5. Walking has no dedicated pose (uses idle while shuffling).
6. Everything marked "never compiled / never run" above: build, overlay on a device, touch pass-through, rotation, lock/unlock, battery/CPU/memory numbers, APK.
   `INTERNET` is in the debug manifest only. API-level notes: `TYPE_APPLICATION_OVERLAY` needs minSdk 26 (set).
7. The preview component sends string commands through the legacy view-manager interop (`UIManager.dispatchViewManagerCommand`); untested under RN 0.88's
   new architecture and may need migrating to a codegen'd Fabric component.
8. Pose art was tuned by reasoning about coordinates, not by looking at it; expect visual tuning (hand/web attachment offsets in the manifest and
   `CharacterSimulation.localToWorld` must stay in sync).
