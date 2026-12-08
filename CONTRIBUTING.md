# Contributing to CODEX TV OS

Thanks for helping make CODEX TV OS faster, cleaner, and even better on real Android TV hardware!

## Architecture Rules (Read Before Coding)
CODEX TV OS intentionally stays **ultra-lightweight (~189 KB)** and builds directly against the standard Android SDK without Gradle, Kotlin, or third-party Maven libraries. To preserve instant boot times and zero bloat:

1. **Pure Java 8 + Android Platform SDK (`compileSdk 34`, `minSdk 24`)**: Do not add Gradle wrappers, Support/AndroidX dependencies, or external JARs.
2. **D-Pad First UX**: Every screen, card, drawer, and button must be 100% navigable using only `DPAD_UP`, `DPAD_DOWN`, `DPAD_LEFT`, `DPAD_RIGHT`, `DPAD_CENTER`, and `BACK`.
3. **Zero Blocking UI I/O**: Run network fetches (`YouTubeTrendingFetcher`, `LiveTvRepository`, `WeatherFetcher`), package scans, and USB scans on background threads and update views asynchronously.
4. **No Hardcoded Personal Data**: Never commit LAN IPs, Wi-Fi passwords, keystores, personal media paths, or API keys.

## Local Build & Test Flow

```powershell
# Windows (PowerShell + Android SDK)
.\build.ps1                # Compiles & auto-installs on connected ADB device
.\build.ps1 -NoInstall     # Build build/CodexTV.apk only
```

Or on Linux / macOS using the same CLI tools (`aapt2`, `javac --release 8`, `d8 --min-api 24`, `zipalign`, `apksigner`) shown in `.github/workflows/build.yml`.

## Pull Request Checklist
- [ ] Compiles cleanly with zero external dependencies (`build/CodexTV.apk`).
- [ ] Tested on an Android TV device or emulator with D-pad navigation.
- [ ] Preserves both English and Turkish strings in [`CodexI18n.java`](src/com/custom/miboxlauncher/CodexI18n.java).
- [ ] Does not include `build/`, `*.keystore`, or unrelated formatting diffs.
