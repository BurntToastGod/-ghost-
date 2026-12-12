// background.js
const BLOCKED = [
  "googleadservices",
  "doubleclick.net",
  "googletagmanager",
  "spotify.com/logging",
  "spotify.com/melody",
  "spclient.wg.spotify.com/ads",
  // add more as you discover them
];

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (BLOCKED.some(b => details.url.includes(b))) {
      return { cancel: true };
    }
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

// Relay content → native
browser.runtime.onMessage.addListener((msg, sender) => {
  if (msg.type === "MEDIA_STATE") {
    browser.runtime.sendNativeMessage("ghost", msg);
  }
});