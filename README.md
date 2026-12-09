# GPS Spoofer

An Android app that fakes your device's GPS location, with a floating joystick for walking,
jogging, biking or driving around manually.

## Features

- **Mock location engine**: feeds fake fixes to the GPS and network providers and to Google
  Play's fused provider, from a foreground service.
- **Map**: OpenStreetMap (no API key). Long-press to teleport, or search a place or type `lat, lng`.
- **Floating joystick**: floats over other apps. Tap its top bar to cycle speed, drag the bar
  to move it, ✕ to hide it. Also available from the notification.
- **Setup checklist**: walks through Developer options, the mock location app setting and the
  permissions, and checks each one.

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
| `movement` | Pure math: geodesic offsets, joystick to speed and bearing (unit tested) |
| `service` | `SpoofService`, the foreground service that ticks movement and publishes fixes |
| `overlay` | The floating joystick window |
| `setup` | Setup checks and the settings screens that fix them |
| `data` | `SpoofRepository`, the shared state |
| `ui` | Compose screens and the view model |

## Note

Many games and some apps forbid location spoofing in their terms and may ban accounts for it.
Use at your own risk.
