# Kurumi – progress

## Phase 1 – Skeleton + auth + one video  ✅ (verified on device)
Done
- Multi-module Gradle project: `:core` (pure Kotlin/JVM, no Android imports) + `:app` (Android, Compose, Media3).
- Google Drive authorization with Play services `AuthorizationClient`, scope `drive.readonly` only;
  silent token refresh on every launch, forced refresh on 401.
- Drive REST v3 client on Ktor: paginated `files.list` (pageSize 1000), shortcut resolution,
  shared-drive flags, concurrency cap (4), exponential backoff on rate limits / 5xx,
  clear message for "download quota exceeded".
- Folder browser starting in `My Drive/Kurumi`, breadcrumbs, pull-to-refresh.
- Player: ExoPlayer with a custom Drive `DataSource` (Bearer header + HTTP Range => native seeking,
  retry-once on 401), immersive full screen, keep-awake, survives rotation, error overlay with Retry.
- Unit tests: `DriveCallExecutorTest` (401 refresh, backoff, quota), `DriveApiTest` (paging, shortcuts, retry).

## Phase 2 – Library scan + parser + DB  ✅ (code complete, ready to verify on device)
Done
- **Database selection & justification**: Room (`androidx.room` 2.6.1 with KSP) in `:app` implementing a pure-Kotlin `LibraryLocalDataSource` interface in `:core`. This gives native reactive `Flow` queries on Android while keeping `:core` (`LibraryRepository`, `FilenameParser`, `LibraryViewModel`, `BrowserViewModel`) 100% platform-neutral and testable with `FakeLibraryLocalDataSource`. Schema already includes columns for Phase 3 metadata/overrides and Phase 5 watch progress.
- **Filename parser (`FilenameParser` in `:core`)**:
  - Parses movies (`Movie.Name.2019.1080p.BluRay.x265-GRP.mkv`, numeric titles like `1917`, `2001 A Space Odyssey`, `Blade Runner 2049`, hyphenated titles like `Spider-Man`), TV episodes (`S02E05`, `S01E01E02`, `S02E14-E15`, `1x01`, `Season 1 Episode 4`), anime absolute & seasonal numbering (`[SubsPlease] Title - 05 (1080p) [CRC].mkv`, `2nd Season - 05`, `24v2`, underscore fansubs), and folder-based structures (`Show Name/Season 2/Episode 5.mkv`, `Specials`).
  - Strips resolution, source, codec, audio, edition, CRC32, and fansub tags while extracting resolution (`1080p`, `2160p`) and release group.
  - **45 realistic unit tests** in `FilenameParserTest` (all passing).
- **Recursive library scanner (`LibraryRepository` in `:core`)**:
  - Auto-discovers `My Drive/Kurumi` subfolders (`Movies`, `TV Shows`, `Anime`, `Cartoons`) or direct videos in `Kurumi`.
  - Crawls chosen root folders recursively, avoids shortcut cycles, pairs sidecar `.srt/.ass/.ssa/.vtt` subtitles in the same folder, and groups episodes by Show → Season → Episode.
  - Unit tests in `LibraryRepositoryTest` covering recursive crawl, season grouping, and subtitle pairing.
- **UI (`LibraryScreen` + updated `BrowserScreen`)**:
  - Section filter chips (`All`, `Movies`, `TV Shows`, `Anime`, `Cartoons`) + live scan progress banner.
  - Plain grouped list view: expandable Show cards → expandable Season blocks → Episode rows, plus Movie cards.
  - Drive Folder Browser lets you assign any folder to `Movies`, `TV Shows`, `Anime`, or `Cartoons` (or remove it) and triggers a scan.

Next (Phase 3)
- TMDB & AniList metadata client in `:core`, automatic title+year fuzzy matching, poster/backdrop/episode still caching with Coil, and manual "Fix Match" search & override flow.

Known issues / notes
- `RoomDatabase` currently uses `fallbackToDestructiveMigration()` during early development phases.
- Metadata (posters, overviews, ratings) is not fetched yet; items display parsed titles, years, resolutions, and release groups until Phase 3.
