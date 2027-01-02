# AI Agent Guidelines & Architecture for Juggluco

## Design & UX Vision
- **Modern, Polished Consumer Experience:** Juggluco's Compose UI prioritizes a clean, modern, and delightful UX using Material 3 principles. The app should feel like a premier modern Android application, explicitly avoiding stereotypical, dated "clinical" or "medical" aesthetics.
- **No Forced Medical/Clinical Colors:** Do not restrict color choices to clinical stereotypes or force medical color rules. Strive for harmonious, contemporary Material 3 color palettes with clear visual hierarchy, balanced contrast, and accessible typography.
- **First-Class Dark Theme Support:**
  - Never use hardcoded light/white backgrounds or fixed vibrant colors that look glaring or out of place in dark mode.
  - Pair status and category indicators using dynamic container/content color tokens (e.g., `container` and `onContainer`/`primary`).
  - Dark mode surfaces should use dark, tinted tonal elevations rather than harsh stark fills.
- **Logbook & Graph Aesthetics:**
  - Log events (Bolus, Basal, Carbs, Blood Glucose checks, Notes) use centralized, dark-mode adaptive theme tokens in `tk.glucodata.ui.theme.LogbookColors` (`MaterialTheme.logbookColors`).
  - Graph curves, markers, and axis elements must respect dynamic theme tokens and avoid visual clutter or overlapping labels.
  - Type hues (bolus azure, carbs tangerine, basal violet, finger-prick teal) must stay clear of the glucose range hues (sage, amber, coral) so an event marker never reads as a reading's status.

## Logbook Entry
- **One editor:** `ui/components/LogEntryEditor.kt` is a full-screen editor in its own window (so it also opens above the logbook sheet). It handles new entries, edits and deletes; list rows and graph markers open it on tap instead of carrying edit/delete icons.
- **Built around real usage:** carbs + bolus sit side by side and save together at one timestamp; basal and finger-pricks are one tap away. When basal is usually taken around the current time, the usual dose is offered as a one-tap chip.
- **No fixed presets:** quick values and note suggestions come from the user's own history (computed on `Dispatchers.Default`). Never add hardcoded amounts.
- **Wear: pick a label, then dial it.** The home screen offers two labels (`WearQuickLogRow`), "More" lists every label with its last entry (`WearQuickLogScreen`), and both open the dial (`WearQuickLogDialScreen`, route `log/{label index}`). Anything that can be logged goes through the native label index, so custom labels need no special case.
- **The two labels are the user's choice** (`WearQuickLogFavorites.kt`, watch settings → Quick log): the ones used most in the last 90 days (default), or two favorites in the user's order. The choice stays on the watch and is not synced. A favorite is a label position plus its short name: a renamed label stays one, a name that moved is followed, and one seen deleted is marked `missing`, so a new label in its place doesn't inherit the slot. A missing favorite falls back to the most used label in its slot only. The rules are pure functions, tested in `src/testWear`.
- **The dial is grabbed, not spun** (`WearQuickLogDial`): the knob stays under the finger, a tap on the ring brings it there, quick movements land on round amounts and slow ones go step by step; the crown and a vertical drag inside the ring go one step at a time. No plus/minus buttons. A swipe across the ring still closes the screen, so only touches along it are consumed.
- **Scale and step come from the user's entries** (`dialSpec`): the smallest scale that covers the usual amounts, widened once the end is reached. It starts at the last logged amount, a finger-prick at the current reading.

