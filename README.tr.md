<div align="center">

[![Build APK](https://github.com/asametgezici-stack/codex-tv-os/actions/workflows/build.yml/badge.svg)](https://github.com/asametgezici-stack/codex-tv-os/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/asametgezici-stack/codex-tv-os?include_prereleases&style=flat-square&color=e5222a)](https://github.com/asametgezici-stack/codex-tv-os/releases)
[![APK Size](https://img.shields.io/badge/APK%20Boyutu-~189%20KB-1f6feb?style=flat-square)](releases/CodexTV-v7.0.apk)
[![Min Android](https://img.shields.io/badge/Android%20TV-7.0%2B%20(API%2024)-3ddc84?style=flat-square)](AndroidManifest.xml)
[![License: MIT](https://img.shields.io/badge/Lisans-MIT-f5a623?style=flat-square)](LICENSE)

# CODEX TV OS

**Xiaomi Mi Box ve Android TV kutuları için sıfırdan saf Java ile yazılmış, reklam ve gereksiz servislerden arındırılmış ultra hafif (`~189 KB`) mekansal başlatıcı (Launcher).**

[🇺🇸 English](README.md) · **🇹🇷 Türkçe** · [📦 APK İndir (v7.0)](releases/CodexTV-v7.0.apk) · [📝 Değişiklik Geçmişi](CHANGELOG.md)

<br>

![CODEX TV OS Canlı Demo](docs/screenshots/demo.gif)

</div>

---

## Neden CODEX TV OS vs Stok Google TV Launcher?

| Özellik | Stok Google TV / Android TV | CODEX TV OS (`v7.0`) |
| :--- | :---: | :---: |
| **APK Boyutu** | 40+ MB (+ arka plan hizmetleri) | **~189 KB** (Gradle yok, bağımlılık yok) |
| **Ana Ekran Reklamları ve Önerilen Spatlar** | Her yerde sponsorlu bannerlar | **Sıfır Reklam**, Sıfır İzleyici (Telemetry) |
| **Soğuk Başlatma ve RAM Kullanımı** | Ağır önbellek ve takılma | **Saf Java 8 View Katmanı**, anlık D-pad tepkisi |
| **Canlı TV (IPTV / HLS)** | Harici uygulama gerektirir | **Dahili HLS Oynatıcı + 187+ Kanal + Kalite Seçici** |
| **YouTube Trendler Önizleme** | Sadece harici YouTube açar | **Full HD Kartlar + 2 sn Üzerinde Durunca Canlı Sesli Önizleme** |
| **Telefon Kontrol & Dosya Gönderimi** | Play Store kumanda uygulaması | **Yerleşik Web Kumanda (`:8787`) + QR Kod ile Fotoğraf/APK Yükleme** |
| **USB Medya & APK Kurulumu** | Dosya yöneticisi gerektirir | **Ana Ekranda Otomatik USB Film / Fotoğraf / APK Şeridi** |
| **Dil ve Özelleştirme** | Kısıtlı yerleşim | **Anlık TR / EN, Şerit Sıralama, Özel Karşılama & Duvar Kağıdı** |

---

## Öne Çıkan Özellikler

### 1. Sıfır Karmaşa, Mekansal Ana Ekran (`v7.0`)
- Seçili uygulamanın marka rengine göre yumuşak **ortam ışığı (ambient glow)** üreten dinamik **Hero Sahnesi**, saat, tarih ve canlı hava durumu (`Open-Meteo`).
- Karşılama metnini kişiselleştirme (`Merhaba Samet`), şerit sırasını yukarı-aşağı değiştirme veya gizleme (`Favoriler`, `YouTube Trendler`, `USB Medya`, `Yayın Platformları`).
- Telefon tarayıcısından QR okutarak özel arka plan fotoğraf albümü yükleme desteği.

### 2. YouTube Trendler — Full HD & 2 sn Sesli Canlı Önizleme
- Yerel YouTube Trend akışını Full HD (`maxresdefault` / `hq720`) kapaklarla getirir.
- D-pad kumanda ile bir kartın üzerinde **2 saniye** beklediğinizde video doğrudan kartın içinde canlı ve sesli olarak başlar; `OK` tuşuna bastığınızda yüklü YouTube uygulamanızda (SmartTube / YouTube) anında tam ekran açılır.

### 3. Dahili CODEX Live TV (IPTV & HLS) Hub
- Kanal listesi, kategori filtresi ve son izlenen takibiyle yerleşik tam ekran TV oynatıcısı (`TvPlayerActivity`).
- Akış çözünürlüğü otomatik veya manuel olarak seçilebilir (`1440p`, `1080p`, `720p`) ve yan çekmece üzerinden kumanda ile hızlı kanal geçişi sunar.

### 4. USB Bellek Medya Tarayıcı & Web Kumanda (`:8787`)
- Takılı USB flash bellek veya harici disklerdeki **filmleri, görselleri ve `.apk` kurulum dosyalarını** doğrudan ana ekrana taşır.
- TV ve telefon aynı Wi-Fi ağındayken ekrandaki **QR kodu okutarak** telefon tarayıcısından canlı yazı yazma, kumanda yönetimi, arka plan fotoğrafı ve `.apk` gönderimi yapılabilir.

---

## Ekran Görüntüleri

<table>
  <tr>
    <td width="50%"><b>Mekansal Ana Ekran</b><br><img src="docs/screenshots/home-spatial.png" alt="Mekansal Ana Ekran"/></td>
    <td width="50%"><b>YouTube 2 sn Canlı Sesli Önizleme</b><br><img src="docs/screenshots/youtube-live-preview.png" alt="YouTube Canlı Önizleme"/></td>
  </tr>
  <tr>
    <td width="50%"><b>CODEX Live TV Kanal Hub</b><br><img src="docs/screenshots/live-tv-hub.png" alt="Live TV Hub"/></td>
    <td width="50%"><b>Slot Düzenleyici ve Açılış Ekranı</b><br><img src="docs/screenshots/slot-picker.png" alt="Slot Düzenleyici"/></td>
  </tr>
</table>

---

## Kurulum Rehberi

### Yöntem 1 — PC Olmadan Doğrudan TV'ye Kurulum (Önerilen)

1. Android TV cihazınıza Play Store'dan **Downloader (by AFTVnews)** veya bir dosya yöneticisi kurun.
2. Şu adresi girip APK dosyasını doğrudan indirin:
   ```text
   https://github.com/asametgezici-stack/codex-tv-os/raw/main/releases/CodexTV-v7.0.apk
   ```
3. Alternatif olarak [Releases](https://github.com/asametgezici-stack/codex-tv-os/releases) sayfasından `CodexTV-v7.0.apk` dosyasını bir **USB belleğe** atıp TV'ye takabilir veya **CODEX Kumanda** üzerinden telefonla gönderebilirsiniz.
4. Bilinmeyen Kaynaklar iznini onaylayıp kurun ve `Home` tuşuna basıp **CODEX TV**'yi varsayılan başlatıcı seçin.

### Yöntem 2 — ADB ile Kurulum & Varsayılan Yapma

```bash
adb connect <TV_IP_ADRESI>:5555
adb install -r releases/CodexTV-v7.0.apk

# (Opsiyonel) Tek seferde varsayılan Ana Ekran başlatıcısı yapmak için:
adb shell cmd package set-home-activity com.custom.miboxlauncher/.MainActivity
```

---

## Gizlilik ve İzin Şeffaflığı

CODEX TV OS **hiçbir analitik, reklam SDK'sı veya üçüncü parti izleme kütüphanesi içermez**. [`AndroidManifest.xml`](AndroidManifest.xml) içindeki izinler yalnızca aşağıdaki yerel TV işlevleri içindir:

| İzin | Kullanım Amacı |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | YouTube Trend akışı, canlı TV oynatma, Open-Meteo hava durumu ve yerel ağ (`:8787`) Web Kumanda sunucusu. |
| `CHANGE_WIFI_STATE`, `ACCESS_FINE_LOCATION` | Ayarlar çekmecesindeki TV Wi-Fi ağ tarama ve bağlanma ekranı (Android API gereksinimi). |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Kumanda / kulaklık / ses cihazlarını hızlı bağlama ve pil yüzdesi gösterimi. |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` | Takılı USB belleklerdeki film/APK dosyalarını listeleme ve telefonla gönderilen duvar kağıtlarını saklama. |
| `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES` | USB üzerinden veya Uygulama Çekmecesi'nden kullanıcı onayıyla APK kurma/kaldırma. |
| `QUERY_ALL_PACKAGES` | Kurulu tüm TV uygulamalarını Favoriler ve Uygulamalar ızgarasında listeleme. |
| `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | TV açılışında (`CodexBootReceiver`) başlatıcıyı ve yerel Web Kumanda servisini (`CodexRemoteService`) hazır tutma. |

---

## Sıfırdan Derleme (Gradle Gerektirmez)

Proje **Android Gradle eklentisi veya üçüncü parti Maven kütüphanesi kullanmaz**. Yalnızca standart Java JDK (`--release 8`) ve Android SDK Build-Tools (`aapt2`, `d8`, `zipalign`, `apksigner`) yeterlidir:

```powershell
# Windows (PowerShell): derle ve bağlı ADB cihazına otomatik kur
.\build.ps1

# Sadece APK üret (build/CodexTV.apk)
.\build.ps1 -NoInstall
```

Linux üzerinde otomatik derleme adımları için [`.github/workflows/build.yml`](.github/workflows/build.yml) dosyasına bakabilirsiniz.

---

## Katkıda Bulunma ve Lisans

Hata bildirimleri, özellik önerileri ve Pull Request'ler için [`CONTRIBUTING.md`](CONTRIBUTING.md) dosyasını inceleyebilirsiniz. Bu proje [MIT Lisansı](LICENSE) ile lisanslanmıştır.
