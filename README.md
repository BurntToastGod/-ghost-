# Ghost

Ghost is a generic Android web-wrapper framework built with GeckoView. It is
not tied to a particular streaming service or website.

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

The app opens `https://example.com` by default. Launch `MainActivity` with the
`com.ghost.app.START_URL` string extra to choose another HTTP or HTTPS URL.

Use the hamburger button in the app bar to open **App settings**. The drawer
lets you change the start URL, switch between desktop and mobile viewports,
and enable private browsing. Settings are saved locally and applied when the
page is reloaded.

The extension runs on all sites and reads the standard Media Session API and
HTML audio/video elements. To support site-specific play, next, or previous
controls, set the corresponding CSS selectors (`playPause`, `play`, `pause`,
`next`, and `previous`) in `SITE_CONTROLS` at the top of
`app/src/main/assets/extension/content.js`.

## Build

Open the repository in Android Studio with Android SDK 35 installed, then
build the `app` module. GeckoView's Android artifacts are resolved from
Mozilla's Maven repository.
