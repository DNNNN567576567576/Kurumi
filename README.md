# Kurumi

Personal Netflix-style player for movies, TV shows, anime and cartoons stored in Google Drive
(`My Drive/Kurumi`). No server – the app talks to the Drive API directly.

- First-time setup (Google Cloud, OAuth, TMDB): see [SETUP.md](SETUP.md)
- Status / roadmap: see [PROGRESS.md](PROGRESS.md)

## Modules
| Module | What |
|---|---|
| `:core` | Pure Kotlin/JVM: models, Drive client (Ktor), retry/backoff, view-models. Shared with the future Windows app. |
| `:app`  | Android: Compose UI, Google auth, Media3 player + Drive DataSource, Koin wiring. |

## Build & run
```powershell
copy local.properties.example local.properties   # then edit
.\gradlew.bat :core:test            # unit tests
.\gradlew.bat :app:installDebug     # install on a USB-connected phone
.\gradlew.bat :app:assembleRelease  # R8-minified APK in app\build\outputs\apk\release
```
