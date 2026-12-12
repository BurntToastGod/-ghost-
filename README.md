# ghost-

Music streaming app tool.

## Project layout

```text
browser-extension/
  manifest.json
  background.js
  content.js
android/
  GhostActivity.kt
```

The browser extension files belong together because the manifest refers to
`background.js` and `content.js` by their relative paths. `GhostActivity.kt`
contains the Android GeckoView integration.
