const nativePort = browser.runtime.connectNative("ghost");

nativePort.onMessage.addListener((message) => {
  if (!message || typeof message.type !== "string") return;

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
