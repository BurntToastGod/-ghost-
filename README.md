# Spotifuck

Spotifuck is an Android GeckoView app for the official Spotify web player.
Sign-in, account creation, and third-party sign-in are handled by Spotify's
first-party pages inside the app; Spotifuck does not collect account credentials.

## Project layout

```text
app/
  build.gradle
  src/main/
    AndroidManifest.xml
    java/com/ghost/app/
      GhostApplication.kt
      MainActivity.kt
      GhostMediaService.kt
      MediaCommandReceiver.kt
      NotificationHelper.kt
    res/
      drawable/ic_ghost.xml
      layout/activity_main.xml
      values/strings.xml
      xml/network_security_config.xml
    assets/extension/
      manifest.json
      background.js
      content.js
.gitignore
build.gradle
gradle.properties
settings.gradle
```

## Configure the wrapped site

The app opens Spotify's official sign-in page by default; sign-in, account
creation, and third-party authentication stay within Spotify's pages. Launch `MainActivity` with the
`com.ghost.app.START_URL` string extra to choose another HTTP or HTTPS URL.

Use the red logo button in the app bar to open **App settings**. The **Start**
button controls the foreground media service; while it is running, the toolbar
also shows refresh and stop controls. Settings are saved locally.

The extension runs on pages and reads the standard Media Session API and HTML
audio/video elements. To support site-specific play, next, or previous controls,
set the corresponding CSS selectors (`playPause`, `play`, `pause`, `next`, and
`previous`) in `SITE_CONTROLS` at the top of
`app/src/main/assets/extension/content.js`. HTTPS interception is intentionally
not supported.

## Build

Open the repository in Android Studio with Android SDK 35 installed, then
build the `app` module. GeckoView's Android artifacts are resolved from
Mozilla's Maven repository.
