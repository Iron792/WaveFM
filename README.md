<div align="center">

# 📻 WaveFM

**A lightweight, ad-free, open-source native Android FM & Online Radio app.**

Built with Kotlin, Jetpack Compose, Material Design 3, and AndroidX Media3 — designed for Indian airwaves, ultra-small APK size, and smooth 60–144Hz performance.

[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat&logo=android&logoColor=white)](https://github.com/iron792/WaveFM/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Material 3](https://img.shields.io/badge/UI-Material%203-6750A4?style=flat)](https://m3.material.io/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg?style=flat)](LICENSE)

[Download Latest APK](https://github.com/iron792/WaveFM/releases/latest) • [Report Bug](https://github.com/iron792/WaveFM/issues) • [Request Feature](https://github.com/iron792/WaveFM/issues)

</div>

---

## ✨ Features

- **Dual Playback Modes (Online & Offline FM)** — Stream live Indian internet radio over Wi-Fi/mobile data, or switch to Offline FM mode using 3.5mm wired earphones as an antenna (with graceful fallback on devices without a native FM chip).
- **All-India & Regional Radio Directory** — Powered by a hybrid directory combining the open-source [Radio Browser API](https://www.radio-browser.info/) with curated Indian & local stations (including Vividh Bharati, Akashvani, Bollywood, Indie, Retro, News, and Bhopal FM/AM channels).
- **State-by-State Regional Selector** — Filter regional radio across all **28 Indian States & 8 Union Territories**, with on-demand state fetching and saved default region.
- **Interactive Frequency Tuner** — Smooth `87.5 – 108.0 MHz` scrubbing with custom tick marks, haptic feedback, and safe handling for AM online stations (e.g., `1593 kHz`).
- **Material Design 3 & Pure AMOLED Black** — Supports Material You Dynamic Color (Android 12+), crisp Light Mode, Dark Mode, True `#000000` AMOLED surfaces, and full Edge-to-Edge system bars.
- **Rich Media3 Playback & Notifications** — Background playback via `MediaSessionService`, HLS (`.m3u8`) stream support, live ICY track metadata, audio focus handling, and dynamically generated Canvas artwork for Android media notifications.
- **Built-in Utilities** — Sleep timer (`15m–60m`) with a 5-second volume fade-out, synced inline volume slider, real-time audio codec/bitrate readout, favorites, and **Custom Stream URL** support.
- **Tiny Footprint & 60–144Hz Smooth** — Zero bloated networking or icon libraries, R8 full-mode shrinking, and recomposition-optimized Jetpack Compose UI.

---

## 📸 Screenshots

| Player (AMOLED) | Light Mode | Radio Directory | Settings & Sleep Timer |
| :---: | :---: | :---: | :---: |
| ![Player Dark](screenshots/player_dark.png) | ![Player Light](screenshots/player_light.png) | ![Directory](screenshots/directory.png) | ![Settings](screenshots/settings.png) |

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material Design 3 |
| **Architecture** | MVVM + Unidirectional Data Flow (`StateFlow`) |
| **Audio Engine** | AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `HLS`) |
| **Networking** | Native `HttpURLConnection` + `org.json` (Zero third-party bloat) |
| **Optimization** | R8 Full Mode, Resource Shrinking, Custom Vector Drawables |
| **CI/CD** | GitHub Actions (Automated Lint, Unit Tests & APK Builds) |

---

## 📥 Installation

### Download APK
1. Go to the [Releases](https://github.com/iron792/WaveFM/releases) page.
2. Download the latest `WaveFM.apk` (`com.ironic7.wavefm`).
3. Install on any device running **Android 7.0 (API 24) or higher**.

### Build from Source
```bash
# Clone the repository
git clone [https://github.com/iron792/WaveFM.git](https://github.com/iron792/WaveFM.git)
cd WaveFM

# Build Debug APK
./gradlew assembleDebug

# Build Minified Release APK
./gradlew assembleRelease
```

---

## 🤝 Contributing

Contributions, station suggestions, and bug reports are always welcome!

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

---

## 📄 License

Distributed under the **MIT License**. See `LICENSE` for more information.

---

<div align="center">

Crafted by **[IRON7](https://iron7.me/)** • [GitHub](https://github.com/iron792) • [Telegram](https://t.me/dev_iron7) • [Buy me a coffee](https://razorpay.me/@iron7)

</div>
