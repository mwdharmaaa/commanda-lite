# Commanda Lite

Lightweight standalone Android ARM64 terminal application for running isolated Antigravity CLI (`agy`) sessions directly on a smartphone without requiring Termux, `proot`, or a laptop host.

## Architecture

Commanda Lite adapts Commanda's environment-variable profile isolation into a native Android app targeting `arm64-v8a` (`minSdk 26`, `targetSdk 28`):

1. **Terminal UI Layer**: Embeds Termux `terminal-view` and `terminal-emulator` (`v0.118.3`) for native Canvas rendering with a 2,000-line scrollback cap, pinch-to-zoom, extra-keys bar (`ESC`, `TAB`, `CTRL`, `ALT`, `/`, `-`, `|`, `~`, arrows, `PASTE`), and a top profile switcher.
2. **Background & Screen-Off Layer (`CommandaSessionService`)**: Runs as a Foreground Service with a persistent status-bar notification, `WakeLock` toggle (`PARTIAL_WAKE_LOCK`), and Single Active Session enforcement (`SIGTERM` + `SIGKILL` teardown on profile switch).
3. **Native Bionic Runtime (`files/usr/`)**: Uses Termux `bootstrap-aarch64.zip` (`bash`, `git`, `curl`, `openssh`, `ca-certificates`) paired directly with the official `android_arm64` Bionic build of `agy` (`cli_android_arm64.tar.gz`) verified by SHA512 checksum, avoiding `proot` overhead and multi-gigabyte Linux rootfs images.
4. **Profile Isolation (`files/sessions/<profile-id>/`)**: Separates `home/`, `auth/gh/`, `antigravity/`, `workspace/`, and `.gitconfig` per profile via `HOME`, `GH_CONFIG_DIR`, `JETSKI_APP_DATA_DIR`, `ANTIGRAVITY_APP_DATA_DIR`, `ANTIGRAVITY_GEMINI_DIR`, `GIT_CONFIG_GLOBAL`, and `DBUS_SESSION_BUS_ADDRESS=unix:path=/dev/null`.

## Single-Enter Build & Test

All builds and unit tests execute inside an isolated Docker container capped at 50% host CPU and memory (`--cpus=1 --memory=3g`):

```bash
./test.sh    # Run JVM unit tests
./build.sh   # Run unit tests and output debug + release APKs to dist/
```

Install onto a connected Android ARM64 device via ADB:

```bash
adb install -r dist/commanda-lite-release.apk
```

## Device Background Survival (Infinix / XOS & Strict OEMs)

To keep an active `agy` session running when the screen turns off:

1. Toggle **WakeLock** on from the top bar or notification action.
2. Open **Menu -> Battery Settings** and set Commanda Lite to **Unrestricted / Don't optimize**.
3. On XOS/ColorOS/MIUI devices, enable Auto-start / Background Run and lock Commanda Lite in Recent Apps.

## License

Licensed under **GPLv3** due to embedding Termux `terminal-view` and `terminal-emulator` libraries. See `LICENSE`.
