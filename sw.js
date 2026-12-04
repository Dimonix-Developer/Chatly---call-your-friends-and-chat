self.addEventListener("install", event => {
  self.skipWaiting();
});

self.addEventListener("activate", event => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("notificationclick", event => {
  const data = event.notification.data || {};
  const target = new URL(data.url || "./", self.registration.scope);

  if (data.callId && (event.action === "accept" || event.action === "reject")) {
    target.searchParams.set("incomingCall", data.callId);
    target.searchParams.set("callAction", event.action);
  }
  if (data.messageId && event.action === "reply") {
    target.searchParams.set("reply", "1");
  }

  event.notification.close();
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({
      type: "window",
      includeUncontrolled: true
    });
    const appWindow = windows.find(client =>
      new URL(client.url).origin === target.origin &&
      new URL(client.url).pathname.startsWith(new URL(self.registration.scope).pathname)
    );

    if (appWindow) {
      try {
        if (typeof appWindow.navigate === "function") {
          await appWindow.navigate(target.href);
          await appWindow.focus();
          return;
        }
      } catch (error) {
        // Если навигация существующего окна недоступна, попробуем открыть адрес отдельно.
      }
      appWindow.postMessage({
        type: "CHATLY_NOTIFICATION_CLICK",
        url: target.href
      });
      await appWindow.focus();
      return;
    }

    await self.clients.openWindow(target.href);
  })());
});
