# GPS Spoofer

[![Download APK](https://img.shields.io/badge/Download-APK-3DDC84?logo=android&logoColor=white)](https://github.com/dustinrmarshall/gps-spoofer/releases/download/latest-debug/gps-spoofer-debug.apk)
[![Android build](https://github.com/dustinrmarshall/gps-spoofer/actions/workflows/android.yml/badge.svg)](https://github.com/dustinrmarshall/gps-spoofer/actions/workflows/android.yml)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-informational)

An Android app that fakes your device's GPS location, with a floating joystick for walking,
jogging, biking or driving around manually. No root needed.

**[⬇ Download the latest APK](https://github.com/dustinrmarshall/gps-spoofer/releases/download/latest-debug/gps-spoofer-debug.apk)**
(or see the [latest-debug release page](https://github.com/dustinrmarshall/gps-spoofer/releases/tag/latest-debug))

## Contents

- [Features](#features)
- [Install](#install)
- [Usage](#usage)
- [Troubleshooting](#troubleshooting)
- [Build from source](#build-from-source)
- [Code layout](#code-layout)
- [Note](#note)

## Features

- **Mock location engine**: feeds fake fixes to the GPS and network providers and to Google
  Play's fused provider, from a foreground service.
- **Map**: OpenStreetMap (no API key). Long-press to teleport, search a place or type `lat, lng`,
  or tap the crosshair button to jump to your real location (works while spoofing). Tap the
  status line in the bottom card to show the spoofed spot.
- **Floating joystick**: floats over other apps. Tap its top bar to cycle Walk/Jog/Bike/Drive,
  drag the bar to move it, ✕ to hide it. Options for size, opacity, compact mode and auto-walk
  (let go and keep walking; tap the stick to stop).
- **Realistic motion**: the reported point wanders a few metres, accuracy and altitude drift,
  and speed eases up and down.
- **Routes**: turn on Route, tap the map to add points, then Play. Once, Loop or Back and forth.
  **Snap to roads** follows streets for the current speed (foot, bike or car) using the public
  OSRM servers at routing.openstreetmap.de. Import GPX or KML tracks and export routes as GPX.
  **Reset** rewinds a route to its first point.
- **Share routes over Wi‑Fi**: send the current route to another phone on the same network
  that has GPS Spoofer open. The other phone gets an Accept / Decline prompt. No account or
  internet needed.
- **Teleport cooldown**: after a long jump, shows how long a real trip would take.
- **Places**: save favorites, and jump back to recent spots.
- **Quick Settings tile** and notification buttons for Joystick, Play/Pause route and Stop.
- **Survives restarts**: if Android kills the service while spoofing, it resumes on restart.
- **Setup checklist**: walks through Developer options, the mock location app setting and the
  permissions, and checks each one.

Not included: spoofing only for chosen apps. That needs root with an LSPosed module, which is a
separate project.

Screenshots are coming once the app has been tried on a real device.

## Install

Requires Android 8.0 (API 26) or newer.

### 1. Download and install the APK

1. On your phone, open the
   [download link](https://github.com/dustinrmarshall/gps-spoofer/releases/download/latest-debug/gps-spoofer-debug.apk)
   and save `gps-spoofer-debug.apk`.
2. Open the downloaded file. If Android blocks it, tap **Settings** in the prompt and turn on
   **Allow from this source** for your browser or file manager, then go back and tap **Install**.
3. If Play Protect warns about an unknown app, tap **More details → Install anyway**. The APK is
   a debug build that GitHub Actions makes from this repo's source, so it isn't signed by a
   Play Store developer key.

The APK is rebuilt on every push, so the link always points at the newest build. To update,
download and install it again over the old one; your settings and places are kept.

### 2. Turn on Developer options

1. Open **Settings → About phone** (on some phones **Settings → About phone → Software
   information**).
2. Tap **Build number** seven times. Enter your PIN if asked. You'll see "You are now a
   developer!".

### 3. Choose GPS Spoofer as the mock location app

1. Open **Settings → System → Developer options** (on Samsung, it's at the bottom of Settings).
2. Scroll to **Debugging** and tap **Select mock location app**.
3. Choose **GPS Spoofer**.

### 4. Grant permissions

Open GPS Spoofer. The setup checklist shows what's still missing and opens the right screen
for each item:

| Permission | Why |
| --- | --- |
| Location | To find your real location and show it on the map |
| Notifications | For the foreground service notification and its buttons (Android 13+) |
| Display over other apps | For the floating joystick |

When every line in the checklist is green, you're ready.

## Usage

1. **Pick a spot**: long-press the map, search for a place, or type coordinates like
   `40.7580, -73.9855`.
2. **Start spoofing**: tap **Start spoofing**. Other apps now see the fake location.
3. **Move around**: tap **Joystick** and switch to the app you want. Drag the stick to move;
   tap the joystick's top bar to change between Walk, Jog, Bike and Drive.
4. **Follow a route** (optional): turn on **Route**, tap points on the map, choose Once, Loop
   or Back and forth, and tap **Play**. Turn on **Snap to roads** to follow streets, or import
   a GPX/KML file. **Reset** takes you back to the start of the route.
5. **Stop**: tap **Stop** in the app, the notification or the Quick Settings tile. Your real
   location comes back within a few seconds.

Tips:

- Add the **GPS Spoofer** Quick Settings tile (pull down the shade, tap the pencil) to start and
  stop without opening the app.
- Save spots you use often as **Places**.
- To give a friend your route, have both phones on the same Wi‑Fi with GPS Spoofer open, then
  tap **Share** under the route and pick their phone.
- After a big jump, check the **cooldown** timer before moving again in apps that watch for
  impossible travel.

## Troubleshooting

- **The location doesn't change in another app**: make sure GPS Spoofer is still the selected
  mock location app, and that spoofing is on (the notification is showing). Some apps cache the
  location, so close and reopen them.
- **The location jumps back to the real one**: turn off Wi‑Fi scanning and Bluetooth scanning
  in **Settings → Location → Location services**, so the phone doesn't mix in real fixes.
- **The joystick doesn't appear**: allow **Display over other apps** for GPS Spoofer.
- **"App not installed"**: uninstall any older copy signed with a different key, then install
  again.
- **Share can't find the other phone**: both phones must be on the same Wi‑Fi with GPS Spoofer
  open on screen. Guest networks and some public Wi‑Fi block phones from seeing each other.
- **The service stops in the background**: set GPS Spoofer's battery usage to **Unrestricted**
  in its app info.

## Build from source

Needs JDK 17 and the Android SDK (API 35).

```
git clone https://github.com/dustinrmarshall/gps-spoofer.git
cd gps-spoofer
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up at `app/build/outputs/apk/debug/app-debug.apk`. Install it with
`adb install -r app/build/outputs/apk/debug/app-debug.apk`, or open the project in Android
Studio and press Run.

GitHub Actions ([android.yml](.github/workflows/android.yml)) runs the same command on every
push and pull request, and on pushes it publishes the APK to the
[latest-debug release](https://github.com/dustinrmarshall/gps-spoofer/releases/tag/latest-debug).

## Code layout

| Package | What it does |
| --- | --- |
| `location` | `LocationEngine` interface and the `MockLocationEngine` that talks to Android |
| `movement` | Pure math: geodesic offsets, joystick input, jitter, speed easing, cooldowns (unit tested) |
| `route` | Routes and playback, GPX/KML files, road snapping (unit tested) |
| `service` | `SpoofService`, the foreground service that ticks movement and publishes fixes; the Quick Settings tile |
| `overlay` | The floating joystick window |
| `setup` | Setup checks and the settings screens that fix them |
| `share` | Route sharing between phones on the same network: mDNS discovery and a small TCP transfer |
| `data` | Shared state, settings, and saved places |
| `ui` | Compose screens and the view model |

## Note

Many games and some apps forbid location spoofing in their terms and may ban accounts for it.
Use at your own risk.