## Logbook Labels
- **Full name + short name:** native keeps a label's name in a `char[12]` of the mmapped `settings.dat`, read by the classic view, Garmin, Nightscout and every mirroring Juggluco. That field stays and holds the **short name** (≤ 11 bytes of *modified* UTF-8, an emoji takes 6). The full name, of any length (`LabelNames.MAX_NAME_LENGTH`, 64, never noticeable), lives in `ui/data/LabelNames.kt` next to the short name it was saved with and only applies while native still holds that short name, so a rename made elsewhere shows up instead of being covered.
- **Nobody has to think about the short one:** the editor derives it from the name (`LabelNames.deriveShort`: the name if it fits, else its first word, else cut with a dot) until the user types their own. `saveLabel` cuts anything too long to fit, so a label can always be saved — never bring back a byte-limit error on the name.
- **Which name where:** the full name everywhere there is room (logbook rows via `LogRecord.title()`, the editor tiles, settings, reminders, LibreView/Nightscout mappings), the short one where space is tight (totals, filter chips, the watch dial) via `LabelConfig.displayName(type)` / `shortDisplayName(type)`. Never hardcode "Bolus"/"Basal"/"Carbs" next to an entry; the type strings are only the fallback while no label is set.
- **Sync:** the full names travel to a mirroring watch inside `DisplaySync`'s `labels` message; other native mirrors see the short names.
- **Defaults:** `LabelDefaults` renames, once, every label that still carries one of native's old default names in any language ("Ins schnell", "radeln", "Fast Insuli") to Carbs / Hypo treatment / Bolus insulin / Basal insulin / Exercise / Ketones / Finger prick, each with a short name. Positions keep their meaning, so existing entries stay what they were; the walk position becomes Ketones only while nothing was logged under it. It only runs where `label_defaults_language` matches the device language, so untranslated languages keep native's own localized names.

---

## Glucose Graph
- **One window, drawn as is:** `GraphViewportState.startTimeMillis..endTimeMillis` is exactly what the canvas shows. The room ahead of now (`headroom`) is part of it; never add padding while drawing, or the curve jumps whenever the window leaves the live edge. Presets count history only (`showHistory`/`historyOf`).
- **Zooming keeps now in view:** a pinch or double tap that starts live in the right part of the chart stays pinned to the live edge, anywhere else it zooms around the fingers. The graph decides the range and the selector follows, never the other way round.
- **Gestures** live in `detectGraphGestures`: pan, fling, pinch, tap, double tap, hold to scrub. Mostly vertical drags belong to the scrolling page.
- **One curve per sensor:** `GraphRenderData.streamCurves`. An older sensor is muted only where a newer one was measuring too.
- **Readings come from the sensor streams:** `GlucoseRepository.loadRecentReadings` rereads the last hours of the active sensors. Never append `Natives.lastglucose()` to the history: it has no sensor index and may be calibrated, which cut and dimmed the whole curve.
- **The grid is counted from local midnight**, and entries are clustered independently of the window's edges, so nothing regroups while panning.
- **Wear draws a thinned curve** (`WearSeries.thinned`): the lowest and the highest reading of each time bucket, so every peak and low stays while noise below a pixel goes. Inspecting by tap or crown still uses every reading. `panOffset` is read only while drawing, never in composition.
- **Wear's header says what is on screen:** the current reading with its age, the span scrolled back to, or the inspected reading. There is no "now" button or label: swiping forward, tapping the selected range again or reopening the graph leads back.

---

## Insulin Onboard (IOB)
- **Off by default, and that is a decision:** the toggle lives in Settings → Glucose & alerts → Insulin on board (`SettingsDestination.INSULIN_ONBOARD`, `ui/screens/settings/InsulinOnboardSettingsScreen.kt`). Nothing is calculated or shown until someone turns it on.
- **The types come first:** native refuses `setIOB(true)` while every label still holds `Insulin::Not` (`javasettings.cpp` `hasRapidInsulin()`), so the screen offers the per-label picker *and* spells the refusal out under the switch. Never add a switch somewhere that can only snap back silently.
- **Two stores, one bridge:** Compose keeps the bolus label in `NativeLabels`, the calculation reads native `insulintypes[]`. `NativeInsulinOnboard.ensureInsulinType()` closes the gap — picking a bolus label or mapping a label as rapid acting insulin in LibreView gives it Aspart unless it already holds a type. A type the user chose is never overwritten.
- **Wrapper, not `Natives`:** go through `ui/data/NativeInsulinOnboard.kt`. `setInsulinType`/`getInsulinType` are phone-only exports and `getIOBvalue` is the one read that Wear OS has too, so every call answers with the safe value instead of throwing.
- **Shown where the reading is:** `CurrentGlucoseHeroCard` and `WearGlucoseHero` carry the value next to the delta, as plain text in the bolus hue (never a pill, never a glucose range hue). The repository publishes it (`insulinOnboard`) and refreshes it every 30 s plus after every logbook change, since it only moves by decaying otherwise.
- **Device-local on/off:** the flag lives in each device's own `settings.dat` and is not synced; only the insulin types travel to a watch (`datbackup.cpp`), which is why the watch offers the switch and not the picker.

