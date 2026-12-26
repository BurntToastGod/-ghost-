# <img src="assets/branding/ghost-logo.svg" width="44" align="middle" alt="Ghost logo"> Ghost

**A GeckoView-based Android wrapper for the modern web**

Ghost is a native Android application that wraps a configurable web address in a
GeckoView browser content area. It provides a configurable start page, sign-in
pop-ups, media session integration, and Android foreground-media controls.

[![Android](https://img.shields.io/badge/Android-API%2026+-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![GeckoView](https://img.shields.io/badge/GeckoView-135.0-FF9800?logo=mozilla&logoColor=white)](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/)
[![GitHub Stars](https://img.shields.io/github/stars/BurntToastGod/-ghost-?style=flat)](https://github.com/BurntToastGod/-ghost-/stargazers)
[![GitHub Forks](https://img.shields.io/github/forks/BurntToastGod/-ghost-?style=flat)](https://github.com/BurntToastGod/-ghost-/forks)
[![Open Issues](https://img.shields.io/github/issues/BurntToastGod/-ghost-)](https://github.com/BurntToastGod/-ghost-/issues)
[![Contributions Welcome](https://img.shields.io/badge/contributions-welcome-brightgreen.svg)](CONTRIBUTING.md)

## Navigation

[Overview](#project-overview) · [Features](#feature-status) · [Screenshots](#screenshots)
· [Architecture](#architecture) · [Installation](#installation)
· [Development](#development) · [Roadmap](#roadmap) · [Documentation](#documentation)
· [Community](#community)

## Project overview

Ghost opens a web service inside a native Android shell instead of requiring a
dedicated application for every supported site. It combines GeckoView rendering
with Android media APIs so browser media can participate in the system media
session and notification controls.

The current source uses `https://accounts.spotify.com/en/login` as its default
start page. It also includes Spotify-specific web-player control selectors and
ad-state handling. These integrations are **specific implementation details**,
not evidence that the repository is a fork or component of Spotifuck. No
Spotifuck relationship is documented in the source and no such relationship
should be assumed.

> Ghost is a generic wrapper framework by design, but its current default and
> content-script selectors reflect the Spotify web experience.

### How it works

1. `MainActivity` creates the shared Gecko runtime and Gecko session.
2. A built-in WebExtension runs at `document_start` on loaded pages.
3. The content script observes HTML media and `MediaSession` metadata.
4. The background script forwards native-messaging events inside the app.
5. `GhostMediaService` exposes playback metadata, notification actions, audio
   focus, and Android `MediaSessionCompat` controls.

## Screenshots

No application screenshots or demo GIFs are currently stored in this repository.
The app icon below is the actual vector asset used by Android.

<p align="center">
  <img src="assets/branding/ghost-logo.svg" width="160" alt="Ghost app logo">
</p>

Add real, current interface captures to `assets/documentation/screenshots/`
before publishing visual feature claims.

## Feature status

| Area | Status | Implementation |
|---|---|---|
| GeckoView browser | Implemented | Gecko session, runtime, reload/back navigation, and popup windows |
| Configurable start page | Implemented | Shared-preference settings and HTTP/HTTPS URL validation |
| Desktop user agent | Implemented | The Gecko session is configured with desktop user-agent mode |
| Mobile viewport | Implemented | The Gecko session uses mobile viewport mode |
| Private browsing | **Not enabled** | `usePrivateMode(false)` is currently fixed in source |
| Popup/sign-in windows | Implemented | Secondary Gecko session displayed in an overlay |
| Media Session metadata | Implemented | Reads HTML media and `navigator.mediaSession` metadata |
| Foreground media notification | Implemented | Android foreground service and media-style notification |
| Play/pause/next/previous | Implemented | Sent from the notification or media session to the WebExtension |
| Audio focus | Implemented | Requests and abandons Android media audio focus |
| Native WebExtension bridge | Implemented | Local WebExtension port and native port forwarding |
| Spotify control selectors | Experimental | Hard-coded selectors are explicitly marked unverified |
| Soft ad handling | Experimental | Detects selected DOM markers, mutes an active media element, and skips once |
| Seeking | Unsupported | The media callback logs that seeking is not implemented |
| Mobile/desktop switching UI | Planned | No setting or runtime switch is currently implemented |
| Additional generic site presets | Planned | `StartPageSettings.PRESETS` is empty |

## Tech stack

| Technology | Verified use |
|---|---|
| Kotlin | Android application implementation |
| Android SDK | Compile and target SDK 35 |
| Gradle 8.7 | Wrapper build system |
| Android Gradle Plugin 8.5.0 | Android module compilation |
| GeckoView 135.0.20250216192613 | Browser engine |
| AndroidX AppCompat 1.7.0 | Android compatibility UI |
| AndroidX Core KTX 1.15.0 | Kotlin Android extensions |
| AndroidX Media 1.7.0 | MediaBrowserService and media session support |
| Java 17 | Gradle workflow and Kotlin JVM target |

## Architecture

```mermaid
flowchart LR
    U[User] --> MA[MainActivity]
    MA --> GV[GeckoView]
    GV --> GR[GeckoRuntime]
    GR --> CS[Content Script]
    CS --> BG[Background Script]
    BG -->|native port| MA
    MA --> MS[GhostMediaService]
    MS --> MSS[MediaSessionCompat]
    MS --> NH[Media notification]
    MS --> AF[Audio focus]
    MSS --> CM[MediaCommandReceiver]
    CM --> MS
    CS -->|PLAY / PAUSE / NEXT / PREV| BG
```

The WebExtension is bundled under `app/src/main/assets/extension/`. Native
commands return through the bound media service to the content script.

## Project structure

```text
.
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/extension/
│       │   ├── background.js
│       │   ├── content.css
│       │   ├── content.js
│       │   └── manifest.json
│       ├── java/com/ghost/app/
│       │   ├── GhostApplication.kt
│       │   ├── GhostMediaService.kt
│       │   ├── MainActivity.kt
│       │   ├── MediaCommandReceiver.kt
│       │   ├── NotificationHelper.kt
│       │   ├── StartPageActivity.kt
│       │   └── StartPageSettings.kt
│       └── res/
├── assets/branding/
├── docs/
├── .github/
│   ├── ISSUE_TEMPLATE/
│   └── workflows/
├── build.gradle
├── settings.gradle
├── gradle.properties
└── gradlew
```

## Installation

### Requirements

- Android Studio or a compatible JDK 17 + Gradle environment
- Android SDK Platform 35
- An Android device or emulator running API 26 or newer
- Internet access for Gradle and GeckoView dependencies
- ARM64 or ARM32 device support: the app build filters are
  `arm64-v8a` and `armeabi-v7a`

### Clone and open

```bash
git clone https://github.com/BurntToastGod/-ghost-.git
cd -ghost-
```

Open the repository root in Android Studio and allow Gradle sync to finish.
Install Android SDK Platform 35 through the SDK Manager.

### Build a debug APK

```bash
./gradlew assembleDebug --no-daemon
```

The output is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

On Windows:

```bat
gradlew.bat assembleDebug --no-daemon
```

### Install on a device

Enable USB debugging and verify the device is visible:

```bash
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The Android package ID is `com.ghost.app`.

## Configuration

### Start URL

The default is `https://accounts.spotify.com/en/login`. Change it from
**App settings** in the app menu, or launch `MainActivity` with:

```text
com.ghost.app.START_URL
```

Only HTTP and HTTPS URLs are accepted. Custom values are stored in shared
preferences under `ghost_settings`.

### Permissions

- `INTERNET`
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`
- `POST_NOTIFICATIONS` on Android 13 and newer

Notifications are requested at runtime; the app binds the media service if
permission is granted or the device is below Android 13.

No environment variables or secrets are required. Cleartext HTTP is disabled by
the application network security configuration.

## Development

### Build and test

```bash
./gradlew assembleDebug --no-daemon
./gradlew testDebugUnitTest --no-daemon
./gradlew lintDebug --no-daemon
```

The repository currently contains no `src/test` or `src/androidTest` source
sets, so test task execution does not represent a test suite. Lint is a
diagnostic available through the Android Gradle plugin.

### Debugging

- Inspect Android Logcat for the `Ghost` and `GhostMediaService` tags.
- Extension failures are logged from `MainActivity`.
- Last uncaught exceptions are saved to `last_crash.txt` in app files and shown
  on the next launch.
- Use Android Studio's GeckoView and WebView-adjacent debugger support only
  where the installed GeckoView tooling supports it.

See [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/BUILDING.md](docs/BUILDING.md).

## Roadmap

### Completed

- GeckoView browser shell
- Configurable HTTP/HTTPS start page
- Secondary sign-in windows
- Media metadata, notifications, and media-session commands
- Foreground media service and audio focus
- Crash text capture

### In progress

- No active work is defined in the repository.

### Planned

- Optional private-browsing setting
- Desktop/mobile browser mode switch
- Start-page presets
- Automated unit and instrumentation coverage

### Under investigation

- Spotify web-player selector stability
- Ad-marker detection accuracy
- Seeking support
- Compatibility outside the primary Spotify experience

## Troubleshooting

See [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).

## FAQ

**What is Ghost?**

An Android browser wrapper built around GeckoView and a native media bridge.

**How does Ghost relate to Spotifuck?**

No repository evidence establishes a relationship. A Spotify login URL and
Spotify-oriented selectors exist, but that is not a documented Spotifuck
integration.

**Which Android versions are supported?**

The Gradle module declares `minSdk 26`; API 26–35 compatibility is the source
declared range. Other versions are unverified.

**Does it support all GeckoView features?**

Only features implemented in the application should be assumed; this is not a
full custom GeckoView shell.

**Does background playback work?**

The app starts a foreground media service and requests audio focus, but live
behavior depends on the wrapped site and Android device.

**Is Spotify fully compatible?**

No. Spotify selectors are explicitly marked unverified against the live site.

**Can notifications control playback?**

Yes, in the implemented path, play/pause/previous/next messages are sent from
Android to the page through the WebExtension.

**What data does Ghost collect?**

No analytics or telemetry dependency is declared in `app/build.gradle`. The
wrapped site may collect its own data. See [docs/PRIVACY.md](docs/PRIVACY.md).

**Why is private mode not listed in settings?**

The Gecko session currently hardcodes private mode to `false`.

## Community

- [Contributing guide](CONTRIBUTING.md)
- [Code of conduct](CODE_OF_CONDUCT.md)
- [Security policy](SECURITY.md)
- [Support](SUPPORT.md)
- [Open an issue](https://github.com/BurntToastGod/-ghost-/issues)

## Project information

### License

No license file is present in the repository. Distribution and contribution
terms are therefore not explicitly defined; the repository owner must add an
approved license before others can safely reuse or redistribute the project.

### Third-party notices

- GeckoView is provided under Mozilla's licensing terms.
- AndroidX and Google-provided Android libraries are subject to their respective
  upstream licenses.
- Spotify and its web player are third-party services; this project is not
  represented here as affiliated with or endorsed by Spotify.

### Disclaimer

Ghost is independent application code. Compatibility with third-party websites
and media services can change without notice. Verify terms and security policies
for every wrapped service before use.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Building](docs/BUILDING.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)
- [Privacy](docs/PRIVACY.md)
- [Contributing](CONTRIBUTING.md)
- [Security](SECURITY.md)
- [Support](SUPPORT.md)
- [Changelog](CHANGELOG.md)
