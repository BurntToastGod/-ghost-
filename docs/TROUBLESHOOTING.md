# Troubleshooting

## Gradle reports an unsupported class file

The repository is configured for JDK 17 and Android Gradle Plugin 8.5.0.
Set Android Studio's Gradle JDK to 17 or run the build with `JAVA_HOME`
pointing to JDK 17.

## Android SDK 35 is missing

Install **Android SDK Platform 35** and the matching build tools through the
Android Studio SDK Manager, then sync Gradle.

## The app cannot install on the device

The APK is built only for `arm64-v8a` and `armeabi-v7a`. Verify the device ABI
with `adb shell getprop ro.product.cpu.abi`. Emulator architecture must be
compatible with one of those filters.

## Media controls do not appear or respond

1. Allow notification permission on Android 13+.
2. Confirm the page is playing HTML media or exposing
   `navigator.mediaSession`.
3. Inspect Logcat for `GhostMediaService`.
4. Recheck the page-specific selectors in `content.js`.

## The start URL does not load

Use an HTTP or HTTPS URL with a valid host. The custom setting rejects values
that cannot be parsed by Android `Uri`.

## Spotify controls stop working

The selectors in `content.js` are explicitly marked unverified. The Spotify
DOM may change. Inspect the live player and update `SITE_CONTROLS` with
verified selectors.
