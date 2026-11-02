# Kurumi – Progress

## Phase 1 – Skeleton + auth + one video  ✅ (verified on device)
- Multi-module Gradle project: `:core` (pure Kotlin/JVM, no Android imports) + `:app` (Android, Compose, Media3).
- Google Drive authorization with Play services `AuthorizationClient`, scope `drive.readonly` only; silent token refresh on every launch, forced refresh on 401.
- Drive REST v3 client on Ktor: paginated `files.list` (pageSize 1000), shortcut resolution, shared-drive flags, concurrency cap (4), exponential backoff on rate limits / 5xx, clear message for "download quota exceeded".
- Folder browser starting in `My Drive/Kurumi`, breadcrumbs, pull-to-refresh.
- Player: ExoPlayer with a custom Drive `DataSource` (Bearer header + HTTP Range => native seeking, retry-once on 401), immersive full screen, keep-awake, survives rotation, error overlay with Retry.
- Unit tests: `DriveCallExecutorTest` (401 refresh, backoff, quota), `DriveApiTest` (paging, shortcuts, retry).

## Phase 2 – Library scan + parser + DB  ✅ (verified on device)
- Room (`androidx.room` 2.6.1 with KSP) in `:app` implementing a pure-Kotlin `LibraryLocalDataSource` interface in `:core`.
- `FilenameParser` in `:core` with **47 unit tests** (`FilenameParserTest`) covering movies, numeric titles, hyphenated titles, multi-episode ranges (`S09E203-E204-E205`), anime fansub naming, and folder structures.
- Recursive library crawler (`LibraryRepository` in `:core`) auto-discovering `My Drive/Kurumi` subfolders (`Movies`, `TV`, `Anime`, `Cartoons`), avoiding shortcut cycles, pairing sidecar `.srt/.ass/.ssa/.vtt` subtitles, and grouping episodes by Show → Season → Episode.

## Phase 3 – Metadata + posters + manual Fix Match  ✅ (verified on device)
- `MetadataMatcher` fuzzy title + year + alternate title scoring with unit tests (`MetadataMatcherTest`).
- `TmdbClient` (v4 Bearer token and v3 API key support), `AniListClient` (keyless GraphQL for anime), and `PublicFallbackClient` (keyless IMDb suggestion + Wikipedia REST summary for movies, TVMaze API for TV shows & episode titles/stills).
- `MetadataService` orchestrating automatic matching, episode enrichment, and manual `FixMatchDialog` overrides with `matchLocked`.
- Coil `ImageLoader` configured with 250 MB disk cache.

## Phase 4 – Netflix-style UI (Home, Grids, Details)  ✅ (verified on device)
- `HomeScreen`: Featured Hero banner (backdrop, rating, genres, Play & Details actions), `Continue Watching` horizontal row with progress bars, `Recently Added`, `Movies`, `TV Shows`, `Anime`, `Cartoons`, and dynamic `By Genre` rows.
- `LibraryGridScreen`: Adaptive poster grid with real-time search bar (title, genre, cast), sort menu (`Title A–Z`, `Release Year`, `Date Added`, `Rating`), type filter chips, watched/unwatched filter chips, and genre filter chips.
- `DetailsScreen`: Full-bleed backdrop + poster header, metadata badges, primary `Play` / `Resume SxxExx` button with progress bar, `Mark Watched` / `Watched` toggle, `Fix Match` trigger, horizontal cast row, season selector chips, and episode cards with stills, overviews, progress bars, and per-episode watched toggles.

## Phase 5 – Full Player (subtitles, tracks, progress, next episode)  ✅ (verified on device)
- `PlayerViewModel` & `PlayerScreen`:
  - Loads `PlaybackContext` with resume position, sidecar `.srt/.ass/.ssa/.vtt` subtitle configurations, and next episode metadata.
  - Custom Netflix-style full-screen overlay with auto-hide, double-tap left/right (±10s seek), vertical drag left (screen brightness) & right (audio volume) with live HUD pill.
  - Audio & Subtitle (embedded + sidecar) track selection dialog.
  - Playback speed selector (`0.5x` – `2.0x`).
  - Picture-in-Picture (`enterPictureInPictureMode`) button & lifecycle handling.
  - Next Episode button + 5-second auto-play countdown overlay when an episode finishes.
  - Watch progress persisted every 10 seconds during playback and on pause/stop/exit, powering `Continue Watching` and `Up Next` episode promotion.

## Phase 6 – Incremental updates, Settings, polish, release build  ✅ (verified on device)
- Incremental sync via Google Drive `changes.getStartPageToken` and `changes.list` (`LibraryRepository.syncIncremental()`), falling back to full scan only when needed.
- `SettingsScreen`: Connected Google Drive account status & Sign Out, Quick Sync vs Full Re-scan, Library section management, TMDB API token & metadata language (`en-US`, `ja-JP`, `ka-GE`) configuration, and Image Cache size limit (`100MB`–`1000MB`) + Clear Cache.
- Bottom navigation bar (`Home`, `Library`, `Folders`, `Settings`).
- R8-minified release APK (`:app:assembleRelease`) verified with zero errors.

## Phase 7 – Desktop target (Windows)  ✅ (built & tested)
- `:desktop` module (`Compose Multiplatform for Desktop` + `uk.co.caprica:vlcj`) sharing `:core` (`DriveApi`, `FilenameParser`, `MetadataService`, `LibraryRepository`, `LibraryViewModel`, `SettingsViewModel`, `DetailsUiState`).
- `JsonLibraryLocalDataSource` persisting sections, items, episodes, watch progress, and settings to `~/.kurumi/desktop-library.json` (verified by `JsonLibraryLocalDataSourceTest`).
- `LocalDriveStreamProxy` loopback HTTP Range proxy injecting Google Drive `Authorization: Bearer` headers for native `vlcj` / external VLC streaming and seeking.

## Roadmap / reminders
- **Multi-cloud sources (planned, not started):** let users add *any* cloud, not only Google Drive (other people keep media on Dropbox, OneDrive, WebDAV/Nextcloud, S3-compatible storage such as Backblaze B2, etc.).
  Idea: introduce a `CloudProvider` interface in `:core` (list children, resolve file, stream request with auth headers, incremental changes) with `GoogleDriveProvider` as the first implementation, then a "Add cloud" picker in Settings.
  Keep new UI copy provider-neutral ("cloud", "source") so this is easy later. Current coupling points: `DriveApi`, `TokenProvider`, `DriveItem`, `DriveDataSource`, `LocalDriveStreamProxy`, `LibraryRepository.syncIncremental()`.
- **Design language:** dark-violet glass surfaces + violet→magenta gradient accents (see player), Pixelify Sans for display text, Inter for body, Kurumi pixel mascot accents. Fonts are OFL (Google Fonts).

## Handoff
See `HANDOFF.md` for current state, build pitfalls, design-system map and the prioritized TODO list.
