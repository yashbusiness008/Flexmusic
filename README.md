<p align="center"><img src="assets/flexmusic.svg" width="112" alt="FlexMusic"></p>

# FlexMusic

A soft pink and plum Android music player based on [LastWave Native by Clash Projects](https://github.com/Clash-Projects/LastWave-Native/tree/f29651541c695bd8fc329a515817838b38bdb0b9). This independent modification is dated 1 January 2027. The original authors, notices and [GPLv3 license](LICENSE) are preserved. See [the original project documentation](UPSTREAM.md) for upstream credits, features and service details. Upstream release links point to LastWave builds.

## Install and run from source

Open this directory in Android Studio with Android SDK 37, CMake 3.22.1 and the NDK requested by Gradle. Use JDK 21 to run Gradle. Project tests default to JDK 17. Check the upstream documentation for optional integrations.

Run `./gradlew :app:assembleDebug` or `gradlew.bat :app:assembleDebug` on Windows. The debug build goes under `app/build/outputs/apk/debug/`. Use the default variant for the FlexMusic application ID, `com.flexmusic.app`. The original Kotlin namespace, JNI symbols, deep links, service protocols and backup schema remain compatible with upstream. The new application has separate local storage. Use backup and restore to transfer supported settings and playlists. Sign in separately.

## Changes

- FlexMusic Engine is the display name for the existing LastWave playback engine. The underlying code and original credits remain intact.

- Liquid Glass and floating glass tabs default on for fresh installs. The signature palette uses blush, berry and deep plum. Rendering policy and device capabilities still control glass effects. Saved choices can override defaults.
- Phone, TV and watch labels, onboarding, launcher icons, splash and widgets use FlexMusic branding. The temporary F-note mark lives in `assets/flexmusic.svg`. Android uses native vectors in the drawable folders and legacy density PNGs in the phone mipmap folders.
- Updates from the upstream release feed are disabled. No FlexMusic release server or signing key is bundled. Upstream community, remote content, integrations and service links still belong to the original providers.
- Restore requires complete snapshots before writing. Recovery runs in reverse order, attempts independent steps after a failure and reports incomplete recovery. The mirror write is checked. Recommendation replacement is transactional.
- Recent queues keep eight pending updates and at most 1,500 tracks per update. The oldest pending update can be dropped during a burst. Android AtomicFile protects the last committed queue file.

## Verification

Run `./gradlew :app:testDebugUnitTest --tests '*BackupScrobblerCredentialsTest' --tests '*PreviewQueueRepositoryTest' --tests '*NavigationAppearancePreferencesTest'`. Before distributing, test a clean install, the previous backup format, playback after restart, notification controls and the glass fallback on an older device. Use your own release signing configuration.
