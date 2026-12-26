// Spotify web player control buttons. Unverified against the live site; adjust if they stop matching.
const SITE_CONTROLS = {
  playPause: 'button[data-testid="control-button-playpause"]',
  play: 'button[data-testid="control-button-playpause"][aria-label="Play"]',
  pause: 'button[data-testid="control-button-playpause"][aria-label="Pause"]',
  next: 'button[data-testid="control-button-skip-forward"]',
  previous: 'button[data-testid="control-button-skip-back"]'
};

let lastPublishedState = "";
let publishTimer;
const observedMedia = new WeakSet();
let appearanceSettings = {
  guiHackMode: "MOBILE_CSS_JS",
  forceEnglish: false,
  autoCloseNowPlaying: false
};
let originalDocumentLanguage;
let attemptedClosePath;

function applyAppearanceSettings() {
  if (originalDocumentLanguage === undefined) {
    originalDocumentLanguage = document.documentElement?.lang || "";
  }
  const mobileMode = appearanceSettings.guiHackMode === "MOBILE_CSS_JS";
  document.documentElement?.setAttribute("data-ghost-mobile", String(mobileMode));
  const styleId = "ghost-mobile-tweaks";
  let style = document.getElementById(styleId);
  if (mobileMode) {
    if (!style) {
      style = document.createElement("style");
      style.id = styleId;
      style.textContent = `
        html, body { max-width: 100vw !important; overflow-x: hidden !important; }
        #main { min-width: 0 !important; }
      `;
      (document.head || document.documentElement).appendChild(style);
    }
  } else {
    style?.remove();
  }
  if (appearanceSettings.forceEnglish) {
    document.documentElement.lang = "en";
  } else {
    document.documentElement.lang = originalDocumentLanguage;
  }
  closeNowPlayingViewIfRequested();
}

function closeNowPlayingViewIfRequested() {
  if (!appearanceSettings.autoCloseNowPlaying || !/\/now-playing(?:\/|$)/i.test(location.pathname)) {
    return;
  }
  if (attemptedClosePath === location.pathname) return;
  attemptedClosePath = location.pathname;
  const closeButton = document.querySelector(
    'button[data-testid="close-button"], button[aria-label="Close"]'
  );
  closeButton?.click();
}

function activeMedia() {
  const media = [...document.querySelectorAll("audio, video")];
  return media.find((element) => !element.paused && !element.ended) ??
    media.find((element) => !element.ended) ??
    null;
}

function metaContent(selector) {
  return document.querySelector(selector)?.getAttribute("content")?.trim() || "";
}

function getMediaState() {
  const media = activeMedia();
  const metadata = navigator.mediaSession?.metadata;
  if (!media && !metadata) return null;

  return {
    track: metadata?.title || metaContent('meta[property="og:title"]') || document.title || "Unknown",
    artist: metadata?.artist || metaContent('meta[name="author"]') || "Unknown",
    artwork: metadata?.artwork?.[0]?.src || metaContent('meta[property="og:image"]') || "",
    isPlaying: media ? !media.paused && !media.ended :
      navigator.mediaSession?.playbackState === "playing",
    position: media && Number.isFinite(media.currentTime) ?
      Math.round(media.currentTime * 1000) : 0
  };
}

function publishMediaState() {
  const state = getMediaState();
  if (!state) return;

  const serialized = JSON.stringify(state);
  if (serialized === lastPublishedState) return;
  lastPublishedState = serialized;
  browser.runtime.sendMessage({ type: "MEDIA_STATE", payload: state });
}

function schedulePublish() {
  clearTimeout(publishTimer);
  publishTimer = setTimeout(publishMediaState, 250);
}

function observeMediaElements(root = document) {
  for (const media of root.querySelectorAll?.("audio, video") ?? []) {
    if (observedMedia.has(media)) continue;
    observedMedia.add(media);
    for (const eventName of ["play", "pause", "ended", "loadedmetadata", "timeupdate"]) {
      media.addEventListener(eventName, schedulePublish, { passive: true });
    }
  }
}

function clickSiteControl(selector) {
  if (!selector) return false;
  const control = document.querySelector(selector);
  if (!control) return false;
  control.click();
  return true;
}

function playMedia(media) {
  if (clickSiteControl(SITE_CONTROLS.play)) return;
  if (media?.paused) {
    media.play().catch((error) => console.warn("Media playback was rejected:", error));
  }
}

function pauseMedia(media) {
  if (clickSiteControl(SITE_CONTROLS.pause)) return;
  if (media && !media.paused) media.pause();
}

function handleCommand(message) {
  if (message?.type === "SETTINGS") {
    appearanceSettings = {
      guiHackMode: message.guiHackMode || "NONE",
      forceEnglish: message.forceEnglish === true,
      autoCloseNowPlaying: message.autoCloseNowPlaying === true
    };
    applyAppearanceSettings();
    return;
  }
  const media = activeMedia();
  switch (message?.type) {
    case "PLAY":
      playMedia(media);
      break;
    case "PAUSE":
      pauseMedia(media);
      break;
    case "PLAY_PAUSE":
      if (clickSiteControl(SITE_CONTROLS.playPause)) return;
      if (media && !media.paused) {
        pauseMedia(media);
      } else {
        playMedia(media);
      }
      break;
    case "NEXT":
      clickSiteControl(SITE_CONTROLS.next);
      break;
    case "PREV":
      clickSiteControl(SITE_CONTROLS.previous);
      break;
  }
}

browser.runtime.onMessage.addListener(handleCommand);

// Soft ad handling: mute and skip ad playback in the page. This never blocks network hosts,
// so music CDNs (*.scdn.co, *.spotifycdn.com) keep working.
const AD_MARKERS = [
  '[data-testid="ad-badge"]',
  '[data-testid="context-item-info-ad"]',
  'a[href*="adclick"]'
];
let mutedForAd = false;
let skippedForAd = false;

function isAdPlaying() {
  return AD_MARKERS.some((selector) => document.querySelector(selector) !== null);
}

function handleAdState() {
  const media = activeMedia();
  const adActive = isAdPlaying();
  if (adActive && media) {
    if (!mutedForAd) {
      mutedForAd = true;
      media.muted = true;
    }
    // Skip at most once per ad, so a false match cannot skip through the queue.
    if (!skippedForAd) {
      skippedForAd = clickSiteControl(SITE_CONTROLS.next);
    }
  } else {
    skippedForAd = false;
    if (mutedForAd) {
      mutedForAd = false;
      if (media) media.muted = false;
    }
  }
}

function startObserving() {
  observeMediaElements();
  setInterval(handleAdState, 1000);
  const observer = new MutationObserver((records) => {
    for (const record of records) {
      for (const node of record.addedNodes) {
        if (node instanceof Element) {
          observeMediaElements(node.matches("audio, video") ? node.parentElement ?? node : node);
        }
      }
    }
    closeNowPlayingViewIfRequested();
    schedulePublish();
  });
  observer.observe(document.documentElement, { childList: true, subtree: true });
  schedulePublish();
}

if (document.documentElement) {
  startObserving();
} else {
  document.addEventListener("DOMContentLoaded", startObserving, { once: true });
}
