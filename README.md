<h1 align="center">👁️ EyeCare</h1>

<p align="center">
  <strong>Give your eyes a break — automatically.</strong><br>
  A calm, full-screen 20-20-20 reminder for Android.
</p>

<p align="center">
  <img alt="Android 9.0+" src="https://img.shields.io/badge/Android-9.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="About 1 MB" src="https://img.shields.io/badge/size-~1%20MB-blue">
  <img alt="No internet required" src="https://img.shields.io/badge/internet-not%20required-success">
  <img alt="No ads" src="https://img.shields.io/badge/ads-none-lightgrey">
</p>

---

> **The 20-20-20 rule:** every **20 minutes**, look at something **20 feet away** for **20 seconds**.

Screens make us forget to blink and refocus. EyeCare keeps the clock for you: after 20 minutes
of phone use, it gently covers the screen for 20 seconds and tells you to look away. No account,
no ads, no internet.

## ✨ What it does

- ⏱️ **Counts only real screen time.** The timer runs while your phone is unlocked, and pauses when
  you lock it.
- 🔔 **Warns you first.** A small “Break in 1 minute” card appears before the break, then
  “Break in 15 seconds”, so it never feels sudden.
- 🌑 **Covers any app.** The break screen appears above whatever you are doing, blocks touches for
  20 seconds, then clears itself.
- 🔄 **Resets when you step away.** If the phone stays locked for 5 minutes or more, the next
  session starts fresh.
- 📱 **Looks right everywhere.** Works in portrait and landscape.
- 🧭 **Won’t interrupt navigation.** Breaks are skipped while Google Maps or Waze is navigating.
- ⏸️  **Pauses foreground media when a break starts.** Playback stays paused, so you actually look away.
- 🚶 **A real break every hour.** After 60 minutes of screen time, EyeCare asks for a full 60-second walk.
- 🔁 **Survives restarts.** Protection comes back after a reboot.
- 🚫 **No ads. No accounts. No tracking. No internet permission.**

## 📸 A look at EyeCare

| Before the break | 15 seconds to go |
|:---:|:---:|
| <img src="docs/screenshots/warning-1-minute.png" width="260" alt="Break in 1 minute banner"> | <img src="docs/screenshots/warning-15-seconds.png" width="260" alt="Break in 15 seconds banner"> |
| **Break time — portrait** | **Break time — landscape** |
| <img src="docs/screenshots/break-portrait.png" width="260" alt="Portrait break screen with countdown"> | <img src="docs/screenshots/break-landscape.png" width="420" alt="Landscape break screen with countdown and Skip button"> |

## 🚀 Get started

### 1. Install the app

If someone shared **`EyeCare.apk`** with you:

1. Copy the file to your phone and tap it.
2. If Android asks, allow **Install unknown apps** for the app you opened it from
   (Files, Chrome, etc.).
3. Tap **Install**. If Play Protect says the app is unknown, choose **More details → Install anyway**.

