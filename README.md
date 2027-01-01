# TCS Flight Simulator

A Java-based 3D jet flight simulator for Android.

## Current prototype

- Java Android application with a Filament real-time 3D renderer.
- Loads the MiG-25PD aircraft from `models/mikoyan_mig-25pd_ussr.glb`.
- Multi-touch flight stick for pitch and roll.
- Touch throttle, landing-gear toggle, camera toggle and reset.
- Basic flight model with thrust, drag, speed, pitch, bank, heading, altitude and vertical speed.
- GitHub Actions builds an installable debug APK for **32-bit ARM (`armeabi-v7a`)**.

## Build

The project uses JDK 17, Android Gradle Plugin 8.7.3, Gradle 8.9 and Android SDK 35.

Run:

```bash
gradle :app:assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

The same build runs automatically when code is pushed to `main`, or manually from the Actions tab. Download the APK from the workflow run's artifact named `TCS-Flight-Simulator-armv7-debug`.

## Device requirements

- 32-bit ARM Android device (`armeabi-v7a`).
- Android 7.0 (API 24) or newer.
- OpenGL ES 3.0 support.

## Replacing the aircraft

Keep the replacement binary GLB at `models/mikoyan_mig-25pd_ussr.glb`, or update `AIRCRAFT_ASSET` in `MainActivity.java` to match its filename. Use a GLB with embedded textures for a single-file asset.

## Notes

This is the first playable foundation, not a finished full-world flight simulator yet. Airport scenery, terrain streaming, sound, detailed cockpit instruments, and advanced aerodynamic tuning are follow-up systems.
