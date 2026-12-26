# Flex — Android music player

An independent, local-first music player with optional public-domain/CC0 online streaming, implemented in Kotlin and Jetpack Compose / Material 3.
Flex uses a charcoal palette, rounded tiles, and optional mint or lavender accents. It is not a clone of any other app.

## License

Flex is licensed under the GNU General Public License v3.0 ([LICENSE](LICENSE)). The complete corresponding source, build instructions and [third-party notices](THIRD_PARTY_NOTICES.md) are available in this repository. The APK contains copies of the license and upstream source notices.

## Credits

- [Metrolist](https://github.com/MetrolistGroup/Metrolist) — Metrolist Group and contributors (GPL-3.0). Actual upstream LRC timestamp parsing, offset handling, and line-selection behavior are reused/adapted in Flex 2.0. See the pinned commit and specific source functions in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- [Jetpack Compose](https://developer.android.com/jetpack/compose) and [AndroidX Media3](https://developer.android.com/media/media3) — actual UI and playback libraries used by Flex.

- [SimpMusic](https://github.com/maxrave-dev/SimpMusic) — Based on SimpMusic by maxrave-dev; edit-distance code reused, GPL-3.0 with additional terms.
- [InnerTune](https://github.com/z-huang/InnerTune) — z-huang and contributors; sleep timer source adapted.
- [AutoEq](https://github.com/jaakkopasanen/AutoEq) — Jaakko Pasanen; log-frequency interpolation and gain normalization adapted, MIT.
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) — TeamNewPipe; BOM-cleanup method reused.
- [LRCLIB](https://lrclib.net/) — tranxuanthang and contributors; local metadata normalization port from [source](https://github.com/tranxuanthang/lrclib), MIT.
- [SponsorBlock](https://sponsor.ajay.app/) — ajayyy and contributors; merged timestamp ranges adapted from the [source](https://github.com/ajayyy/SponsorBlock).

Full source revisions, license terms and exact changes are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [licenses/](licenses/).

- [Openverse](https://openverse.org/) — open music catalog metadata via the [public API](https://api.openverse.org/v1/). No Openverse source code or recordings are bundled.

- [Apple iTunes Search API](https://developer.apple.com/library/archive/documentation/AudioVideo/Conceptual/iTuneSearchAPI/) — official commercial music metadata and store/player links; no protected audio or preview files are fetched by Flex.

## Version 2.3.0 — Commercial song discovery

Search now has **Songs**, **Open music**, and **Library** tabs. Songs searches the official Apple iTunes music catalog for India, with explicit results excluded. It displays song metadata and opens the supplied official Apple Music/iTunes link when selected. This is discovery and a handoff to the provider's authorized player, not full in-app streaming. Full commercial playback inside Flex would require a supported, authorized provider integration such as MusicKit with developer credentials and user authorization.

The previous Openverse streaming option remains under **Open music**. Flex never accesses Apple preview audio, extracts media URLs from streaming services, or bundles commercial recordings. Search terms are sent to the selected catalog when submitted. Users may need an account or subscription at the official provider. Tests use synthetic metadata; live catalog responses and device handoff require device testing.

## Version 2.2.0 — Online music

Home → **Browse online music**, or Search → **Online**, lets you search Openverse for music marked public domain (PDM) or CC0. Results are limited to music, HTTPS direct audio files, accepted license evidence, and non-sensitive catalog results. Tap a result to view its creator, source and license links, then Play. The current metadata is rechecked before starting a selected online track. The provider serves the actual audio via Media3.

- Search requests happen only when submitted. Flex sends the query to Openverse; the selected audio provider receives streaming requests. No account, API credential, tracking SDK or background catalog scraping is added. Internet access is needed for online search and playback; local files still work offline.
- Public-domain and CC0 status is based on Openverse's metadata, which can be inaccurate; check the source and rights before using a recording. The app does not include every commercial song, lyrics downloads, DRM bypass, or music-service stream extraction.
- Played recordings are saved as library references, not offline audio downloads. They can be liked or added to playlists. Selecting an online recording streams it individually after a metadata check; local bulk play/shuffle does not silently enqueue saved online URLs. Explicitly added online queue items are checked on addition.
- Online artwork uses the existing original fallback to avoid fetching audio merely to read embedded cover art. The mini player and full player show buffering status. 
- The API requires internet access and may rate-limit requests; media hosts may remove files or use unsupported formats. Search parser tests use synthetic metadata, not downloaded audio. Real-device playback and live catalog availability must still be tested.

## Version 2.1.0 — Local playback tools and search

- Local search now tolerates common misspellings and ignores punctuation when a literal match cannot be found.
- Now playing → **Sleep timer**: pause after 15, 30, 45, 60 minutes or at the end of the track. The playback service owns the timer.
- Now playing → **Skip segments**: enter start/end times in seconds for locally stored tracks; overlapping ranges merge. The player skips those ranges during playback; no video service or API is queried.
- Settings → **Audio effects → Import profile**: choose an AutoEq EqualizerAPO `GraphicEQ:` text file. Flex maps the curve to available Android fixed EQ bands, only uses non-positive gains, and reports whether the effect is available. This is an approximation, not bit-perfect or full parametric EQ.
- Local LRC and EQ text imports handle leading/trailing UTF-8 BOM characters. New credits and license copies are included.

No online song search, streaming extraction, lyrics database access, or video service access is added. Playback and effect support need physical-device verification.

## Version 2.0.0 — Local synchronized lyrics

In Now playing, tap **Lyrics → Import LRC** and choose your own UTF-8 timestamped LRC file (up to 256 KB). The file is stored privately per track, supports repeated timestamps and file offsets, and is highlighted automatically during playback. Tap a line to seek; replace or remove lyrics from the same sheet. The line selection is updated only when the active index changes. Existing performance improvements remain. No online lyric downloads or streaming are added.

## Version 1.2.1 — Credits

Credits are now available in Settings → Credits. Also ensures in-app feedback is shown above the expanded player.

## Version 1.2 — Smooth performance

Shorter page transitions and an independently layered full-screen player avoid animating layout height. A separate position stream updates only the seek/progress widgets; queue snapshots are rebuilt only on timeline/catalog changes. Track, album and playlist lookups use a prebuilt index. Search and sort work runs off the UI thread. Size-specific artwork decoding uses two workers and a bounded cache. The playback indicator uses a single draw-only animation and stops when covered. Palette changes are immediate to avoid invalidating the entire screen per frame.

The changes target likely sources of UI lag; no physical-device frame timing has been measured. A dedicated non-debuggable, R8-optimized performance variant is built by CI and signed with a temporary debug key for testing. Build locally with `gradle :app:assemblePerformance`; output: `app/build/outputs/apk/performance/app-performance.apk`.

## Version 1.1 — Motion update

Animated page navigation and mini-player expansion, springy navigation and row interactions, play/pause and favorite transitions, artwork crossfades, eased seek progress and accent colors. The playback indicator is decorative and not audio-reactive. The status bar now uses light system icons on the dark theme.

## Features

- Home: imported audio, device scan, recently played tracks, albums and songs.
- Search: local songs, artists and album names.
- Library: likes, recent history, user-created playlists, and local audio.
- Album/playlist view: play and shuffle, filter and sort, and remove playlist entries without deleting files.
- Player: embedded artwork (with original abstract fallback), seek, previous/next, play/pause, shuffle, repeat, queue, likes and playlist actions.
- Media3 ExoPlayer and MediaSessionService for background playback and system transport controls.
- Local persistence for imported document URIs, playlists, likes, recents and accent.
- Local file playback works offline. Optional public-domain/CC0 catalog search and streaming use HTTPS; no bundled music.

## Build

Requires Android Studio with JDK 17, Android SDK platform 35, and Gradle 8.9. The project uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21.

1. Extract this archive. Open the `Flex-Android` folder as a project in Android Studio.
2. If prompted, choose JDK 17 and Gradle 8.9. Install Android SDK 35 in SDK Manager.
3. Sync Gradle, then select an emulator or connected phone and click Run.
4. Alternatively, with Gradle 8.9 installed:
   ```sh
   gradle :app:testDebugUnitTest :app:assembleDebug
   ```
   APK: `app/build/outputs/apk/debug/app-debug.apk`.

A Gradle wrapper binary is not included. To generate one after installing Gradle:
`gradle wrapper --gradle-version 8.9`.

A GitHub Actions workflow builds an optimized performance APK and runs unit tests when the project is pushed.

## First use

Choose **Browse online music** to search the open catalog, **Import files** to select your audio files via Android's system file picker, or **Scan device** to request music-library permission. On Android 13 and later Flex requests the audio-only permission. You can still import files without that permission. Files remain in their original storage locations. The Android document provider must continue granting access to imported files; moved, removed or revoked files may no longer play.

## Verification status

GitHub Actions compiles the app, runs its JVM unit tests, and uploads an optimized, debug-signed performance APK. Playback and visual motion should also be verified on a physical Android device. Debug builds from fresh runners can use different signing keys; Android requires matching signing keys to install a new build over an existing app.
