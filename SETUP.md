# Kurumi – one-time setup

Everything here is free. Do it once; takes ~15 minutes.

## 0. Your media folder
Kurumi reads **`My Drive/Kurumi`** (on your PC: `G:\My Drive\Kurumi`). Recommended layout (Phase 2 will
let you assign each subfolder a type):

```
G:\My Drive\Kurumi\
  Movies\      Movie.Name.2019.1080p.BluRay.x265-GRP.mkv
  TV Shows\    Show Name\Season 01\Show.Name.S01E01.mkv
  Anime\       [SubsPlease] Frieren - 05 (1080p).mkv
  Cartoons\
```
The root name can be changed with `kurumi.driveRootFolder` in `local.properties`.

## 1. Google Cloud project + Drive API
1. Open <https://console.cloud.google.com/> and sign in with the **same Google account that owns the Drive**.
2. Top bar → project picker → **New project** → Name: `Kurumi` → **Create**. Make sure it's selected.
3. Left menu ☰ → **APIs & Services → Library** → search **Google Drive API** → open it → **Enable**.

## 2. OAuth consent screen (Google Auth Platform)
1. ☰ → **APIs & Services → OAuth consent screen** (opens *Google Auth Platform*) → **Get started**.
2. **App information**: App name `Kurumi`, User support email = your email → Next.
3. **Audience**: **External** → Next.
4. **Contact information**: your email → Next → tick the policy box → **Create**.
5. Left menu **Data Access** → **Add or remove scopes** → in the filter type `drive.readonly` → tick
   `.../auth/drive.readonly` → **Update** → **Save**.
6. Left menu **Audience** → under *Publishing status* click **Publish app** → **Confirm**.
   Status must read **In production**.
   > In *Testing* mode Google expires your grant after 7 days and you'd have to sign in again weekly.
   > In production but unverified, you'll see "Google hasn't verified this app" once at sign-in:
   > tap **Advanced → Go to Kurumi (unsafe)**. That's expected for a personal app (limit: 100 users).

## 3. Android OAuth client (package + SHA-1)
1. Get your signing SHA-1. In the project folder run:
   ```powershell
   .\gradlew.bat :app:signingReport
   ```
   Copy the `SHA1:` line under `Variant: debug` (release uses the same debug key for now).
2. Google Auth Platform → **Clients** → **Create client**.
3. Application type **Android**, Name `Kurumi Android`, Package name **`app.kurumi`**, SHA-1 = the value from step 1 → **Create**.
4. Nothing to copy into the app: Android OAuth clients are matched by package name + SHA-1, so no client ID
   lives in the code. (If you ever build on another PC, add that PC's SHA-1 as another Android client.)

## 4. TMDB key (needed from Phase 3)
1. Create an account at <https://www.themoviedb.org/signup> and verify the email.
2. Avatar → **Settings → API** (<https://www.themoviedb.org/settings/api>) → **Create** → **Developer** → accept terms.
3. Fill the form (Type: *Personal*, URL: `http://localhost`, short description "personal media app") → Submit.
4. Copy the **API Read Access Token** (the long `eyJ...` one) into `local.properties`:
   ```
   tmdb.readToken=eyJ...
   ```
   `local.properties` is git-ignored; never commit it.

## 5. Build tools
- **Android Studio** (recommended, free): <https://developer.android.com/studio> → open the `Kurumi` folder.
- Or command line: JDK 17 + Android SDK (already installed at `%LOCALAPPDATA%\Android\Sdk`).
- Phone: Settings → About phone → tap *Build number* 7× → Developer options → **USB debugging** on.

## Movie downloads on Windows

Kurumi Desktop can request a movie from your local Radarr installation by IMDb ID. In Radarr, configure your own indexers and download client and enable completed download handling; only download content you have the rights to. Set the Radarr movie root to a Google Drive for desktop synced folder and add that same folder as a Movies section in Kurumi. Keep the torrent client's incomplete and completed download directories outside the synced library so Radarr imports only completed movies.

In Windows user environment variables, set `KURUMI_RADARR_API_KEY` to the key in Radarr Settings → General. Set `KURUMI_RADARR_PROFILE` to your exact Radarr quality profile name if multiple profiles exist. If multiple movie roots exist, set `KURUMI_RADARR_ROOT` to the exact synced root path shown in Radarr. Optionally set `KURUMI_RADARR_URL` if Radarr is not at http://localhost:7878. Restart Kurumi after changing these settings.

Open a movie in the desktop IMDb catalog and click Download. Follow the transfer on the movie page or in Downloads on the home screen. Kurumi displays the transferred and remaining sizes and the ETA when reported. Keep the PC and background services running until Google Drive finishes syncing. Refresh the Movies section in Kurumi and open the movie to play. A search can finish without an eligible release. Movies already managed by Radarr retain their configured destination.
