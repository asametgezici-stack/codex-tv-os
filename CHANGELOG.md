# Changelog

All notable releases of **CODEX TV OS** are documented here.

## [v7.0] — Spatial Minimal Edition
### Added
- **Zero-Clutter Spatial Home Architecture**: Rebuilt home layout with breathing room, matte dark glass cards, soft left-lit ambient glow synced to the active card color, and clean status header.
- **Persistent Personal Greeting**: User-customizable greeting (`Hello [Name]` / `Merhaba [İsim]`) editable directly from CODEX Settings and persisted across restarts.
- **Shelf Reordering & Visibility Toggles**: Move shelves (`Favorites`, `YouTube Trending`, `USB Media`, `My Platforms`) up/down or hide them via `HomeLayoutStore`.
- **Interactive Wallpaper Album & Phone QR Upload**: Upload personal photos over LAN from a phone browser (`:8787`) or enable ambient cycling backdrops.
- **USB Flash Drive & HDD Media Strip (`UsbMediaScanner`)**: Automatically detects movies, photos, and sideloadable `.apk` files on attached external storage.

### Improved
- **Live Inline YouTube Preview (`YouTubeInlinePreviewHost`)**: Switched to full-HD thumbnails (`maxresdefault` / `hq720`) with a 2-second D-pad dwell trigger, smooth transition into live HTML5 video + audio playback directly inside the card, and instant full-screen handoff to the installed YouTube app (SmartTube / official YouTube) on click.
- **CODEX Boot Splash**: Fast 4-second spatial brand intro on launcher cold start.

## [v6.0] — Bilingual Edition & Spotlight Home
- Full **English & Turkish** instant language switching (`CodexI18n`).
- Top Spotlight showcase bar for quick platform/channel slots.
- Interactive external TV app catalog (`ExternalStoreCatalog`) with direct install flows.

## [v5.0] — Live TV Cinema Hub & Smart Remote
- Integrated HLS IPTV player (`TvPlayerActivity`) with manual/auto quality selection (`HlsQualityResolver`), slide-out channel drawer, and audio track controls.
- Full Settings Drawer (`CodexSettingsOverlay`) with Themes (`ThemePreset`), Wi-Fi manager, Display & Sound toggles, Bluetooth device quick-connect, Storage/Apps manager, and ADB-backed Remote Accessibility service.
- Built-in LAN Web Remote & Phone Uploader (`CodexRemoteService` on port `8787` + offline `QrCodeGenerator`).
