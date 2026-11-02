# Kurumi: handoff for future sessions

Written 2026-10-27 at the end of a long design/cleanup session. Read this first, then `Kurumi\PROGRESS.md`.

## 1. What this is

Kurumi is a private Android app (Kotlin, Jetpack Compose, Media3) for watching movies and TV shows hosted on cloud storage. Today that is Google Drive only. Style target: **cute Kuromi/pixel-art character + premium, professional, clean**. No gimmicks.

- Project: `C:\Users\davit\Desktop\Kurumi` (modules: `:core` pure Kotlin, `:app` Android, `:desktop` Compose Desktop + VLC).
- Package `app.kurumi`, minSdk 26, targetSdk 35.
- Phone used for testing: Samsung Galaxy S25 Ultra, adb serial `R5GYC530QBV`, screen 1440x3120.
- State at handoff: debug + release build clean, `:core:test` and `:desktop:test` pass, debug APK installed and launching. Release APK is 4.9 MB (R8 on). **Nothing is committed to git.**

## 2. How to build, test, look at the app

```
cd C:\Users\davit\Desktop\Kurumi
.\gradlew.bat :core:test                       # unit tests (parser, drive client, matcher, repository)
.\gradlew.bat :app:installDebug                # builds + installs on the connected phone
.\gradlew.bat :app:assembleRelease             # minified release APK
.\gradlew.bat :desktop:test                    # desktop module
```

adb: `C:\Users\davit\AppData\Local\Microsoft\WinGet\Packages\Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe\platform-tools\adb.exe`

Screenshot recipe (the only one that works): `adb shell screencap -p /sdcard/x.png` then `adb pull /sdcard/x.png <dest>`.
Do NOT use `adb exec-out screencap > file.png` from PowerShell: it corrupts the PNG.

Bottom-nav tap coordinates on the S25 (portrait): Home (160,2870), Library (520,2870), Folders (902,2870), Settings (1250,2870). In the landscape player the seek bar is at y~1115.

### Pitfalls already hit (do not repeat)
1. **Gradle build cache poisoning.** `gradle.properties` has `org.gradle.caching=true`. The project was moved from `Desktop\Gemini\Kurumi`, and cached outputs kept restoring the old absolute path, which broke dexing ("file is located outside the root directory"). Fixed by deleting `~\.gradle\caches\build-cache-1`, the project `build` dirs, `.gradle` and `.kotlin`. If it ever returns, do the same, and stop the Gradle/Kotlin daemons first (locked jars otherwise).
2. **Never run two Gradle builds at once** (e.g. parallel sub-agents). Let sub-agents edit files only; build once yourself.
3. **Do not run `:core:test` and `:app:installDebug` in the same Gradle invocation**: it failed once on a dex transform lock. Run them one after the other.
4. Compose `Slider` with custom `thumb`/`track` slots does not compile with the current Material3 version (experimental opt-in is not satisfied). The player seek bar is hand-built (`PremiumSeekBar`) with `pointerInput` instead.
5. The Edit tool refuses files changed on disk since you last read them (it happens after any `sed`/`perl` pass). Re-Read, then Edit.
6. No Python on this machine (`python3` is the Windows Store stub). Use PowerShell or perl (Git Bash has perl).

## 3. Design system (single source of truth)

All in `app/src/main/kotlin/app/kurumi/ui/theme/` plus `ui/PixelIcon.kt`:

- `Theme.kt`: colours (`KurumiBg`, `KurumiPanel`, `KurumiPanelSolid`, `KurumiEdge`, `KurumiEdgeSoft`, `KurumiText`, `KurumiTextDim`, `KurumiRed` = magenta accent, `KurumiGradient` = violet -> magenta), fonts (`PixelFont` = Pixelify Sans for titles only, `BodyFont` = Inter for everything else), typography.
- `Glass.kt`: `Modifier.glass()`, `GlassCircle`, `GlassPill`, `GradientButton`, `KurumiChip`, `GradientProgress`, `SectionTitle`, `GlassBadge`, `AppBackdrop`.
- `PixelIcon`: draws the full-colour pixel-art icons. Do not tint them, except `tint = Color.White` on gradient fills.
- Fonts are in `res/font/` (OFL licence, `licenses-pixelify-OFL.txt` in the project root).

Rules the user cares about: dark violet surfaces, violet->magenta gradient for primary actions and progress, thin violet edges, Kurumi mascot used sparingly (logo, empty states, settings card, sign-in), no emoji, no decorative clutter. New screens must reuse these components instead of Material defaults. Screens sit on `AppBackdrop`, so `Scaffold(containerColor = Color.Transparent)` and add `statusBarsPadding()` to custom headers.