---

## Messages to the User
- **No toasts on the phone.** Pick by what the message is about:
  - *Result of an action:* `Applic.showMessage(...)`, from Java or Kotlin and from any thread. Give it an action (undo, try again) where there is one.
  - *Wrong input:* at the field, `isError` + `supportingText` in Compose, `Applic.showFieldError(field, text)` in the classic screens. A dialog with wrong input stays open.
  - *Progress and instructions:* text in the screen or dialog. *Needs a decision:* a dialog.
  - *Happened in the background:* the affected screen shows the state for as long as it lasts (`BluetoothProblem` on the Sensors screen). If the user has to act, `Applic.showProblem(...)` also posts a silent notification while the app is in the background.
  - *Nothing useful to say* ("cancelled", a switch that visibly moved): no message.
- **Messages take up room, they never float:** `MessageBar` (`ui/components/`) sits in the layout between the content and the buttons below it. Every window of its own needs one (`SettingsDetailScaffold` and `FullScreenDialog` have it). The classic screens and the scanner cannot make room, so `ClassicMessageHost` (`mobile/`) finds a place without anything to tap or draws the content smaller. Never add a `SnackbarHost`.
- **One queue for the process** (`messages/MessageQueue`): only time in front of the user counts as shown, so a message survives a rebuilt activity. What nobody saw within two minutes is dropped instead of replayed.
- **The watch still uses toasts:** `tk.glucodata.MessageDisplay` exists per flavour (`mobile/`, `wear/`, symlinked into `small/`).
- **Always translated, never raw:** no hardcoded English, no exception text, never what was typed into a password field. Details belong in the log.

---

## Technical Stack & Architecture
- **UI Framework:** Jetpack Compose with Material 3 (`androidx.compose.material3`).
- **Target Modules:** Android Mobile & Wear OS. Code shared across platforms resides primarily in `Common/src/main/java/tk/glucodata/ui/`.
- **State & Performance:**
  - Viewport state is decoupled between interactive gesture drawing and settled calculation windows (`rememberSettledWindow`).
  - Heavy metric recalculations (TIR, GMI, averages, log filtering) must run off the main thread on `Dispatchers.Default` to prevent frame drops or recomposition churn during panning/zooming.
- **Theme Tokens:**
  - Palette definitions: `Common/src/main/java/tk/glucodata/ui/theme/Color.kt`
  - CompositionLocals and theme wrapper: `Common/src/main/java/tk/glucodata/ui/theme/Theme.kt` (`LocalClinicalColors`, `LocalLogbookColors`, `MaterialTheme.logbookColors`).

---

