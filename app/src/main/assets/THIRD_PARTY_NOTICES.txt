# Third-party source notices

Flex includes source adapted from Metrolist, by the Metrolist Group and its contributors.
The original notices have been retained in the adapted source. Metrolist is licensed under
GPL-3.0. See [upstream license](https://github.com/MetrolistGroup/Metrolist/blob/b3a0193e94ffef7a6ddfdfdb2ad561d581999a6f/LICENSE)
and the accompanying `LICENSE` file. The original Git history identifies contributors.

Upstream repository: https://github.com/MetrolistGroup/Metrolist
Pinned source revision: `b3a0193e94ffef7a6ddfdfdb2ad561d581999a6f`

The Flex file `app/src/main/java/com/flex/music/lyrics/LocalLrcParser.kt` adapts:

- [MlxParser.kt](https://github.com/MetrolistGroup/Metrolist/blob/b3a0193e94ffef7a6ddfdfdb2ad561d581999a6f/shared/src/commonMain/kotlin/com/metrolist/shared/api/lyrics/MlxParser.kt): `tsToMs`, the consecutive line-header parsing loop, metadata and word timestamp patterns.
- [LrcTiming.kt](https://github.com/MetrolistGroup/Metrolist/blob/b3a0193e94ffef7a6ddfdfdb2ad561d581999a6f/shared/src/commonMain/kotlin/com/metrolist/shared/api/lyrics/LrcTiming.kt): `lrcOffsetMs`, its regex, and saturating timestamp shift.
- [LyricsUtils.kt](https://github.com/MetrolistGroup/Metrolist/blob/b3a0193e94ffef7a6ddfdfdb2ad561d581999a6f/shared/src/commonMain/kotlin/com/metrolist/shared/api/lyrics/LyricsUtils.kt): `findCurrentLineIndex` and 100 ms look-ahead behavior.

Changes made for Flex (2026-12-25): standalone Android/local-only line model; limited LRC
syntax and input size; stripped inline word markers; bound timestamp width; replaced the
linear line lookup with binary search; added local file storage, UI, and tests independently.
No upstream music, artwork, streaming, extraction, or online lyrics provider is included.

Flex's complete corresponding source and build instructions:
https://github.com/yashbusiness008/Flexmusic

AndroidX libraries are separate dependencies under their respective licenses.

## Flex 2.1 — Additional actual upstream code adaptations

Changes dated 2026-12-25. All referenced revisions are pinned. The files are in `app/src/main/java/com/flex/music/upstream/`. Upstream Git histories identify the contributors. The original SimpMusic notices are preserved; its additional terms are in the included license file. MIT notices are included in full. Flex uses a different app name, package and icon. Neither project name nor trademark implies endorsement.

### maxrave-dev/SimpMusic

- License: GPL-3.0 with additional terms.
- Source: [composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/extension/StringMatcher.kt](https://github.com/maxrave-dev/SimpMusic/blob/f94e80a4f607c1513c760d37bf555d70cc59f5df/composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/extension/StringMatcher.kt) at `f94e80a4f607c1513c760d37bf555d70cc59f5df`.
- Adapted function(s): `levenshtein` → `SimpMusicSearch.kt`.
- Changes: Original copyright/license notice retained, unchanged edit-distance function; standalone Flex search with no logging or remote queries. Based on SimpMusic by maxrave-dev - https://github.com/maxrave-dev/SimpMusic.

### z-huang/InnerTune

- License: GPL-3.0.
- Source: [app/src/main/java/com/zionhuang/music/playback/SleepTimer.kt](https://github.com/z-huang/InnerTune/blob/bfba5ecb16795cfc93ecce73d94ca583bcec917c/app/src/main/java/com/zionhuang/music/playback/SleepTimer.kt) at `bfba5ecb16795cfc93ecce73d94ca583bcec917c`.
- Adapted function(s): `SleepTimer` → `SleepTimer.kt`.
- Changes: Service-owned timer, monotonic clock, flow state, safe cancellation and end-of-track transition handling.

### jaakkopasanen/AutoEq

- License: MIT.
- Source: [autoeq/frequency_response.py](https://github.com/jaakkopasanen/AutoEq/blob/7ae0f56d53074872b028649617a22bbb4232feb7/autoeq/frequency_response.py) at `7ae0f56d53074872b028649617a22bbb4232feb7`.
- Adapted function(s): `interpolate, eqapo_graphic_eq` → `GraphicEqProfile.kt`.
- Changes: Kotlin port of first-order log-frequency interpolation and peak-gain normalization. Android fixed-band approximation; no full parametric DSP, no bundled measurement database.

### TeamNewPipe/NewPipeExtractor

- License: GPL-3.0.
- Source: [extractor/src/main/java/org/schabi/newpipe/extractor/utils/Utils.java](https://github.com/TeamNewPipe/NewPipeExtractor/blob/def45736808393c2fd9bef01377c9fd6749ead47/extractor/src/main/java/org/schabi/newpipe/extractor/utils/Utils.java) at `def45736808393c2fd9bef01377c9fd6749ead47`.
- Adapted function(s): `removeUTF8BOM` → `LocalText.java`.
- Changes: Extracted BOM cleanup helper for local LRC and EQ imports, with package and nullability annotation changes. No stream resolver.

### tranxuanthang/lrclib

- License: MIT.
- Source: [core/src/text.rs](https://github.com/tranxuanthang/lrclib/blob/c7770d3a62555f4a55f2b0cb0b877018cc60cff8/core/src/text.rs) at `c7770d3a62555f4a55f2b0cb0b877018cc60cff8`.
- Adapted function(s): `prepare_input` → `SimpMusicSearch.kt`.
- Changes: Kotlin text-normalization port, using NFC, separator and apostrophe handling and whitespace collapse. No database or lyrics request.

### ajayyy/SponsorBlock

- License: GPL-3.0.
- Source: [src/utils.ts](https://github.com/ajayyy/SponsorBlock/blob/c3005f7d2e25e834d48b627a680a47de16002d19/src/utils.ts) at `c3005f7d2e25e834d48b627a680a47de16002d19`.
- Adapted function(s): `getMergedTimestamps, getTimestampsDuration` → `SkipSegments.kt`.
- Changes: Kotlin implementation using sorted, merged millisecond ranges. User-defined local track segments only; no API access.

Copies of the additional license notices are in `licenses/` and in APK assets. The combined application remains GPL-3.0. Flex uses only local files; no upstream music streaming, music extraction, artwork or online lyrics are included.
