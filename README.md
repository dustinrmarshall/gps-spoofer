# GPS Spoofer

An Android app that fakes your device's GPS location, with a floating joystick for walking,
jogging, biking or driving around manually.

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
- **Teleport cooldown**: after a long jump, shows how long a real trip would take.
- **Places**: save favorites, and jump back to recent spots.
- **Quick Settings tile** and notification buttons for Joystick, Play/Pause route and Stop.
- **Survives restarts**: if Android kills the service while spoofing, it resumes on restart.
- **Setup checklist**: walks through Developer options, the mock location app setting and the
  permissions, and checks each one.

Not included: spoofing only for chosen apps. That needs root with an LSPosed module, which is a
separate project.

## Install

Every push builds a debug APK on GitHub Actions and publishes it to the
[latest-debug release](../../releases/tag/latest-debug). Download `gps-spoofer-debug.apk` there
and install it.

On the phone:

1. Open the app and follow the setup checklist.
2. In Developer options, set **Select mock location app** to **GPS Spoofer**.
3. Long-press the map to pick a spot, tap **Start spoofing**, then **Joystick**.

Requires Android 8.0 (API 26) or newer.

## Build locally

Needs JDK 17 and the Android SDK (API 35).

```
./gradlew testDebugUnitTest assembleDebug
```

## Code layout

| Package | What it does |
| --- | --- |
| `location` | `LocationEngine` interface and the `MockLocationEngine` that talks to Android |
| `movement` | Pure math: geodesic offsets, joystick input, jitter, speed easing, cooldowns (unit tested) |
| `route` | Routes and playback, GPX/KML files, road snapping (unit tested) |
| `service` | `SpoofService`, the foreground service that ticks movement and publishes fixes; the Quick Settings tile |
| `overlay` | The floating joystick window |
| `setup` | Setup checks and the settings screens that fix them |
| `data` | Shared state, settings, and saved places |
| `ui` | Compose screens and the view model |

## Note

Many games and some apps forbid location spoofing in their terms and may ban accounts for it.
Use at your own risk.
