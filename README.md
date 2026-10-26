# Kurumi

Personal Netflix/Jellyfin-style media streaming app for movies, TV shows, anime, and cartoons stored in Google Drive (`My Drive/Kurumi`). Serverless — the app talks directly to the Google Drive REST v3 API (`drive.readonly`), TMDB, AniList, and public metadata fallbacks.

- First-time setup (Google Cloud, OAuth, TMDB): see [SETUP.md](SETUP.md)
- Status & completed phases: see [PROGRESS.md](PROGRESS.md)

## Modules
| Module | Description |
|---|---|
| `:core` | Pure Kotlin/JVM: models, `FilenameParser`, Ktor `DriveApi` + `DriveCallExecutor` (401 refresh, exponential backoff, quota fast-fail), `MetadataService` (TMDB + AniList + keyless IMDb/Wikipedia/TVMaze fallbacks), `LibraryRepository`, and shared ViewModels. |
| `:app` | Android (`minSdk 26`, `targetSdk 35`): Jetpack Compose UI (`HomeScreen`, `LibraryGridScreen`, `DetailsScreen`, `BrowserScreen`, `SettingsScreen`, `PlayerScreen`), Room database, Google Play services `AuthorizationClient`, Media3 ExoPlayer + `DriveDataSource`. |
| `:desktop` | Windows Desktop (`Compose Multiplatform for Desktop` + `vlcj` libVLC + loopback HTTP Range Drive proxy + JSON persistence), reusing `:core`. |

## Build & Run
```powershell
copy local.properties.example local.properties   # optional: set tmdb.readToken
.\gradlew.bat :core:test :desktop:test           # run all unit tests
.\gradlew.bat :app:installDebug                  # install debug APK on USB-connected Android phone
.\gradlew.bat :app:assembleRelease               # build R8-minified release APK in app\build\outputs\apk\release
.\gradlew.bat :desktop:run                       # launch Windows Desktop app
```
