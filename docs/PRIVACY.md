# Privacy

## Application behavior

Ghost stores the selected start URL in Android shared preferences and stores
uncaught exception text in app-private files. It creates an Android notification
channel and media session.

The verified Gradle dependencies declare no analytics SDK in
`app/build.gradle`. The app does not currently add an application-specific
analytics or telemetry layer.

## Wrapped websites

Every site opened by GeckoView may use cookies, local storage, scripts, and
network requests according to its own policy. Start-page settings do not add
private browsing; the Gecko session is configured with private mode disabled.

## Permissions

- Internet access is required to load web pages.
- Foreground-service permission supports media controls.
- Notification permission is required to display Android 13+ media controls.

## Third-party services

The default start page is Spotify's login page, and the content script includes
Spotify-oriented selectors. Privacy and data collection for that service are
controlled by Spotify and are outside this repository.
