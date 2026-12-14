# Ghost project notes

- Ghost = GeckoView wrapper for open.spotify.com. Extension: app/src/main/assets/extension (manifest.json MV2, content.js, background.js), id ghost-bridge@example.com.
- MainActivity.kt: session uses USER_AGENT_MODE_DESKTOP (changed from mobile), mobile viewport. Both activities call setDecorFitsSystemWindows(false) with an inset listener (edge-to-edge fix).
- SITE_CONTROLS in content.js uses control-button-playpause / skip-forward / skip-back data-testid selectors. Unverified against live site.
- Native media: GhostMediaService (MediaBrowserServiceCompat) + MediaCommandReceiver for notification actions.
- Known gap: webRequest blocking in GeckoView is unverified; prefer page-level hooks.
- Build: run_task assemble:app:debug (about 3 min).
