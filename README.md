# Event Box

[![Publish](https://github.com/MarcosBhai/event-box/actions/workflows/publish.yml/badge.svg)](https://github.com/MarcosBhai/event-box/actions/workflows/publish.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![minSdk](https://img.shields.io/badge/minSdk-21-brightgreen.svg)](#1-add-the-dependency)
[![Kotlin](https://img.shields.io/badge/Kotlin-%20%7C%20Java-7F52FF.svg?logo=kotlin&logoColor=white)](#4-log-your-events)

A floating on-screen log for Android testers. A small bubble sits on top of your app; tap it to
open a panel that shows your analytics events as they fire, so you don't have to watch logcat.

<p align="center">
  <img src="docs/demo.gif" alt="Event Box demo: tap the bubble, watch events and Firebase warnings appear live" width="320">
</p>

Think of it as **Firebase DebugView on the device itself**: no adb, no USB cable, no logcat filters.

- For testing only: it can be switched off completely and records nothing while off.
- No permissions needed (the background overlay is optional and opt-in).
- `minSdk 21`, pure Kotlin, works from Java too.

> **New in 1.1.0:** events grouped by screen that collapse on tap, and a dismissed box that comes
> back with `SHOW` or a [shake](#using-the-box). Dropping the box on the close target now hides it
> instead of ending the session. See the [changelog](CHANGELOG.md).

## Why use Event Box?

**The problem:** checking analytics events means plugging in a cable, filtering logcat or setting up
DebugView. Testers can't do it on their own phones, and wrong events (bad names, too many
parameters) are often found only after release.

**Event Box fixes that:**

| Who | How it helps |
|---|---|
| **QA and testers** | See every event live on the phone, in the real build, with no cable or tools. |
| **Android developers** | Verify that the right event fires with the right parameters while you build a feature. |
| **Analytics and product teams** | Check a release flow end to end and catch tracking mistakes before users do. |
| **Teams using Firebase Analytics** | Get an instant ⚠ warning when an event breaks a Firebase limit. |

## Features

- **Live event log**: events appear as they fire, with number, time, name and parameters.
- **Floating bubble and panel**: drag it anywhere, it snaps to the screen edge, shows an unread
  badge, and shrinks back on its own.
- **Firebase limit warnings**: a ⚠ icon on any event that breaks a Firebase Analytics rule, with
  the exact reason on tap.
- **Search**: type `login`, `screen:home`, `firebase`, `is:warning` or `!user_property`.
  Matches are highlighted.
- **Screen groups**: events are grouped under the screen that fired them. Tap a screen title to
  collapse or expand its events.
- **Lifecycle filter**: one tap hides `onResume`, `onPause`, `onBack`, `onStop` and `onDestroy`
  events; tap again to show them.
- **Copy**: long-press a row to copy it as JSON.
- **Hide and bring back**: drop the box on the close target to hide it, then tap `SHOW` or shake
  the phone to get it back with every event still there.
- **Undo**: Clear shows a `Cleared N events · UNDO` pill for 4 seconds, so a slip never loses
  the log.
- **Fast list**: a RecyclerView that only redraws the rows that changed. The log size can be set
  from 10 to 1000 (200 by default), with an "N older events dropped" notice.
- **Spot bugs fast**: back-to-back duplicates are merged into one row shown as `×N`, rows get a
  colour stripe (amber = warning, blue = user property, teal = has parameters), `+1.2s` deltas, a key/value table with
  value types (`S`/`L`/`D`/`B`), and pause/resume.
- **Source tags**: tell Firebase, AppsFlyer, Mixpanel and other events apart, and search by source.
- **Resizable, pinnable panel**: drag the bottom handle to change the height (double-tap it to
  reset), pin to keep it open. Adjustable opacity, 48 dp touch targets, haptic feedback, and a
  width cap on tablets. The height and opacity you pick are remembered.
- **Accessible**: TalkBack labels for every control, including the logo's tap and long-press,
  the resize handle (reset as its action) and the undo pill.
- **Background overlay** (optional): keep the box visible when your app is in the background or in
  recents (`OFF`, `AUTO`, `OVERLAY_ONLY`).
- **Safe by design**: a kill switch, a timed session that ends by itself, and logging that never
  throws into your app.
- **Simple API**: fluent setup, `log()` with a name, a `Bundle` or a `Map`, plus user properties.
- **Customizable bubble**: your own icon, colors, border and corner radius.
- **Reactive**: read events and state as Kotlin `StateFlow`.
- **Kotlin and Java**: both are supported, with its own R8 rules built in.

## 1. Add the dependency

Event Box is published on [JitPack](https://jitpack.io/#MarcosBhai/event-box). No account or
token is needed.

**Step 1. Add the JitPack repository** in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

**Step 2. Add the dependency** in your app's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.MarcosBhai:event-box:1.1.0")
}
```

The library supports compileSdk 36+ and AGP 9.0+. Imports come from `com.marcosbhai.eventbox`.

<details>
<summary>Alternative: GitHub Packages (needs a token)</summary>

Every version is also published to GitHub Packages as `com.marcosbhai:event-box`. GitHub requires
a **Personal Access Token (classic)** with the `read:packages` scope to download from it, even for
a public repo. Put it in `~/.gradle/gradle.properties` (never in the project):

```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.key=ghp_yourPersonalAccessToken
```

```kotlin
// settings.gradle.kts
maven {
    url = uri("https://maven.pkg.github.com/MarcosBhai/event-box")
    credentials {
        username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GPR_USER")
        password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GPR_KEY")
    }
}

// app/build.gradle.kts
implementation("com.marcosbhai:event-box:1.1.0")
```

</details>

### Publishing a new version (maintainers)

Bump the fallback `version` in `eventBox/build.gradle.kts`, the install snippets above and
[`CHANGELOG.md`](CHANGELOG.md), then push a version tag:

```bash
git tag 1.1.0
git push origin 1.1.0
```

- **JitPack** builds the tag the first time someone requests it (or open
  https://jitpack.io/#MarcosBhai/event-box and click **Get it**). The build is set up in `jitpack.yml`.
- **GitHub Packages**: the `Publish to GitHub Packages` workflow builds, tests and publishes it.

A version number can only be published once, so always use a new tag.

## 2. Set it up

Call this once in your `Application.onCreate()`:

**Kotlin**
```kotlin
OGEventBoxLog.setDebugModeEnabled(BuildConfig.DEBUG)
    .setDebugModeDurationHours(0.5)
    .install(this)
```

**Java**
```java
OGEventBoxLog.setDebugModeEnabled(BuildConfig.DEBUG)
    .setDebugModeDurationHours(0.5)
    .install(this);
```

- `setDebugModeEnabled` is your kill switch. When `false`, the box can never appear.
- `setDebugModeDurationHours` is how long a session lasts (here, 30 minutes).

## 3. Turn it on

Setup alone shows nothing. Your app must also switch it on, for example from a hidden gesture
(five taps on a title) or a debug menu:

```kotlin
OGEventBoxLog.setEnabled(context, true)
```

The session then runs for the duration you set, and turns itself off when time is up. It
starts with the panel open, which shrinks to the bubble after 6 seconds without touch. The box comes
back if the app is closed and reopened during the session.

## 4. Log your events

**Kotlin**
```kotlin
// Simple event
OGEventBoxLog.log("user_signed_in")

// Event with Bundle parameters (Firebase Analytics style)
val bundle = Bundle().apply {
    putString("item_id", "sku_101")
    putDouble("price", 29.99)
}
OGEventBoxLog.log("purchase", bundle)

// Event with Map parameters
OGEventBoxLog.log("item_selected", mapOf("item_name" to "Sneakers"))

// User property
OGEventBoxLog.setUserProperty("user_tier", "premium")
```

**Java**
```java
// Simple event
OGEventBoxLog.log("user_signed_in");

// Event with Bundle parameters
Bundle bundle = new Bundle();
bundle.putString("item_id", "sku_101");
OGEventBoxLog.log("purchase", bundle);

// Event with Map parameters
Map<String, Object> params = new HashMap<>();
params.put("item_name", "Sneakers");
OGEventBoxLog.log("item_selected", params);

// User property
OGEventBoxLog.setUserProperty("user_tier", "premium");
```

### Log to Firebase and Event Box in one call (optional)

Instead of calling `OGEventBoxLog.log()` next to every analytics call, wrap your SDK once. The
wrapper has no analytics dependency of its own, so it works with Firebase, Amplitude, Mixpanel or
anything else.

**Kotlin**
```kotlin
val analytics = OGEventBoxAnalytics.wrap(
    eventSink = { name, params -> firebaseAnalytics.logEvent(name, params) },
    userPropertySink = { name, value -> firebaseAnalytics.setUserProperty(name, value) }
)

analytics.logEvent("purchase", bundle)
analytics.setUserProperty("user_tier", "premium")
```

**Java**
```java
OGEventBoxAnalytics analytics = OGEventBoxAnalytics.wrap(
    (name, params) -> firebaseAnalytics.logEvent(name, params),
    (name, value) -> firebaseAnalytics.setUserProperty(name, value));

analytics.logEvent("purchase", bundle);
```

The event goes to Event Box first (it never throws), then to your SDK. While the box is off, only
your SDK call runs. `userPropertySink` is optional.

Log each event once. Calls are ignored while the box is off, and logging never throws into your
app.

### Firebase Limits & Validation Warnings

Event Box automatically checks each logged event against Firebase Analytics rules:
1. **Distinct Event Names**: Up to 500 distinct custom event types per app.
2. **Event Name Length**: Max 40 characters (alphanumeric and underscores).
3. **Parameters Per Event**: Max 25 unique parameters per event.
4. **Parameter Name Length**: Max 40 characters (alphanumeric and underscores).
5. **Parameter Value Length**: Max 100 characters (Standard GA).
6. **User Properties**: Max 25 per app (names ≤ 24 chars, values ≤ 36 chars).
7. **Daily Event Volume**: Warns when approaching ~100,000 events/user/day throttle.

If an event breaks any of these rules, a warning icon (**⚠**) appears at the end of its row. Tap
it to expand the row and see the full event name and the exact reason; opening another row closes
the first. Type `is:warning` in search to list only the events with warnings.

#### Enabling or Disabling Firebase Checks

Firebase checks are on by default. Turn them off or on at any time:

**Kotlin**
```kotlin
OGEventBoxLog.setFirebaseChecksEnabled(false)
```

**Java**
```java
OGEventBoxLog.setFirebaseChecksEnabled(false);
```

#### Enabling or Disabling Panel Height Resizing

Panel resizing is on by default. Testers drag the handle at the bottom of the panel up or down to
change its height (the width stays fixed), and double-tap it to go back to the default height.
The chosen height is remembered on the device.

When resizing is off, the handle is hidden and the panel keeps its default height.

**Kotlin**
```kotlin
OGEventBoxLog.setPanelResizingEnabled(false)
```

**Java**
```java
OGEventBoxLog.setPanelResizingEnabled(false);
```

## 5. Name your screens (optional)

The list shows a title with the screen name wherever the screen changes, so you can see which
screen fired each event. Tap a title to collapse or expand its events. With one Activity
per screen there is nothing to do: the Activity's class name is used.

If one Activity shows many screens (Fragments, Compose), set the name when the screen changes:

**Kotlin**
```kotlin
// In a Fragment
override fun onResume() {
    super.onResume()
    OGEventBoxLog.setScreenName("Cart")
}

// With Compose Navigation
navController.addOnDestinationChangedListener { _, destination, _ ->
    OGEventBoxLog.setScreenName(destination.route)
}
```

**Java**
```java
OGEventBoxLog.setScreenName("Cart");
```

- `setScreenName(null)` goes back to the Activity's class name.
- The name belongs to the current Activity, so call it after `super.onCreate`.
- If your build is obfuscated by R8, Activity names are shortened too; `setScreenName` keeps them
  readable.

## 6. Hide lifecycle noise

If you log screen lifecycle events, tap the **Filter** button (funnel icon) in the panel header to
hide them. Tap it again to show them. Nothing needs to be set up.

It hides events whose **name** contains `onResume`, `onPause`, `onBack`, `onStop` or
`onDestroy`:

| Event name | With the filter on |
|---|---|
| `onResume`, `HomeActivity_onPause`, `main_on_stop`, `onBackPressed` | Hidden |
| `purchase`, `onCreate`, `buttonBack_click`, `onboarding_start` | Shown |

Hidden events are still recorded, and the count shows `visible / total`.

## Using the box

- **Bubble**: tap to open the panel, drag to move it. It snaps to the left or right edge and fades
  when idle. The badge shows how many events arrived since you last opened the panel.
- **Panel**: shows `number  time  +delta  event_name`, newest at the bottom. It shrinks back to the bubble
  after 6 seconds without touch (it waits while the one-time tip or the undo pill is showing).
    - **Logo**: tap to shrink it back to the bubble now; long-press to cycle the panel's
      transparency (100% → 85% → 70% → 60%). The first time the panel opens, a one-time tip
      explains these gestures (tap it to dismiss).
    - **Bottom handle**: drag up or down to resize the panel; double-tap it to go back to the
      default height. While you drag, its bar widens and lights up. Until you have resized once,
      it briefly lights up each time the panel opens.
    - **Warning icon**: tap to smoothly expand/collapse Firebase limit warnings.
    - **Clock**: show or hide the `+1.2s` time since the previous event on every row (green
      while shown). Off by default; the choice is remembered on the device.
    - **Pin**: stops it from auto-shrinking.
    - **Clear** (trash icon): empties the log. A `Cleared N events · UNDO` pill stays for 4
      seconds; tap it to bring the entries back (events logged in the meantime are kept too).
    - **Search** 🔍: opens the search bar with the keyboard ready. Query syntax is
      case-insensitive and space means AND: `login` (name, source, key or value), `screen:home`
      (that parameter's value), `!term` (exclude), and keywords for the kind of entry:
      `is:warning` (broke a Firebase limit), `is:user_property`, `is:event` and `is:repeated`
      (fired back to back). Combine them: `is:warning !purchase`.
    - **Pause**: freeze the list while events keep recording (`▶ Resume (+N)`). Closing search
      keeps it paused; Clear resumes it.
    - **Filter**: hide screen lifecycle events, i.e. names containing `onResume`, `onPause`,
      `onBack`, `onStop` or `onDestroy` (green while hidden). Tap again to show them. Hidden
      events are still recorded.
    - **Screen titles**: tap to collapse or expand that screen's events. The number is how many events
      the group holds; new ones are still counted while it is collapsed.
    - **Rows**: tap to see parameters and warnings, long-press to copy the event as JSON.
      `↓ N new` appears when you have scrolled up and new events arrive.
- **Hide**: drag the box toward the bottom of the screen and drop it on the close target. Events are
  still recorded while it is hidden. To bring it back:
    - tap **SHOW** on the pill that appears for 5 seconds, or
    - **shake the phone** any time while your app is in front, or
    - turn it on again the way you first did (`setEnabled(context, true)`), or restart the app.

  The session still ends by itself when time is up. To end it now, call `OGEventBoxLog.disable()`.

The header reads `[Logo] [Count] … [Clock] [Search] [Pause] [Filter] [Pin] [Clear]`, mirrored when
the bubble is on the right edge. On narrow screens the buttons scroll sideways.

The panel height and transparency you pick are remembered on the device, across app restarts and
debug-mode sessions. A transparency picked by long-press overrides `setPanelAlpha(...)`.

## Customize the bubble (optional)

Call these before `install()`:

```kotlin
OGEventBoxLog.setBubbleIconResId(R.mipmap.my_logo)
    .setBubbleIconScaleType(ImageView.ScaleType.CENTER_CROP)
    .setBubbleBackgroundColor(Color.parseColor("#0D9379"))
    .setBubbleBorderColor(Color.parseColor("#CCE6E1"))
    .setBubbleBorderWidthDp(1.5f)
    .setBubbleCornerRadiusDp(-1f) // -1 = fully round
    .setDebugModeEnabled(BuildConfig.DEBUG)
    .setDebugModeDurationHours(0.5)
    .install(this)
```

## Keep it visible in the background (optional)

By default the box shows only while one of your Activities is in front. To keep it visible in the
background and in recents, pick a mode and ask the user for "Display over other apps":

```kotlin
OGEventBoxLog.setBackgroundMode(OGEventBoxBackgroundMode.AUTO)

if (!OGEventBoxLog.hasOverlayPermission(context)) {
    OGEventBoxLog.requestOverlayPermission(context) // opens the system settings screen
}
```

| Mode | Behaviour |
|---|---|
| `OFF` (default) | Activity window only. No permission needed. |
| `AUTO` | Activity window in front. Moves to a system overlay in the background if the permission is granted, otherwise hides. |
| `OVERLAY_ONLY` | Always the system overlay; hidden while the permission is missing. |

The permission is checked live, so granting or revoking it takes effect without restarting. The
library never opens the settings screen by itself. The overlay lasts only while your app's process
is alive; Android may stop a backgrounded process.

The library does not declare `SYSTEM_ALERT_WINDOW`. Add it to your own app's manifest, ideally in
`src/debug/AndroidManifest.xml` so it stays out of release builds:

```xml
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```

Without it, `hasOverlayPermission()` returns `false` and the box behaves as with `OFF`.

## Other controls

| Call | What it does |
|---|---|
| `OGEventBoxLog.setFirebaseChecksEnabled(enabled)` | Enables or disables Firebase limits checks |
| `OGEventBoxLog.setPanelResizingEnabled(enabled)` | Enables or disables panel height resizing |
| `OGEventBoxLog.setShakeToShowEnabled(enabled)` | Shake to bring back a hidden box (default on). Turn it off if your app has its own shake gesture |
| `OGEventBoxLog.setBackgroundMode(mode)` | Keeps the box visible in the background: `OFF`, `AUTO` or `OVERLAY_ONLY` |
| `OGEventBoxLog.hasOverlayPermission(context)` | Is "Display over other apps" granted? |
| `OGEventBoxLog.requestOverlayPermission(context)` | Opens the system screen to grant it |
| `OGEventBoxLog.disable()` | Ends the session now |
| `OGEventBoxLog.updateDebugModeDurationHours(context, 1.0)` | Changes the session length |
| `OGEventBoxLog.isActive` | Is the box on? (`Boolean`) |
| `OGEventBoxLog.isActiveFlow` | Same, as a `StateFlow<Boolean>` |
| `OGEventBoxLog.remainingMinutes(context)` | Minutes left (0 when off) |
| `OGEventBoxLog.events` | The log as `StateFlow<List<OGEventBoxDebugEvent>>` (200 by default) |
| `OGEventBoxLog.clear()` | Empties the log |
| `OGEventBoxLog.setScreenName(name)` | Names the current screen for the events that follow (`null` = Activity name) |
| `OGEventBoxLog.setUserProperty(name, value)` | Records a user property (checked against Firebase limits) |
| `OGEventBoxLog.log(name, params, source)` | Logs with a source tag, e.g. `"firebase"` (also `OGEventBoxAnalytics.wrap(sink, source = ...)`) |
| `OGEventBoxLog.setMaxEvents(n)` | Log size, 10..1000 (default 200); `droppedEventCount` tells how many were dropped |
| `OGEventBoxLog.setDetectDuplicates(enabled)` | Merges identical back-to-back events into one `×N` row (default on) |
| `OGEventBoxLog.setDuplicateWindowMs(ms)` | How close together duplicates must be (default 500) |
| `OGEventBoxLog.setPanelAlpha(0.6f..1f)` | Panel background opacity (text stays opaque) |

## Release builds

Nothing extra is needed. The library ships its own ProGuard/R8 rules and keeps only the public API
(`OGEventBoxLog`, `OGEventBoxAnalytics`, `OGEventBoxDebugEvent`, `OGEventBoxBackgroundMode`,
`OGEventBoxValidator`). Your app's own R8 obfuscates the rest.

The box shows event names and parameters on screen, which may include user data. Always gate it with
`setDebugModeEnabled(BuildConfig.DEBUG)` and never enable it for end users.

## Known limits

- The background overlay needs `SYSTEM_ALERT_WINDOW` in your app and only lasts while Android keeps
  your process alive.
- The bubble sits on the left or right edge; its window is as wide as the bubble while collapsed,
  so it never blocks touches elsewhere.
- The box stays visible while a system dialog (such as a runtime permission prompt) is open over
  your Activity; it only hides when the Activity stops or finishes.
- A dialog opened later briefly covers the box (about 150 ms) before it lifts back on top.
- The box re-adds itself when the notification shade or keyboard takes focus, which restarts the
  auto-shrink timer.

## License

MIT, see [`LICENSE`](LICENSE). Third-party notices (Material Icons, Apache-2.0) are in
[`NOTICE`](NOTICE). Not affiliated with or endorsed by Google; the Firebase limits checked are
best-effort and may change.

## More

- How the code is organized: [`eventBox/ARCHITECTURE.md`](eventBox/ARCHITECTURE.md)
- What changed in each version: [`CHANGELOG.md`](CHANGELOG.md)
