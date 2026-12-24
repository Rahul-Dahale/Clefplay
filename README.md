<div align="center">

<img src="docs/banner.svg" alt="Clefplay: music for Android phone, Android Auto and Android TV" width="100%"/>

# 🎵 Clefplay

**A music streaming app for Android phones, Android Auto and Android TV.**

[![Platform](https://img.shields.io/badge/platform-Android%20%7C%20Auto%20%7C%20TV-3DDC84?logo=android&logoColor=white)](#-download)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)](#-tech-stack)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#-tech-stack)
[![Media3](https://img.shields.io/badge/Media3-ExoPlayer-F2394B)](#-tech-stack)
[![Build APK](https://github.com/Rahul-Dahale/Clefplay/actions/workflows/build.yml/badge.svg)](https://github.com/Rahul-Dahale/Clefplay/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-MIT-orange)](LICENSE)

[![Download Mobile App](https://img.shields.io/badge/⬇️%20Mobile%20App-Download%20APK-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Rahul-Dahale/Clefplay/releases/download/v0.0.1/Clefplay.apk)
[![Download Android TV App](https://img.shields.io/badge/⬇️%20Android%20TV%20App-Download%20APK-FF6F00?style=for-the-badge&logo=androidtv&logoColor=white)](https://github.com/Rahul-Dahale/Clefplay/releases/download/v0.0.1/Clefplay_tv.apk)

<img src="docs/demo.gif" alt="Animated preview: scrolling Home, then the player" width="260"/>

</div>

<img src="docs/divider.svg" alt="" width="100%"/>

## ✨ About

**Clefplay** is a native Kotlin music app built with **Jetpack Compose** and **Media3**, with a frosted-glass interface and colours that follow the current cover art.

There is **no account, server or database**. Music comes from YouTube Music directly on your device through [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), and lyrics come from [LRCLIB](https://lrclib.net). Your likes, playlists and history stay on the device.

## 🌟 Features

- **🏠 Home that learns:** Mixes and "More from" shelves built from what you play and like, new releases by your top artists, and mood filters.
- **🔎 Search:** Find songs, artists and albums, with suggestions and recent searches.
- **🎤 Lyrics:** Lyrics that follow the song, when LRCLIB has them.
- **❤️ Library:** Liked songs, playlists, recently played, queue, shuffle, repeat and a sleep timer.
- **📥 Downloads:** Save songs on your phone for offline listening.
- **🎨 Look:** Dark, light or system theme, with optional cover art colours.
- **🚗 Android Auto:** Browse and control playback from the car screen.
- **📺 Android TV:** A remote-friendly layout with its own full-screen player.

<img src="docs/divider.svg" alt="" width="100%"/>

## 📱 Phone

<table align="center"><tr>
<td align="center"><img src="docs/screenshots/phone-home.png" alt="Home" width="240"/><br/><sub>Home</sub></td>
<td align="center"><img src="docs/screenshots/phone-player.png" alt="Now playing" width="240"/><br/><sub>Now playing</sub></td>
<td align="center"><img src="docs/screenshots/phone-search.png" alt="Search" width="240"/><br/><sub>Search</sub></td>
</tr></table>

<table align="center"><tr>
<td align="center"><img src="docs/screenshots/phone-library.png" alt="Library" width="240"/><br/><sub>Library</sub></td>
<td align="center"><img src="docs/screenshots/phone-home-light.png" alt="Light theme" width="240"/><br/><sub>Light theme</sub></td>
</tr></table>

## 📺 Android TV

<img src="docs/screenshots/tv-home.png" alt="TV home" width="100%"/>

<table align="center"><tr>
<td align="center"><img src="docs/screenshots/tv-player.png" alt="Now playing" width="420"/><br/><sub>Now playing</sub></td>
<td align="center"><img src="docs/screenshots/tv-library.png" alt="Library" width="420"/><br/><sub>Library</sub></td>
</tr></table>

<sub>These images are interface previews drawn from the app’s layouts, with made-up songs and cover art. They are not device captures.</sub>

<img src="docs/divider.svg" alt="" width="100%"/>

## ⬇️ Download

Get the APKs from the [Releases page](https://github.com/Rahul-Dahale/Clefplay/releases/latest).

| Device | File | Install |
|---|---|---|
| Phone and Android Auto | `Clefplay.apk` | Open the file and allow installs from that source |
| Android TV | `Clefplay_Tv.apk` | `adb install Clefplay_Tv.apk` |

For Android Auto with a sideloaded APK, turn on **Unknown sources** in Android Auto’s developer settings.

## 🚀 How to use

1. Install the app and open it. There is nothing to sign up for.
2. Pick a song from Home or Search.
3. Tap the heart to like it, or open the **⋮** menu to queue, download or add it to a playlist.

<img src="docs/divider.svg" alt="" width="100%"/>


| Folder | What it is |
|---|---|
| `core` | Playback service, music source, library, theme and shared screen parts |
| `app` | Phone app |
| `tv` | Android TV app |

To find new releases, the app sends your top artists’ names to Apple’s iTunes Search, which also supplies the release artwork.

## 🛠️ Tech stack

- **UI and language:** Kotlin, Jetpack Compose, Material 3, Haze (glass blur)
- **Playback:** Media3 (ExoPlayer and `MediaLibraryService`)
- **Networking and images:** OkHttp, Coil, Palette
- **Sources:** NewPipeExtractor, LRCLIB, iTunes Search

## 📄 License

The original **Clefplay** code is MIT (see [LICENSE](LICENSE)). NewPipeExtractor is GPL v3, so an APK you share is covered by the GPL v3: share the source code with it (see [LICENSE-GPLv3](LICENSE-GPLv3)).

> **Note:** YouTube’s terms do not allow third-party players. Clefplay is a personal project and is not affiliated with YouTube or Google.
