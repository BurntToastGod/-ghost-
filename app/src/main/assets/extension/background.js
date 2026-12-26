const nativePort = browser.runtime.connectNative("ghost");
let currentSettings = null;

nativePort.onMessage.addListener((message) => {
  if (!message || typeof message.type !== "string") return;

  if (message.type === "SETTINGS") {
    currentSettings = message;
  }

  if (message.type === "CLEAR_CACHE" || message.type === "CLEAR_BROWSER_DATA") {
    const dataTypes = message.type === "CLEAR_CACHE"
      ? { cache: true }
      : {
        cache: true,
        cacheStorage: true,
        cookies: true,
        indexedDB: true,
        localStorage: true,
        serviceWorkers: true
      };
    browser.browsingData.remove({}, dataTypes).then(
      () => nativePort.postMessage({ type: "CLEAR_DATA_RESULT", success: true }),
      (error) => {
        console.error("Could not clear browser data:", error);
        nativePort.postMessage({ type: "CLEAR_DATA_RESULT", success: false });
      }
    );
    return;
  }

  browser.tabs.query({}).then((tabs) => {
    for (const tab of tabs) {
      if (tab.id !== undefined) {
        browser.tabs.sendMessage(tab.id, message).catch(() => {});
      }
    }
  });
});

nativePort.onDisconnect.addListener(() => {
  const error = browser.runtime.lastError;
  if (error) console.error("Native bridge disconnected:", error.message);
});

browser.runtime.onMessage.addListener((message) => {
  if (message?.type === "MEDIA_STATE") {
    nativePort.postMessage(message);
  }
});

browser.tabs.onUpdated.addListener((tabId, changeInfo) => {
  if (changeInfo.status === "complete" && currentSettings) {
    browser.tabs.sendMessage(tabId, currentSettings).catch(() => {});
  }
});