### Icons
- Current set: 30 Gemini-generated pixel icons, `res/drawable-nodpi/px_*.png` (128 px each). Source sheet: `Gemini_Generated_Image_2oj10n2oj10n2oj1.jpg` in the project root.
- To redo/extend: generate a new sheet with Gemini (green #00FF00 background, 6x5 grid), then adapt and run `tools/slice-gemini-icon-sheet.ps1` (hard-coded for that sheet: source path, row crop bounds, icon names; it removes the green, centres and resizes each icon).
- Material icons are fully removed; the `material-icons-extended` dependency is deleted.

## 4. What was done in this session (so nobody redoes it)
- Settings: Sign Out layout bug fixed, image-cache card removed (Coil disk cache now 2 GB), copy says "cloud".
- Library: only All / Movies / TV Shows tabs, no filters, search icon opens a search field.
- Anime and Cartoons removed everywhere. `MediaType` is now `MOVIE`/`TV_SHOW`; old stored "ANIME"/"CARTOON" values map to TV via `MediaType.fromStoredName` and a custom serializer.
- Player: landscape lock, custom seek bar (buffered strip, gradient progress, glow thumb, "N left" time), glass controls, themed speed and track dialogs, loading spinner in the play button.
- Navigation transitions (fade between tabs, slide into details/player).
- Whole app restyled on the design system (Home, Library, Details, Settings, Folders, sign-in, nav bar).
- Cleanup: dead `LibraryScreen.kt` removed (shared parts live in `LibraryComponents.kt`), unused icon imports/dependency removed, `generate_pixel_icons.py` no longer hard-codes the old path.

## 5. Not verified on the phone after the final changes
- Sign-in and splash screens (restyled by a sub-agent, only compiled).
- Fix Match dialog, Library "search open" state, sort menu styling.
- Player: next-episode countdown card, error screen, speed/track dialogs after they were moved to the shared components, PiP, volume/brightness gesture HUD.
- A real Google sign-out/sign-in round trip.
- Folders tab "Set Library Section" dialog.

## 6. Improvements to do next (rough priority)

**Must / correctness**
1. **Release signing vs Google OAuth.** The OAuth client is registered with the debug SHA-1 (`gradlew :app:signingReport`). A release APK signed with a different key will fail Google sign-in. Decide the release keystore and register its SHA-1.
2. **Room `fallbackToDestructiveMigration()`** wipes library + watch progress on any schema change. Add real migrations (or at least export schemas) before the next DB change.
3. **Multi-cloud (the user explicitly wants this later).** Add a `CloudProvider` interface in `:core` (list children, resolve file, authorised stream request, incremental changes). Google Drive becomes the first implementation. Then an "Add cloud" picker in Settings with Dropbox, OneDrive, WebDAV/Nextcloud and S3-compatible (Backblaze B2) as candidates. Coupling points to untangle: `DriveApi`, `TokenProvider`, `DriveItem`, `DriveDataSource` (player), `LocalDriveStreamProxy` (desktop), `LibraryRepository.syncIncremental()`, `section.folderId` semantics. Keep all new UI copy provider-neutral (done so far in Settings/Folders/Home).

**Visual polish (where I would go next)**
4. Episode cards show a black tile when there is no still image. Use a violet gradient tile with a small Kurumi sprite or the episode number.
5. Skeleton/shimmer placeholders for posters while Coil loads (currently a flat panel).
6. Shared-element-style transition poster -> Details (currently slide + fade).
7. Hero on Home: optional gentle auto-rotate between 3-5 featured titles; parallax on scroll.
8. Scan banner on Home/Library is always visible during scans; collapse it into a slim pill after a few seconds.
9. Subtitle appearance in the player (violet-tinted outline, size setting). Add a "skip 85s" style quick-skip as an option.
10. Different Kurumi expressions per state: sleep (empty), searching (scanning), pout (error), wink (success). Sprites already exist: `kurumi_expr_*`, `kurumi_sprite_*` (`pout`, `exclaim`, `sprite_phone`, `sitting_art` are currently unused).
11. Proper app icon + splash from a new Gemini hero pose; adaptive icon with a monochrome layer for themed icons.
12. Haptics on seek-bar scrub and play/pause; press-scale animation on cards.
13. Tablet/landscape layouts for Home, Library and Details (grid is adaptive; Home/Details are phone-first).
14. Accessibility pass: contrast of `KurumiTextDim` on posters, content descriptions, font scaling, reduce-motion.

**Tech debt**
15. Big files: `PlayerScreen.kt` (~830 lines), `DetailsScreen.kt` (~590), `SettingsScreen.kt` (~400). Split into controls / dialogs / gestures files.
16. Dead assets: old `res/drawable-nodpi/pixel_*.png` (26 files from the previous icon generator) are unused; confirm and delete. Also check `kurumi_pixel_logo`, `kurumi_cat_logo`, `ic_launcher_kurumi` duplicates.
17. Lots of unused imports left from scripted edits. Run a lint/ktlint or IDE "optimize imports" pass.
18. UI tests: none for Compose screens. At least add screenshot tests for the design-system components.
19. `SETUP.md`/`README.md` still describe a Google-Drive-only setup and the old `G:\My Drive\Kurumi` path; update when multi-cloud starts.
20. Performance: debug build showed ~8% janky frames on first Home scroll (image decode). Measure the release build; consider Coil size hints and a baseline profile.

## 7. Gemini prompts worth generating
All in the established style (16-bit pixel art, violet outline #2A1647, magenta #E040FB, lavender #CBB6E2, pink #F48FB1, green #00FF00 background for keying):
- Kurumi empty-state set (sleeping, searching, error/pout, success/wink), 4 poses, 256x256 each.
- Splash/sign-in hero pose, tall, with room for the app name.
- App icon (square, centred, readable at 48 px).
- Episode-still placeholder tile art (16:9, abstract violet/pixel pattern, no text).

## 8. User preferences to remember
- Wants the app clean, premium and professional but cute; hates unnecessary stuff (removed: image-cache settings, Anime/Cartoon tabs, filters).
- Likes seeing results on the real phone; connect the phone and screenshot before reporting visual work as done.
- Tasks are routed by difficulty to the tier-haiku / tier-sonnet / tier-opus agents (see the user's global `CLAUDE.md`). Never use Fable.