> Building it yourself? See [For developers](#for-developers).

### 2. Finish setup

Open **EyeCare** and tap through the setup rows. Each one explains itself, but here is what
they do:

| Setup item | Why EyeCare needs it |
|---|---|
| **Display over other apps** | Lets the break screen appear above other apps. **Required.** |
| **Notifications** | Android requires an ongoing notification for apps that run in the background. EyeCare only shows its status there. |
| **Unrestricted background** | Asks Android not to freeze the timer. **Recommended** for accurate 20-minute cycles. |
| **Skip during navigation** *(optional)* | Lets EyeCare pause breaks while a navigation app is active. Needs notification access, used only to detect an ongoing navigation notification. |
| **Block notification shade** *(optional)* | Keeps the notification panel from being pulled down over the break screen. Needs Accessibility access and only acts while a break is showing. |

Button names vary a little between phone brands — look for the closest match.

### 3. Start protection

Tap **Start protection**. You can close the app and use your phone normally. A quiet **EyeCare is
on** notification stays in the shade so you know it is running. When you want a break, tap **Pause
protection** and choose 30 minutes, 1 hour, 2 hours, 4 hours, or until midnight from the app.

**Want to see it now?** Tap **Preview the break screen** — no need to wait 20 minutes.

## 🕹️ How it feels to use

1. You use your phone as usual.
2. Around the 19-minute mark, a small **Break in 1 minute** card appears at the top of the screen.
3. At 19:45, it returns with **Break in 15 seconds**.
4. The screen turns dark for 20 seconds with a soft countdown ring and **Take a break**.
5. The break clears itself and a new 20-minute cycle begins.

**Skipping** is off by default. Turn on **Allow skipping** in the app if you want a **Skip break**
button on the break screen. Skipping still starts a fresh 20-minute cycle.

Breaks also **pause whatever is playing**, so you actually look away — playback stays paused afterwards.
Prefer your video to keep running? Turn off **Pause media on breaks**. Likewise, **Skip during
navigation** can be switched off if you want breaks even while driving.

## ⚙️ Settings

| Setting | What it does |
|---|---|
| **Start / Pause / Resume protection** | Starts the cycle, or pauses it for 30 minutes, 1 hour, 2 hours, 4 hours, or until midnight. |
| **Long break every hour** | After 60 minutes of continuous screen time (short breaks included), shows a 60-second break that says “Take a walk.” On by default. The hour restarts if you step away for 5+ minutes or pause protection. |
| **Simple breaks** | Replaces the detailed break screen with a plain black screen showing “Look Away” (“Take a Walk” on long breaks), a short line about the completion sound, and a small Skip link if skipping is allowed. Plays a notification sound when the break finishes. Off by default. |
| **Pause media on breaks** | Pauses video/audio playback when the break screen appears. On by default. EyeCare never resumes it. |
| **Skip during navigation** | Suppresses breaks while Maps or Waze is navigating. On by default. |
| **Allow skipping** | Shows a **Skip break** button on the break screen (or a small **Skip** link in Simple breaks). Off by default. |
| **Preview the break screen** | Shows the break screen immediately. |
| **Check for updates** | Checks GitHub for a newer release with an APK attached (`app-release.apk`, otherwise `app-debug.apk`). |
| **Automatic updates** | On by default. Checks in the background and downloads a newer APK, then offers Install, Later, or Skip this version. The APK is kept until installed, skipped, or replaced by a newer release. |
| **Unrestricted background** | Opens the battery settings EyeCare needs. |

## 🔒 Privacy

EyeCare is deliberately boring about data:

- It only uses the internet to check GitHub releases for newer versions and, when Automatic updates is on, download the update APK.
- No account, no sign-in, no analytics, no ads.
- The only things it stores on your phone are the timer progress, your settings, and the downloaded update APK.

## ❓ Questions people ask

**I did not get a break. What should I check?**
Make sure **Protection is on**, **Display over other apps** is allowed, and EyeCare is not being
battery-restricted. On Xiaomi/Redmi/Poco, also enable **Autostart**; on Samsung, make sure EyeCare
is not in **Sleeping apps**.

**Will it interrupt me while I’m driving?**
No. With **Skip during navigation** enabled, EyeCare watches for an ongoing navigation notification
from apps like Google Maps and Waze and starts a fresh cycle instead of covering the screen.

**Does locking my phone reset the timer?**
Only if it stays locked for **5 minutes or more**. Short lock/unlock gaps resume where you left off.

**Why is the status bar still visible during a break?**
Android does not let ordinary overlay windows cover the status bar completely. Everything below it
goes dark, and the break still blocks touches on the rest of the screen.

**Will it really work after I restart my phone?**
Yes. If protection was on, EyeCare starts again after a reboot.

**Does it work offline?**
Yes. Breaks and the timer work completely offline; only update checks and downloads need internet.

**Can I use it without skipping?**
Yes — skipping is off by default, so the break always runs its full 20 seconds.

**Why does the notification not show the time left?**
That is intentional. The notification only tells you EyeCare is running, so it stays quiet and does
not update every minute.

## 🧠 How it works, briefly

EyeCare runs a small foreground service. It adds up the time your phone is **interactive and
unlocked**, shows a heads-up card at the 1-minute and 15-second marks, then draws the break screen
as an overlay above the current app. The overlay blocks touches, counts down 20 seconds, and
removes itself. Locking the phone pauses the clock; a lock of 5 minutes or more resets the cycle.

---

<a id="for-developers"></a>

## 🛠️ For developers

**Requirements:** JDK 17 or newer, Android Studio (or the command-line tools), Android 8.0+
(API 26+).

Build the debug APK:

```bash
./gradlew assembleDebug
```

The APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

Install it on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

If `JAVA_HOME` points to an unsupported JDK, set it explicitly:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew assembleDebug
```

Grant the runtime permissions while testing:

```bash
adb shell pm grant <applicationId> android.permission.POST_NOTIFICATIONS
adb shell appops set <applicationId> SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +<applicationId>
```

### Implementation notes

- The timer lives in `BreakService`, a foreground service with the `specialUse` FGS type, so it
  can keep running while the app is closed.
- The break is drawn by the service as a `TYPE_APPLICATION_OVERLAY` window. Android 10+ blocks
  background activity launches, and an overlay also appears above the current app.
- Screen state comes from `ACTION_SCREEN_ON`, `ACTION_SCREEN_OFF`, `ACTION_USER_PRESENT` and
  `ACTION_CONFIGURATION_CHANGED`. The last one rebuilds the overlay for portrait/landscape.
- Usage is persisted every 15 seconds, so a process restart loses very little progress.
- `BootReceiver` restarts the service after `BOOT_COMPLETED` when protection is enabled.
- If overlay permission is revoked while protection is on, the timer keeps running and EyeCare
  retries the break every 10 seconds.

### Project layout

```
app/src/main/java/com/iamfaizankhalid/eyecare/
├── BreakService.kt      timer, foreground service, overlay, warnings, notification
├── MainActivity.kt      onboarding, permissions, controls, status
├── CountdownRingView.kt custom countdown ring
├── NavigationMonitor.kt detects active navigation notifications
├── ServiceState.kt      in-process state shared with the UI
├── Ui.kt                colors and small UI helpers
└── BootReceiver.kt      restart after reboot
```

## ⚠️ Known limitations

- The status bar can stay visible above the overlay on some Android versions.
- Some manufacturer battery managers stop background services aggressively. Allow autostart and
  unrestricted background use if breaks stop appearing.
- The break is intentionally not dismissible by touch unless **Allow skipping** is enabled.
