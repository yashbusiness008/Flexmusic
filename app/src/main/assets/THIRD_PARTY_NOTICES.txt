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
