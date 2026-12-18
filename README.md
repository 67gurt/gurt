# PlasmaDeck

One-tap Debian arm64 with KDE Plasma for Snapdragon phones.

## Before building

1. Put `libproot.so` and `libproot-loader.so` (arm64 builds) in `app/src/main/jniLibs/arm64-v8a/`.
2. Check `ROOTFS_URL` in `app/build.gradle.kts` points at a real Debian arm64 rootfs release, and set `ROOTFS_SHA256`.
3. Open in Android Studio and run.

## Not done yet

- X server. `start-plasma.sh` expects `DISPLAY=:0`; the Termux:X11 display code (GPL-3) still has to be embedded.
- Adreno GPU: newer Mesa with Turnip, then Zink.
- Box64 and Wine for Windows games.

Android 12+ kills app child processes past a limit. On Android 16 turn on "Disable child process restrictions" in Developer options.

## Building

Push to GitHub and download the APK from the Actions run, or run `gradle assembleDebug` with the Android SDK installed.
