# Speedometer

A minimal GPS speedometer for Android with trip recording, route map, speed chart and GPX export.
Pure-black interface, large seven-segment digits, no Google Play Services, no accounts, no ads,
no tracking.

<p>
  <img src="artifacts/screens/main-speed.png" width="270" alt="Live speed">
  <img src="artifacts/screens/trips-panel.png" width="270" alt="Saved trips">
  <img src="artifacts/screens/trip-details.png" width="270" alt="Trip details">
</p>

## Features

- **Live speed** in km/h, big white DSEG7 digits on a pure black screen. Works with or without a
  recorded trip.
- **Trip recording** with one button: distance, duration, average and maximum speed, plus every GPS
  point of the route.
- **Trip details** open automatically when you finish: OpenStreetMap route, full-width speed chart
  with stops highlighted in red, and six statistics cards.
- **Saved trips** in a panel that slides in from the right; view any route or delete it with
  confirmation.
- **GPX export**: save the track through the system file picker or share it. GPX opens in OsmAnd,
  GPX Viewer, Google Earth, QGIS and many other apps.
- **Background recording** through a foreground location service: keep recording with the screen off,
  finish from the notification.
- **15 languages**, follows the system language and falls back to English.
- **Offline-first**: all data stays in a local Room database; the network is used only for map tiles.

## Install

Download the APK from [Releases](https://github.com/ghzcool/speedometer/releases/latest):

- `speedometer-1.0.0.apk` — the normal app.
- `speedometer-demo-1.0.0.apk` — same app with an extra "Add demo trip" button that generates a
  synthetic 27-minute route, useful for trying the map, chart and export without driving.

Android 8.0 (API 26) or newer. Allow installing apps from unknown sources, then open the APK.

On first launch grant location access ("While using the app" is enough — recording continues in the
background through a foreground service). On Android 13+ allow notifications so the recording
notification is visible.

## Usage

1. Open the app. The speed appears as soon as GPS gets a fix.
2. Press **Start trip** before driving. The screen stays awake; live time, distance and max speed are
   shown below the speed.
3. Press **Finish trip** when done. The trip is saved and its details open automatically.
4. The list button in the top-right corner opens saved trips. Tap one to view it, tap the bin to
   delete it (with confirmation).
5. In trip details, the share button in the top-right opens GPX export: **Save to file** or
   **Share**.

### GPX

The exported file is GPX 1.1 with UTC timestamps. Speed is not stored in the file: GPX viewers
recalculate it from time and coordinates. Import is free in OsmAnd, GPX Viewer, Google Earth and
QGIS; Strava accepts GPX too but its route import requires a paid subscription.

## Languages

English (default), Russian, Spanish, Portuguese, German, French, Italian, Polish, Turkish, Ukrainian,
Simplified Chinese, Japanese, Korean, Arabic and Hindi. The app follows the system language; any
other language falls back to English. On Android 13+ the language can also be changed for this app
only in system settings.

## Build

Requirements: JDK 17+, Android SDK 35, Gradle 8.9 (the wrapper is included).

```bash
./gradlew :app:assembleProdDebug :app:assembleDemoDebug
```

APKs:

- `app/build/outputs/apk/prod/debug/app-prod-debug.apk`
- `app/build/outputs/apk/demo/debug/app-demo-debug.apk`

Release builds are signed only when a `keystore.properties` file exists at the repository root:

```properties
storeFile=signing/speedometer-release.jks
storePassword=...
keyAlias=speedometer
keyPassword=...
```

Then `./gradlew :app:assembleProdRelease :app:assembleDemoRelease`. The keystore itself is not
committed.

## Tech stack

Kotlin 2.0, Jetpack Compose, Room, coroutines, osmdroid with OpenStreetMap tiles,
`android.location.LocationManager`, a foreground service of type `location`. No Google Play Services
and no API keys.

## Privacy

All trips, routes and statistics are stored on the device in a local database. There are no
accounts, analytics, ads or crash reporting. The network is used only to download map tiles from
OpenStreetMap. GPX files are created only when you export a trip.

## Limitations

- GPS accuracy varies: tunnels, underground parking and dense buildings can cause gaps or spikes.
- The phone needs a view of the sky; reception is worse in a glovebox or a deep pocket.
- Map tiles require internet for new areas; previously viewed areas come from the tile cache.
- A trip that is being recorded is kept in the service memory until it is saved; if the process is
  killed by the system, the current recording is lost.
- No reverse geocoding: coordinates and routes, no street addresses.
- Debug and release builds are signed with local keys and are not published on Google Play.

## Demo build

The `demo` flavor (`com.speedometer.app.demo`) adds the “Add demo trip” button in the trips panel. It
creates a deterministic 13.7 km, 27-minute route with three stops, stored exactly like a real trip.
The `prod` flavor has no demo UI.

## Third-party components

- DSEG7 font — SIL Open Font License 1.1 (`DSEG-LICENSE.txt`).
- osmdroid — Apache License 2.0.
- Map tiles and data — © OpenStreetMap contributors, ODbL.

Application code © 2026 ghzcool. No license is granted for the application code unless explicitly
stated; the third-party components keep their own licenses.
