# Architecture

## Runtime components

Ghost is a single Android application module with the package
`com.ghost.app`.

- `GhostApplication` creates the Gecko runtime lazily and installs notification
  channel and uncaught-exception handling.
- `MainActivity` creates the Gecko session, loads the WebExtension, handles
  popups, settings reload, and native messages.
- `GhostMediaService` is a foreground `MediaBrowserServiceCompat` and owns the
  Android media session, notification, and audio focus.
- `MediaCommandReceiver` turns notification broadcasts into service commands.
- `NotificationHelper` creates the media notification channel.
- `StartPageSettings` stores and validates the start URL.

## Browser and WebExtension flow

The bundled manifest registers a content script for all URLs and a background
script. The content script observes HTML media and `navigator.mediaSession`,
publishes metadata, and receives playback commands. The background script
maintains the native port and forwards messages to tabs.

```mermaid
sequenceDiagram
    participant Web as Wrapped page
    participant CS as Content script
    participant BG as Background script
    participant MA as MainActivity
    participant MS as GhostMediaService
    participant Android as Android media system

    Web->>CS: media and metadata changes
    CS->>BG: MEDIA_STATE
    BG->>MA: native port message
    MA->>MS: updatePlaybackState
    Android->>MS: play/pause/next/previous
    MS->>MA: command listener
    MA->>BG: native port command
    BG->>CS: browser message
    CS->>Web: click control or control media element
```

## Data boundaries

- Start URL: local shared preferences.
- Crash trace: app private files.
- Media metadata: in-memory plus Android media session.
- Web data: handled by GeckoView and the wrapped site.

## Limitations

- The Gecko session hardcodes private mode off.
- Seeking is not implemented.
- Spotify DOM selectors are explicitly unverified.
- Ad handling is marker-based and best effort.
