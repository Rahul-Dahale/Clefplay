<p align="center"><img src="docs/banner.png" alt="Clefplay" width="100%"/></p>

<h1 align="center">Clefplay</h1>
<p align="center"><b>A personal music streaming app for Phone, Android Auto, Wear OS and Android TV.</b><br/>
Upload music from an admin account, then stream it, search it and take it offline on every device.</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%20%7C%20Auto%20%7C%20Wear%20OS%20%7C%20TV-3DDC84?logo=android&logoColor=white"/>
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white"/>
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white"/>
  <img src="https://img.shields.io/badge/Media3-ExoPlayer-F2394B"/>
  <img src="https://img.shields.io/badge/Backend-Supabase-3ECF8E?logo=supabase&logoColor=white"/>
  <img src="https://img.shields.io/github/license/Rahul-Dahale/Clefplay"/>
</p>

---

## ✨ Features

| | |
|---|---|
| 🔐 **Accounts** | Sign up with email and password, confirm the email by tapping the link (the app opens signed in), forgot-password by email |
| 📱 **QR sign-in for TV and watch** | The TV or watch shows a QR code. Scan it with the phone app and it signs in. No typing on the TV |
| ☁️ **Music library** | The admin account uploads songs with cover art, song name, artist, album, genre, language, mood and year |
| 🔎 **Advanced search** | One search box finds songs, artists and albums. Typo tolerant, ignores accents, filters by genre and language, remembers recent searches |
| 🗂 **Categories & filters** | Browse every genre, artist, album and playlist. Filter by genre, language and decade, and sort by newest, title, artist or year |
| 📥 **Online and offline** | Stream online or download songs to listen offline. Offline mode shows and plays only downloads |
| 🎨 **Look and feel** | Dark, light or system theme, a frosted-glass style, soft background designs, and colours taken from the cover of the song that is playing |
| 🎛 **Play on TV or watch** | The phone works as the remote, like Android Auto. Pick a TV or watch in "Play on" and the phone controls it |
| ❤️ **Library** | Liked songs, playlists, recently played, a queue, shuffle, repeat and a sleep timer |
| 🔄 **Syncs everywhere** | Likes, playlists, history and "continue listening" follow the account to every device |
| 🚗 **Android Auto** | Browse the library and play from the car screen |
| ⌚ **Wear OS** | A standalone watch app with its own player |
| 📺 **Android TV** | A TV app you control with the remote |
| 🛠 **Admin tools** | Upload, edit and delete songs from inside the app (admin account only) |

## 🧱 Project layout
```
Clefplay/
├── core/      shared engine: sign-in, QR pairing, remote control, database, search, downloads, playback service, Android Auto browse list
├── app/       the phone app
├── tv/        the Android TV app
├── wear/      the Wear OS app
└── backend/   schema.sql (database and storage) and the approve-pairing Edge Function for Supabase
```

## 🚀 Set up
**Read [`GUIDE.md`](GUIDE.md).** It walks through the free Supabase backend, running each app, uploading music, and testing Android Auto, Wear OS and TV.

Short version:
1. Create a free Supabase project, run `backend/schema.sql`, and deploy the `approve-pairing` function (see the guide).
2. Paste the Supabase project URL and anon key into `core/src/main/java/com/clefplay/core/Config.kt`.
3. Open the folder in Android Studio and run the `app`, `tv` or `wear` configuration.
4. Sign up in the phone app, confirm the email, make the account an admin with one SQL line, and upload the first song.

## ⚠️ Only upload music you have the right to share
Clefplay is a player for personal libraries: music you made, own or have permission to distribute. Do not upload copyrighted songs you do not have rights to.

## 🧩 Built with
Kotlin · Jetpack Compose · Media3 (ExoPlayer and MediaLibraryService) · OkHttp · Coil · Palette · ZXing · Google code scanner · Supabase (Postgres, Auth, Storage, Realtime, Edge Functions)

## 📄 License
MIT. Created by **Rahul Dahale** · [github.com/Rahul-Dahale/Clefplay](https://github.com/Rahul-Dahale/Clefplay)
