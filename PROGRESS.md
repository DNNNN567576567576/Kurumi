# Kurumi – progress

## Phase 1 – Skeleton + auth + one video  ✅ (code complete, awaiting on-device check)
Done
- Multi-module Gradle project: `:core` (pure Kotlin/JVM, no Android imports) + `:app` (Android, Compose, Media3).
- Google Drive authorization with Play services `AuthorizationClient`, scope `drive.readonly` only;
  silent token refresh on every launch, forced refresh on 401.
- Drive REST v3 client on Ktor: paginated `files.list` (pageSize 1000), shortcut resolution,
  shared-drive flags, concurrency cap (4), exponential backoff on rate limits / 5xx,
  clear message for "download quota exceeded".
- Folder browser starting in `My Drive/Kurumi`, breadcrumbs, pull-to-refresh, "Use as library folder".
- Player: ExoPlayer with a custom Drive `DataSource` (Bearer header + HTTP Range => native seeking,
  retry-once on 401), immersive full screen, keep-awake, survives rotation, error overlay with Retry.
- Unit tests: `DriveCallExecutorTest` (401 refresh, backoff, quota), `DriveApiTest` (paging, shortcuts, retry).

Next (Phase 2)
- Library sections (root folder → `MediaType`), recursive crawl, filename parser + 40+ tests, Room DB.

Known issues / notes
- `DriveDataSource` itself has no instrumented test yet; its retry logic lives in the tested `DriveCallExecutor`.
- Release build is signed with the debug key (personal sideload). Add your own keystore before sharing.
- Sign-out / account switch not implemented yet (Phase 6 settings).
