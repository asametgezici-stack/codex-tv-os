<div align="center">

# CODEX TV OS

**A lightweight (~189 KB), zero-dependency native Android TV OS & spatial launcher crafted for Xiaomi Mi Box S and Android TV hardware.**

*Zero ads • Pure dark-glass spatial UI • Self-contained Settings • Live TV (1080p/1440p) • Inline YouTube previews • Phone QR Remote & Photo Wallpaper Album • USB Media & APK Rail*

[![Android Min SDK](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--34)-34D399?style=flat-square)](AndroidManifest.xml)
[![Language](https://img.shields.io/badge/Java-Pure%20Android%20SDK-E05A2B?style=flat-square)](src/com/custom/miboxlauncher/MainActivity.java)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[English](#-features) • [Türkçe Kılavuz](#-türkçe-kullanım-kılavuzu) • [Download & Install](#-download--install) • [Build from Source](#-build-from-source)

</div>

---

## Screenshots

| Spatial Cinema Home (`v7.0`) | YouTube Trending + 2s Inline Audio Preview |
| :---: | :---: |
| ![CODEX TV Home](docs/screenshots/home-spatial.png) | ![YouTube Inline Preview](docs/screenshots/youtube-live-preview.png) |

| Localized Live TV Hub (`1440p / 1080p`) | Customizable Slot Picker | 7s Boot Splash (`MIBOX4` / Android TV) |
| :---: | :---: | :---: |
| ![Live TV Hub](docs/screenshots/live-tv-hub.png) | ![Slot Picker](docs/screenshots/slot-picker.png) | ![Boot Splash](docs/screenshots/boot-splash.png) |

---

## Features

- **Atelier Spatial Home UI (`MainActivity.java`, `ThemePreset.java`, `SpotlightCardView.java`)**:
  - Clean matte obsidian dark-glass cards with luminous rim focus (`2dp`), zero bloated Android TV banner ads, 5 studio color palettes (`Mat Grafit`, `Sıcak Ceviz`, `Leica Mono`, `Koyu Arduvaz`, `Sinema Tonu`), and configurable vertical rail order.
  - Personal greeting badge (`Merhaba [Name]`) configurable in Settings or from your phone browser.
- **YouTube Trending Rail + 2-Second Inline Video & Audio Preview (`YouTubeTrendingFetcher.java`, `YouTubeInlinePreviewHost.java`)**:
  - Fetches region-aware official YouTube Atom RSS feeds with Full-HD (`maxresdefault` / `hq720`) cover decoding.
  - Dwelling on a trending video card for **2 seconds** starts an inline muted pre-buffered HTML5 video player inside that card window and unmutes audio automatically; pressing **OK / Enter** opens the video full-screen in the YouTube TV app.
- **CODEX Live TV Hub & Quality Switcher (`LiveTvRepository.java`, `TvPlayerActivity.java`, `HlsQualityResolver.java`)**:
  - Region-matched live broadcast channels (auto-selected from active language/country: TR, AZ, DE, UK, US, FR, IT, ES, NL, etc.) with HLS variant quality lock & live manual switching (**1440p / 1080p / Auto**).
- **Custom Assignable Showcases (`HomeShowcaseStore.java`)**:
  - Dedicated **Streaming Platforms** row (Netflix, Apple TV, HBO Max, Prime Video, PuhuTV, TOD, TV+, ...) and **Personal Custom Spaces** where empty slots or existing cards can be filled, swapped, reordered left/right, or removed using any installed TV or mobile app.
- **Phone QR Remote, Touchpad, Wallpaper Album & APK Installer (`CodexRemoteService.java`, `RemoteWebAssets.java`, `WallpaperAlbumStore.java`)**:
  - Built-in local Wi-Fi web server on port `8787` (accessible via QR code from any phone on the same LAN — no phone app required).
  - Control D-pad, mouse touchpad, media/volume, keyboard typing, launch apps, set your personal greeting name, upload `.apk` files straight to Mi Box (`ApkContentProvider.java`), or upload custom **Photo Wallpapers / Slideshow Albums** overlaid beneath a configurable dark readability scrim (`AmbientBackgroundView.java`).
- **USB Flash / External Drive Auto-Rail (`UsbMediaScanner.java`)**:
  - Automatically appears on Home whenever a removable USB flash drive or external disk is mounted, listing playable movies/videos, audio, photos (long-press OK to import into Wallpaper Album), and sideloadable `.apk` files.
- **100% Self-Contained Control Center (`CodexSettingsOverlay.java`)**:
  - 6-tab native TV settings overlay (Appearance & Home Rail Order, Wi-Fi Scan & Connect, Audio & Display, Bluetooth Pair/Unpair, Installed Apps Manager, System & Storage Diagnostics) that never kicks you back into stock Android Settings.
- **7-Second Architectural Boot Splash (`CodexBootSplashView.java`, `CodexBootReceiver.java`)**:
  - Cold-start animated hardware boot splash (`MIBOX4` / Android model readout) with instant skip via `OK` / `Back`.
- **7 Languages (`CodexI18n.java`)**:
  - Automatic or manual switching across Turkish, English, German, French, Spanish, Russian, and Azerbaijani.

---

## Download & Install

### Option 1: Install Ready-Made APK (Recommended)
1. **Direct Download:** [**Download CodexTV-v7.0.apk (`189 KB`)**](releases/CodexTV-v7.0.apk) (or via [**GitHub Releases**](https://github.com/asametgezici-stack/codex-tv-os/releases))
2. Transfer & install on your Android TV / Mi Box via ADB, USB flash drive, or any file manager:

```powershell
# Connect over Wi-Fi ADB (replace with your TV's IP address from TV Settings -> About -> Status)
adb connect <TV_IP>:5555

# Install APK
adb install -r CodexTV-v7.0.apk

# Grant storage & accessibility helper permissions (optional, enables USB media scanning & remote touchpad/typing)
adb shell pm grant com.custom.miboxlauncher android.permission.READ_EXTERNAL_STORAGE
adb shell pm grant com.custom.miboxlauncher android.permission.WRITE_EXTERNAL_STORAGE

# Set CODEX TV as the persistent default Home launcher
adb shell cmd package set-home-activity com.custom.miboxlauncher/.MainActivity
```

> **Restore stock Google/Android TV launcher anytime:**
> ```powershell
> adb shell cmd package set-home-activity com.google.android.tvlauncher/.MainActivity
> ```

---

## Build from Source

No Gradle or heavy Android Studio project wrapper required — compiles cleanly in ~5 seconds using standard Android SDK build tools (`javac`, `aapt2`, `d8`, `zipalign`, `apksigner`):

### Prerequisites
- Windows PowerShell + **Android SDK** (`ANDROID_HOME` or `%LOCALAPPDATA%\Android\Sdk` with `platforms/android-34+` and `build-tools/34+`)
- **JDK 8+** (Android Studio JBR or `JAVA_HOME`)

### Commands
```powershell
git clone https://github.com/asametgezici-stack/codex-tv-os.git
cd codex-tv-os

# Build signed APK only -> outputs to build\CodexTV.apk
.\build.ps1 -NoInstall

# Build and install directly to a connected ADB Android TV device
.\build.ps1 -Device <TV_IP>:5555
```

---

## Architecture

Everything is implemented cleanly in **30 pure Java classes** (~189 KB APK) without third-party runtime dependencies:

| Component | Responsibility |
| :--- | :--- |
| [MainActivity.java](src/com/custom/miboxlauncher/MainActivity.java) | Spatial Home shelves, focus-trapped overlays, YouTube/USB/Platform/LiveTV rails |
| [CodexSettingsOverlay.java](src/com/custom/miboxlauncher/CodexSettingsOverlay.java) | 6-tab self-contained system control center + rail up/down reorder UI |
| [YouTubeTrendingFetcher.java](src/com/custom/miboxlauncher/YouTubeTrendingFetcher.java) & [YouTubeInlinePreviewHost.java](src/com/custom/miboxlauncher/YouTubeInlinePreviewHost.java) | Regional Atom RSS feeds, Full-HD `LruCache` thumbnails, cached 2s inline video preview |
| [LiveTvRepository.java](src/com/custom/miboxlauncher/LiveTvRepository.java) & [TvPlayerActivity.java](src/com/custom/miboxlauncher/TvPlayerActivity.java) | Localized live channel directory + HLS quality resolver & player |
| [CodexRemoteService.java](src/com/custom/miboxlauncher/CodexRemoteService.java) & [RemoteWebAssets.java](src/com/custom/miboxlauncher/RemoteWebAssets.java) | Embedded port `8787` phone remote, touchpad, APK uploader & wallpaper album API |
| [WallpaperAlbumStore.java](src/com/custom/miboxlauncher/WallpaperAlbumStore.java) & [AmbientBackgroundView.java](src/com/custom/miboxlauncher/AmbientBackgroundView.java) | Custom photo wallpapers, crossfade slideshow & dark cinema scrim |
| [UsbMediaScanner.java](src/com/custom/miboxlauncher/UsbMediaScanner.java) & [ApkContentProvider.java](src/com/custom/miboxlauncher/ApkContentProvider.java) | Hot-plug USB drive scanner (video/audio/photo/APK) + Android 9+ URI provider |
| [HomeLayoutStore.java](src/com/custom/miboxlauncher/HomeLayoutStore.java) & [HomeShowcaseStore.java](src/com/custom/miboxlauncher/HomeShowcaseStore.java) | Persisted Home rail order, greeting profile & customizable app slots |

---

## Türkçe Kullanım Kılavuzu

**CODEX TV OS**, Xiaomi Mi Box S ve Android TV cihazlar için reklamdan tamamen arındırılmış, hafif (~189 KB), sıfırdan tasarlanmış özgün bir TV arayüzü ve kontrol merkezidir.

### Öne Çıkanlar
- **Sade Karanlık Cam Tasarım (`v7.0`)**: Göz yormayan karanlık cam kartlar, odaklandığınız öğeyi öne çıkaran ince çerçeve vurgusu, 5 farklı renk teması ve açılışta kişisel karşılama (`Merhaba [İsim]`).
- **YouTube Trendler + 2 Saniyede Sesli Kart Ön İzleme**: Bölgenize uygun gerçek trend videoları Full HD kapaklarla listeler. Bir kartın üzerinde 2 saniye durduğunuzda videoyu sesli olarak aynı pencere içinde ön izler; `OK` tuşuna bastığınızda YouTube TV uygulamasında tam ekran açar.
- **CODEX Live TV (1440p / 1080p Kalite Kilidi)**: Seçili dil/bölgeye göre (TR, AZ, DE, UK, US, FR vb.) yerel kanalları doğrudan ana ekrana ve tam ekran TV merkezine taşır.
- **Özelleştirilebilir Platform & Kişisel Alanlar**: Yayın Platformları (Netflix, Apple TV, HBO Max, Prime Video, PuhuTV, TOD, TV+) ve Kişisel Kutular bölümündeki slotlara **Uzun OK / Menü** veya **`+ Kutu Ekle`** üzerinden cihazınızdaki herhangi bir uygulamayı yerleştirebilir, sağa-sola taşıyabilirsiniz.
- **USB Medya & APK Algılama**: Mi Box'a USB bellek veya harici disk taktığınız anda ana ekranda otomatik olarak **USB Medya & Dosyalar** şeridi belirir; filmleri açabilir, `.apk` kurabilir veya USB'deki bir fotoğrafa Uzun OK basarak arka plan albümüne ekleyebilirsiniz.
- **Telefon Kumandası (QR) & Fotoğraf Duvar Kağıdı Albümü**: Üst menüden **Kumanda**'yı açıp telefon kamerasıyla karekodu okutun; aynı Wi-Fi üzerinden uygulama kurmadan dokunmatik fare, klavye, doğrudan `.apk` gönderme ve telefon galerinizden TV arka planı / slayt fotoğraf albümü yükleme özelliklerini kullanın.
- **Ana Ekran Şerit Sıralaması & %100 Yerleşik Ayarlar**: **Ayarlar → Görünüm** menüsünden ana ekran satırlarını `▲ Yukarı / ▼ Aşağı` taşıyabilir, istemediklerinizi gizleyebilir; Wi-Fi, Bluetooth eşleştirme, ses/ekran ve uygulama yönetimini cihazın klasik ayarlarına hiç çıkmadan yapabilirsiniz.

### Kurulum
1. Hazır imzalı APK dosyasını doğrudan indirin: [**CodexTV-v7.0.apk İndir (`189 KB`)**](releases/CodexTV-v7.0.apk) (veya [**Releases**](https://github.com/asametgezici-stack/codex-tv-os/releases)) — ardından cihazınıza kurun (`adb install -r CodexTV-v7.0.apk`, USB bellek veya yerleşik telefon yükleme ekranı üzerinden).
2. Varsayılan ana ekran (Home) yapmak için:
   ```powershell
   adb shell cmd package set-home-activity com.custom.miboxlauncher/.MainActivity
   ```

---

<div align="center">
<sub>Crafted with zero third-party telemetry or ads • Released under the <a href="LICENSE">MIT License</a></sub>
</div>