## Alerts
- **Engine, not native levels:** glucose alerts are user-defined `AlertRule`s in `Common/src/main/java/tk/glucodata/alerts/`. `AlertEngine` evaluates every reading (hooked in `SuperGattCallback.dowithglucose`) and signal loss (`GlucoseAlarms.handlealarm`) on both phone and watch; the native alarm codes only still drive the value-available chime.
- **One episode, one repeat interval:** a rule's episode outlasts dips across the threshold and "recovering" readings; it only ends once the condition stayed cleared for `AlertRuntime.EPISODE_END_MS`. `holds` (condition met) drives the episode, `matches` (and not recovering) decides whether it may ring. Never end an episode on a single reading, or a hovering value rings again minutes later.
- **Covered alerts:** a ring also counts for every milder rule of the same direction that is met (`AlertEngine.coveredBy`), on the device that rang and on the one that mirrors it. Never mark a more severe rule as fired.
- **Playback:** `AlertPlayer` owns sound, vibration, notification and the full-screen alert (`AlertActivity` on the phone, `WearAlertActivity` on the watch). Stop alerts through `AlertPlayer.dismiss()/snooze()`, which also sync; `Notify.stopAllAlarms()` is the entry point for legacy user actions.
- **Phone ↔ watch sync:** `AlertSync` sends ring/stop/snooze events and the phone's alert list over the `/alerts` Wear message path. Received events are applied without being re-sent. Device-local settings (on/off, sound here, mirror alerts, use phone's alerts) are never overwritten by a sync.

---

## Home Screen Widgets
- **Drawn, not inflated:** the widgets in `Common/src/mobile/java/tk/glucodata/widgets/` (Minimal, Compact, Trend graph, Dial, Time in range) are painted by `WidgetRenderer` onto a bitmap per launcher size and shown through `layout/home_widget.xml`. The configuration screen (`WidgetConfigActivity`, also the in-app gallery under Display settings) previews with the same renderer, so preview and home screen always match.
- **Colors come from the app theme:** `WidgetPalette` uses `jugglucoColorScheme()` (custom accent / Material You / fallback) and the `ClinicalColors` range hues, picking light or dark by what is behind the content (system mode, custom color luminance, or the wallpaper for transparent widgets).
- **Per-widget settings** live in `WidgetConfigStore` (JSON per app widget id). Add new options to `WidgetConfig` with a default so stored widgets keep working.
- **Updates** go through `WidgetUpdater.requestUpdateAll()` (hooked in `GlucoseWidget.update()/oldvalue()`), which reads one `WidgetSnapshot` off the main thread for all widgets. The old `GlucoseWidget` stays registered as "Classic" so placed instances keep working.

---

## Glucose Notification & Status Bar Icons
- **Drawn with the widget renderer:** the phone's glucose notification (`Common/src/mobile/java/tk/glucodata/notifications/`) is painted by `NotificationRenderer` from `WidgetRenderer.Frame`'s building blocks, so value, arrow and graph match the widgets. Collapsed: value, arrow, Δ change over the reading time, optional mini graph. Expanded: the same row plus graph and time-in-range bar. Colors come from `WidgetPalette.forNotification` (system light/dark), and the notification is redrawn when the system theme flips.
- **Status bar icons:** `StatusIconRenderer` draws alpha-only icons (value, arrow, value + arrow, change) centred on the digits' real outline. The glucose notification carries one; up to two extra silent notifications (`statusBarIcons` channel, local only) carry more. Alerts reuse the value icon via `Notify.setIcon`.
- **Bridge:** `Notify.java` (main) reaches the phone code through `tk.glucodata.GlucoseNotifications`, which has a no-op stub in `wear/` (symlinked into `small/`). The legacy `RemoteGlucose` layout remains only for native alarms with a stop button and as the fallback.
- **Live Update (Android 16):** with `liveUpdate` on and `canPostPromotedNotifications()` true, `LiveUpdate` swaps the drawn content for a system template (promotion forbids custom views and colorizing): title/text, `ProgressStyle` as a range gauge, chip icon + `setShortCriticalText`, and the `android.requestPromotedOngoing` extra (the setter is public only from API 36.1). `Notify.fornotify` updates a Live Update in place instead of cancelling first, so the chip does not blink. Otherwise it falls back to the drawn notification.
- **Settings** live in `NotificationConfigStore` (one JSON object) and are edited in `NotificationSettingsActivity`, opened from Settings → Notifications. Saving redraws through `NotificationRefresher`. Whether the notification shows at all stays the native `showalways` flag. Add new options to `NotificationConfig` with a default.

