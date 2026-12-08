<div align="center">

[![Build APK](https://github.com/asametgezici-stack/codex-tv-os/actions/workflows/build.yml/badge.svg)](https://github.com/asametgezici-stack/codex-tv-os/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/asametgezici-stack/codex-tv-os?include_prereleases&style=flat-square&color=e5222a)](https://github.com/asametgezici-stack/codex-tv-os/releases)
[![APK Size](https://img.shields.io/badge/APK%20Size-~189%20KB-1f6feb?style=flat-square)](releases/CodexTV-v7.0.apk)
[![Min Android](https://img.shields.io/badge/Android%20TV-7.0%2B%20(API%2024)-3ddc84?style=flat-square)](AndroidManifest.xml)
[![License: MIT](https://img.shields.io/badge/License-MIT-f5a623?style=flat-square)](LICENSE)

# CODEX TV OS

**An ultra-lightweight (`~189 KB`), zero-bloat spatial launcher for Xiaomi Mi Box & Android TV — built in pure Java 8 with no Gradle, no ads, and instant D-pad responsiveness.**

**🇺🇸 English** · [🇹🇷 Türkçe](README.tr.md) · [📦 Download APK (v7.0)](releases/CodexTV-v7.0.apk) · [📝 Changelog](CHANGELOG.md) · [🤝 Contributing](CONTRIBUTING.md)

<br>

![CODEX TV OS Live Demo](docs/screenshots/demo.gif)

</div>

---

## Why CODEX TV vs Stock Google TV?

| Feature | Stock Google TV / Android TV | CODEX TV OS (`v7.0`) |
| :--- | :---: | :---: |
| **APK Footprint** | 40+ MB + heavy background services | **~189 KB** (Zero Gradle, zero third-party deps) |
| **Home Screen Ads & Promos** | Sponsored banners & recommendation bloat | **Zero Ads**, Zero Telemetry, 100% Local |
| **Cold Boot & Memory Usage** | Sluggish on 2 GB RAM TV boxes | **Pure Java Views**, crisp 60 fps D-pad focus |
| **Live TV (IPTV / HLS)** | Requires external apps | **Built-in HLS Player + 187 Channels + Quality Picker** |
| **YouTube Trending Previews** | Static thumbnails only | **Full-HD Cards + 2s Dwell Inline Video & Audio** |
| **Phone Keyboard & File Push** | Separate companion app needed | **Built-in Web Remote (`:8787`) + QR Wallpaper/APK Upload** |
| **USB Drive Movies & APKs** | Separate file explorer required | **Native Home Shelf for USB Videos, Images & APKs** |
| **Custom Layout & Language** | Rigid rows & locked widgets | **Reorderable Shelves, Custom Greeting, Live TR / EN Switch** |

---

## Core Capabilities

### 1. Spatial Minimal Home Architecture (`v7.0`)
- Dynamic **Hero Stage** that shifts ambient matte lighting to match the focused app or platform brand palette alongside live clock, date, and Open-Meteo weather.
- Reorder (`Move Up` / `Move Down`) or toggle home shelves (`Favorites`, `YouTube Trending`, `USB Media`, `My Platforms`) via `HomeLayoutStore`.
- Persistent personal greeting (`Hello [Name]` / `Merhaba [İsim]`) and phone-uploaded custom background photo album (`WallpaperAlbumStore`).

### 2. YouTube Trending — Full-HD & 2s Inline Live Preview
- Fetches regional trending feeds with sharp `maxresdefault` / `hq720` thumbnails (`YouTubeTrendingFetcher`).
- **2-Second Dwell Playback**: Pausing D-pad focus on a video card plays an unmuted preview right inside the card (`YouTubeInlinePreviewHost`), while pressing **OK** hands off cleanly to your installed YouTube client (SmartTube or official YouTube).

### 3. Integrated CODEX Live TV Cinema Hub (`TvPlayerActivity`)
- Built-in fullscreen HLS/IPTV TV hub (`LiveTvRepository`) with category filtering, slide-out D-pad channel switcher, last-watched highlight, and adaptive or manual resolution lock (`1440p`, `1080p`, `720p` via `HlsQualityResolver`).

### 4. USB Storage Strip & Local Web Remote (`:8787`)
- Automatically scans attached USB drives and external storage for playable **movies, photos, and sideloadable `.apk` files** (`UsbMediaScanner`).
- Scan the on-screen offline QR code (`QrCodeGenerator`) from any phone browser on the same Wi-Fi to type on the TV, send D-pad commands, upload custom wallpapers, or push APK installers via `CodexRemoteService`.

---

## Screenshots

<table>
  <tr>
    <td width="50%"><b>Spatial Minimal Home Screen</b><br><img src="docs/screenshots/home-spatial.png" alt="Spatial Home Screen"/></td>
    <td width="50%"><b>YouTube 2s Inline Live Video & Audio Preview</b><br><img src="docs/screenshots/youtube-live-preview.png" alt="YouTube Inline Preview"/></td>
  </tr>
  <tr>
    <td width="50%"><b>CODEX Live TV Cinema Hub</b><br><img src="docs/screenshots/live-tv-hub.png" alt="Live TV Hub"/></td>
    <td width="50%"><b>Customizable Slot Picker & Spatial Boot Intro</b><br><img src="docs/screenshots/slot-picker.png" alt="Slot Picker"/></td>
  </tr>
</table>

<details>
<summary>View CODEX Boot Splash screenshot</summary>
<br>
<img src="docs/screenshots/boot-splash.png" alt="CODEX Boot Splash" width="75%"/>
</details>

---

## Quick Installation

### Option 1 — Install Directly on Your TV (No PC Required)

1. Install **Downloader (by AFTVnews)** or any Android TV file manager from Google Play Store.
2. Enter this direct download URL inside Downloader:
   ```text
   https://github.com/asametgezici-stack/codex-tv-os/raw/main/releases/CodexTV-v7.0.apk
   ```
3. Alternatively, download `CodexTV-v7.0.apk` from [Releases](https://github.com/asametgezici-stack/codex-tv-os/releases) onto a **USB drive**, install it from the TV file manager, allow *Install unknown apps*, and press **Home** to select **CODEX TV**.

### Option 2 — Install & Set Default Launcher via ADB

```bash
adb connect <TV_IP_ADDRESS>:5555
adb install -r releases/CodexTV-v7.0.apk

# (Optional) Set CODEX TV as the default Home launcher:
adb shell cmd package set-home-activity com.custom.miboxlauncher/.MainActivity
```

---

## Privacy & Permissions Transparency

CODEX TV OS has **no analytics SDKs, no ads, and no telemetry**. Every permission requested in [`AndroidManifest.xml`](AndroidManifest.xml) maps directly to a local TV capability:

| Permission | Purpose |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Regional YouTube Trending feed, HLS Live TV streaming, Open-Meteo weather, and local LAN (`:8787`) Web Remote server. |
| `CHANGE_WIFI_STATE`, `ACCESS_FINE_LOCATION` | Built-in Wi-Fi scanner & network selector inside CODEX Settings (Android API requirement for Wi-Fi scan results). |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Fast Bluetooth headphone / speaker / remote pairing and battery indicator in the Settings & top bar. |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` | Scanning attached USB drives for videos, photos, and `.apk` files + storing phone-uploaded custom wallpapers. |
| `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES` | Installing `.apk` packages from USB/Phone upload or uninstalling apps with user confirmation. |
| `QUERY_ALL_PACKAGES` | Listing all installed Android TV & sideloaded apps cleanly in the App Drawer and Favorites shelves. |
| `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | Restoring the custom launcher on cold boot (`CodexBootReceiver`) and keeping the local Web Remote (`CodexRemoteService`) reachable. |

---

## Architecture (Zero-Gradle Pure Java 8)

Built directly against Android SDK Platform 34 (`minSdkVersion 24`) across **30 lean Java classes** with zero external JARs or Gradle overhead:

| Component | Key Classes | Role |
| :--- | :--- | :--- |
| **Home & Spatial UI** | `MainActivity`, `AmbientBackgroundView`, `SpotlightCardView`, `AppCardView` | Dynamic ambient hero UI, greeting, weather, and customizable spatial shelves. |
| **Inline Video & Live TV** | `YouTubeInlinePreviewHost`, `YouTubeTrendingFetcher`, `TvPlayerActivity`, `LiveTvRepository`, `HlsQualityResolver` | Full-HD YouTube preview engine & fullscreen HLS Live TV hub. |
| **Settings & Localization** | `CodexSettingsOverlay`, `ThemePreset`, `CodexI18n`, `HomeLayoutStore`, `WallpaperAlbumStore` | Live EN/TR localization, themes, shelf reordering, personal greeting, and wallpaper album. |
| **USB & Local Remote** | `UsbMediaScanner`, `CodexRemoteService`, `RemoteWebAssets`, `QrCodeGenerator`, `CodexRemoteAccessibilityService` | Auto-scanning USB storage and serving a zero-dependency phone web remote on `:8787`. |

---

## Build from Source

Compile cleanly in ~5 seconds using only **JDK 17+** (targeting `--release 8`) and standard **Android SDK Build-Tools**:

```powershell
# Windows (PowerShell): compile & install to connected ADB device
.\build.ps1

# Compile APK only -> build/CodexTV.apk
.\build.ps1 -NoInstall
```

For automated Linux builds (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`) and tag-triggered releases, see [`.github/workflows/build.yml`](.github/workflows/build.yml).

---

## Contributing & License

Pull requests, hardware compatibility reports, and feature ideas are welcome! See [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a PR.
Released under the [MIT License](LICENSE).
