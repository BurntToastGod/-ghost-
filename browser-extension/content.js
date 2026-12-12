// content.js
function getMediaState() {
  // Prefer Media Session if Spotify exposes it
  if (navigator.mediaSession?.metadata) {
    const m = navigator.mediaSession.metadata;
    return {
      track: m.title,
      artist: m.artist,
      artwork: m.artwork?.[0]?.src,
      isPlaying: navigator.mediaSession.playbackState === "playing"
    };
  }

  // Fallback scraping (keep selectors in one place so they’re easy to update)
  const track = document.querySelector('[data-testid="context-item-info-title"]')?.textContent?.trim();
  const artist = document.querySelector('[data-testid="context-item-info-artist"]')?.textContent?.trim();
  const artwork = document.querySelector('img[data-testid="cover-art-image"]')?.src;
  const isPlaying = !!document.querySelector('[data-testid="control-button-pause"]');

  return track ? { track, artist, artwork, isPlaying } : null;
}

const observer = new MutationObserver(() => {
  const state = getMediaState();
  if (state) {
    browser.runtime.sendMessage({ type: "MEDIA_STATE", payload: state });
  }
});

observer.observe(document.documentElement, { childList: true, subtree: true });

// Commands from native
browser.runtime.onMessage.addListener((msg) => {
  if (msg.type === "PLAY_PAUSE") {
    document.querySelector('[data-testid="control-button-play"], [data-testid="control-button-pause"]')?.click();
  } else if (msg.type === "NEXT") {
    document.querySelector('[data-testid="control-button-skip-forward"]')?.click();
  } else if (msg.type === "PREV") {
    document.querySelector('[data-testid="control-button-skip-back"]')?.click();
  }
});