---

## Glucose Meters (secondary feature)
- **Off by default:** reading a Bluetooth finger-prick meter is a rarity next to a CGM sensor, so the whole feature stays switched off until someone asks for it. The flag is `MeterSettings.isEnabled/setEnabled` (SharedPreferences `meters_prefs`), defaulting to *on* only when a meter is already stored, so nobody loses a setup that used to work. `Applic.initbluetooth` only calls `BluetoothGlucoseMeter.startDevices()` when it is on, and Settings → Connectivity shows one row that both toggles it and opens the screen.
- **Split like the notifications:** the state lives in the shared source set, the Bluetooth does not. `ui/meters/MeterModels.kt` and `ui/meters/MeterBle.kt` (interface + `UnsupportedMeterBle`) are in `main`; `tk.glucodata.MeterBleSupport` is the phone implementation in `mobile/` and delegates to the no-op in `wear/` (symlinked into `small/`). The screen and `GlucoseRepository` only ever talk to the interface, which is why `MetersSettingsScreen` compiles for the watch too.
- **Inventory stays native:** there is no `Meter` model class. Name, address, active flag, last reading and the blood-after cutoff all come from the `Natives.GlucoseMeter*` calls into `settings.dat`. **A meter's `index` is its position, not an id** — removing one shifts the ones behind it, and `getActiveGlucoseMeters()` purges AiDEX X entries, so the list is always reread after a change rather than patched.
- **Discovery** goes through `MeterScanner.DeviceFoundListener` (new, alongside the old RecyclerView adapter path) and decides per device whether the address or just the name identifies it, exactly as `MeterScanner.shouldUseDeviceAddress` does for the legacy list. `MeterBleSupport` holds the scanned `BluetoothDevice`s until the user picks one.
- **Blood label** is the app-wide `bloodLabelIndex`, so the editor reuses `repository.setBloodLabelIndex` and refuses to save without one: readings are dropped by `GlucoseMeterSave` when no label is set. Saving a cutoff calls `GlucoseMeterSetLastTime`, which also switches the meter on and resets its record position — that is wanted, a meter nobody talks to collects nothing.

---

## Leaving the Watch App
- **The swipe on the home screen leaves, and the activity stays:** every way out ends in `moveTaskToBack`, never in `finish()`, so coming back is immediate.
- **Up to Android 15 the app handles it:** `SwipeToLeave` wraps everything and is active on the home screen only, the nav host handles the other screens. Don't count on the system there: a watch on Android 14 never sent the gesture although the activity had opted in.
- **From Android 16 the system draws it**, the same limit the nav host uses. `bool/system_back_swipe` (`values-v36`) opts in the watch's `MainActivity` only, and `MainActivity`'s back callback is enabled only while `backrun` holds something, because any enabled callback replaces the system's animation.
- **Android 16 takes sub screen swipes from the app too**, so anything on the watch that is dragged sideways needs `Modifier.systemGestureExclusion` next to its `pointerInput` (graph, dial).

---

## Stale Readings
- **One rule, told the time:** a reading is current while there is one and it is younger than `Notify.glucosetimeout`; past that the last value stays, greyed and struck through (`StaleReading.isStale(timestamp, now)`), without arrow or change. Every surface goes by it: the Compose hero cards, the widgets, the notification.
- **Compose derives, it never remembers the verdict:** `rememberReadingAge(timestamp)` (`ui/components/StaleReadingState.kt`) returns the minutes and the verdict off a clock that is itself keyed on the timestamp, and wakes itself at the next minute and at the aging-out deadline. Nothing may cache "is stale" in a `produceState`/`remember`: a key change restarts the producer but keeps its old value, so a verdict set once latched for the rest of the composition - a value that had aged out stayed struck through right next to a "just now" that did keep up. The clock is also what the "x min ago" line reads, so age and strike-through can never disagree.
- **The drawn surfaces are computed, not cached:** the widget, the notification, the complications and the legacy float re-read `Natives.lastglucose()` on every event, so a new reading clears them by itself. Keep it that way - no cached strike-through state, no cached bitmap that outlives the reading it drew.

