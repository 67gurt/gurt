# PlasmaDeck

One-tap Debian arm64 with KDE Plasma for Snapdragon phones, with the Termux:X11 display server built in.

## Building

Push to GitHub and download the APK from the Actions run, or run `ci/build.sh` on a machine with the Android SDK and JDK 17.

The script fetches proot from the Termux repository, clones Termux:X11 at a pinned commit, adds the `app` module to its build and runs Gradle.

## Not done yet

- Adreno GPU: newer Mesa with Turnip, then Zink.
- Box64 and Wine for Windows games.
- Nested Wayland session.

Check `ROOTFS_URL` in `app/build.gradle.kts` points at a real Debian arm64 rootfs release and set `ROOTFS_SHA256`.

Android 12+ kills app child processes past a limit. On Android 16 turn on "Disable child process restrictions" in Developer options.

Termux:X11 is GPL-3, so this project is too.
