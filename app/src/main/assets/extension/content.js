const SITE_CONTROLS = {
  playPause: "",
  play: "",
  pause: "",
  next: "",
  previous: ""
};

let lastPublishedState = "";
let publishTimer;
const observedMedia = new WeakSet();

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

function startObserving() {
  observeMediaElements();
  const observer = new MutationObserver((records) => {
    for (const record of records) {
      for (const node of record.addedNodes) {
        if (node instanceof Element) {
          observeMediaElements(node.matches("audio, video") ? node.parentElement ?? node : node);
        }
      }
    }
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