## Screen Layout & Headers
- **Shared layout module:** `Common/src/main/java/tk/glucodata/ui/screens/ScreenLayout.kt` owns the spacing scale (`Gutter` / `CardPadding` 16.dp, `SectionSpacing`, `TopPadding`, `BottomPadding` 96.dp) plus `ScreenContent { }` (standard scrolling tab body) and `SectionTitle(...)`. Use these instead of ad-hoc dp values.
- **One title per screen:** the persistent app bar supplies it — `JugglucoApp`'s `TopAppBar` for every tab, `SettingsDetailScaffold` for detail screens. Never repeat the page title in the content, and leave descriptions out unless they earn their space.
- **Two padding levels, never three:** screen gutter → card padding. Group content inside a card with spacing or `HorizontalDivider`, not another padded/tinted container — nesting a third level is the "double indent" bug.
- **No cards for screen sections:** sections (stats blocks, the current sensor, calls to action) sit directly on the screen background, separated by spacing, `SectionTitle`s or `HorizontalDivider`s. Cards are only for repeated list items, filled with `ScreenLayout.cardContainerColor`.
- **No badges:** don't put status pills/chips next to titles or values. Show status as plain text or by tinting the value.
- **Translated text decides the layout, never the other way round:** German labels are often twice as long as the English ones. `ui/components/AdaptiveRows.kt` measures and rearranges: `AdaptiveButtonRow` for buttons next to each other (equal widths, then natural widths, then stacked), `SpreadRow` for a label and its value (the second one wraps as a whole), `AdaptiveSegmentedRow` for segmented choices (drops the icons, then becomes chips). Don't put `weight(1f)` buttons or two unweighted texts in a plain `Row`, and give buttons `heightIn(min = ...)`, never a fixed `height`. Stacked buttons and wrapped chips are the fallback, not the goal: shorten the translation first ("Code scannen", not "QR- oder Barcode scannen").
- **Gutters belong to the parent:** screen-level Columns apply the gutter; cards and sections (hero card, stats card, time range pills, graph, logbook) fill the width and carry no horizontal padding of their own.

---

## Verification & Build Commands
Before finalizing UI or logic changes, always verify both Mobile and Wear OS builds:
```bash
# Mobile target compilation
./gradlew compileMobileLibre3SiDexGoogleDebugSources

# Wear OS target compilation
./gradlew compileWearLibre3SiDexGoogleDebugSources
```

**Never judge the watch's speed on a debug build, and don't leave one on a watch that is worn.** Android doesn't compile a debuggable app ahead of time, and interpreted Compose on a 32-bit watch means a start frozen for two seconds and stuttering lists. `Release2` has the same application id and signature, installs over the debug build, and is what belongs on the watch; the `.dm` file carries the profile it is compiled with at install:
```bash
./gradlew assembleWearLibre3SiDexGoogleRelease2
cd Common/build/outputs/apk/wearLibre3SiDexGoogle/release2
adb install-multiple -r *.apk baselineProfiles/0/*.dm
```
The same goes for the phone (`assembleMobileLibre3SiDexGoogleRelease2`). A plain `Release` has another application id and would start as an empty second app. Minified builds rename what is only called by name: anything reached through `Class.forName(...).getMethod(...)` needs a `-keep` rule in `proguard-rules.pro`, or it silently stops working outside debug builds.

`--ez debug_demo_data true` starts a debug build on made-up data, where logging an entry never reaches the real logbook.
