# Clefplay: complete setup guide

Everything below is free. No credit card is needed for the backend.

## Part 1: Create the backend (Supabase, about 10 minutes)
1. Go to **supabase.com**, sign up, and click **New project**. Choose a name, a database password (save it) and a region near you.
2. When the project is ready, open **SQL Editor → New query**, paste the whole of `backend/schema.sql`, and click **Run**. This creates the tables, security rules and the two storage buckets (`music`, `covers`).
3. Keep **Authentication → Sign In / Providers → Email → Confirm email** ON (the default). New accounts must confirm their email before they can log in. Supabase's built-in email sender allows only a few emails an hour, so for more use a custom SMTP sender later.
4. Open **Authentication → URL Configuration**. Set **Site URL** to `clefplay://auth` and add `clefplay://auth` under **Redirect URLs**. The link in the confirmation email then opens the phone app, already signed in.
5. Open **Project Settings → API** and copy two values: the **Project URL** and the **anon public** key.
6. Open `core/src/main/java/com/clefplay/core/Config.kt` and paste them in. The anon key is meant to be public. **Never** put the `service_role` key in the app.
7. Deploy the sign-in helper used by the QR code (needed for TV and watch sign-in). Install the Supabase CLI (`npm install -g supabase`), then in the `backend` folder run `supabase login`, `supabase link --project-ref <project id>` and `supabase functions deploy approve-pairing`. The project id is the part of the Project URL before `.supabase.co`.

## Part 2: Run the phone app
1. Install **Android Studio**. Set **Settings → Build Tools → Gradle → Gradle JDK** to 17 or 21.
2. Open the `Clefplay` folder and let Gradle sync (a few minutes the first time).
3. In the run-configuration drop-down choose **app**, pick your phone or an emulator, and press Run.
4. Tap **Sign up**, enter a name, email and password, then tap the link in the confirmation email. The app opens already signed in. (If the link opens a browser instead, check the Site URL in Part 1, step 4.)

## Part 3: Make yourself the admin and upload music
1. In Supabase open **SQL Editor** and run (use the email you signed up with):
   `update profiles set is_admin = true where email = 'you@example.com';`
2. Close and reopen the app. An **Admin** tab appears.
3. Admin → **Upload**: tap **Choose song** (the app reads the title, artist, album, genre and any embedded cover), add or change the details, optionally **Choose cover**, and tap **Upload song**.
4. Admin → **Manage** lets you edit details or delete songs.
5. Everyone who has an account sees new songs after the next sync (opening the app, or Settings → Sync now).

Free-plan limits (Supabase): 1 GB of file storage, 50 MB per file, 5 GB of downloads a month, and projects pause after a week of no use (open the dashboard and click Restore). 1 GB is roughly 200 songs at normal MP3 quality.

## Part 4: Using the app
- **Search:** type a song, artist or album. Use the Genre and Language chips to narrow results, and the tabs to show only songs, artists or albums.
- **Categories:** with an empty search box you see tiles for every genre. Library → All songs has filters and sorting.
- **Offline:** open a song's ⋮ menu → **Download for offline**. Settings → **Offline mode** shows and plays only downloaded songs.
- **Sync:** likes, playlists, recently played and your last song and position are stored on your account. Log in on another device and tap **Continue listening**.
- **Look:** Settings → **Appearance** chooses System, Dark or Light. **Colours from album art** makes the accent and background follow the cover of the song that is playing.
- **Play on TV or watch:** open a TV or watch that is signed in to the same account. On the player screen tap the cast icon, then choose **TV** or **Watch**. The phone then works as the remote. Choose **This phone** to bring playback back.

## Part 5: Android Auto
1. Install the phone app and sign in.
2. Phone: **Settings → Android Auto**, scroll to **Version**, tap it 10 times, then open the ⋮ menu → **Developer settings** and turn on **Unknown sources**. (Needed because the app is not installed from the Play Store.)
3. Connect to your car (or use the **Desktop Head Unit** from Android Studio's SDK Tools to test at your desk). Clefplay appears with Recently played, Liked songs, Playlists, Genres, All songs and Downloads.

## Part 6: Wear OS (watch)
1. Create a Wear OS emulator in Device Manager, or enable **ADB debugging** on your watch (Developer options) and connect it.
2. Choose the **wear** run configuration and run.
3. Log in on the watch. It shows a QR code. On the phone open **Settings → Scan a TV or watch code** and point the camera at it. To type an email and password instead, tap **Use email** on the watch.
4. Pick Liked songs, Genres or All songs. The watch plays by itself over Bluetooth headphones or its speaker.

## Part 7: Android TV
1. Create an Android TV emulator, or enable Developer options on your TV and connect with `adb connect <TV-IP>:5555`.
2. Choose the **tv** run configuration and run. The TV shows a QR code. Scan it with the phone (**Settings → Scan a TV or watch code**). To type an email and password instead, choose **Use email and password** on the TV.
3. Move with the remote. Home shows Continue listening, Recently played, Recently added and each genre.

## Part 8: Put it on GitHub
1. Create an empty **public** repository named `Clefplay` at github.com/new (leave README, license and .gitignore unchecked).
2. Open a terminal in the project folder and run:
   ```
   git init
   git add .
   git commit -m "Initial commit: Clefplay"
   git branch -M main
   git remote add origin https://github.com/Rahul-Dahale/Clefplay.git
   git push -u origin main
   ```
   If Git says the remote has work you do not have, run `git push -u origin main --force` (only when the repository is new and empty of anything you need).
3. Build the installable files: **Build → Build APK(s)** for each module (`app`, `tv`, `wear`). The files are in `app/build/outputs/apk/debug/`, `tv/build/outputs/apk/debug/` and `wear/build/outputs/apk/debug/`.
4. On GitHub: **Releases → Draft a new release**, tag `v1.0`, attach the three APKs (rename them `Clefplay-phone.apk`, `Clefplay-tv.apk`, `Clefplay-wear.apk`), and publish.
5. Replace the README banner or add screenshots in `docs/` if you like.

## Troubleshooting
| Problem | Fix |
|---|---|
| "Setup needed" on the login screen | Paste your Supabase URL and anon key in `Config.kt`, then rebuild |
| "Confirm your email first" when logging in | Open the link in the confirmation email. On the sign-up screen, tap **Send the email again** if it did not arrive |
| The confirmation link opens a browser, not the app | Set the Site URL and Redirect URLs to `clefplay://auth` (Part 1, step 4), then sign up again |
| The TV or watch QR code does not sign in | Deploy `approve-pairing` (Part 1, step 7), and check that the TV has internet. The code lasts 5 minutes; the TV shows a new one |
| "Play on" shows the TV as "Not open right now" | Open the Clefplay app on the TV and make sure it is signed in to the same account and online |
| Admin tab missing | Run the `update profiles ... is_admin` line, then close and reopen the app |
| Upload fails with a permission error | You are not admin yet, or `schema.sql` did not finish. Run it again |
| No songs after login | Open Settings → Sync now, and check that the admin has uploaded songs |
| Upload fails on a big file | Free plan limit is 50 MB per file |
