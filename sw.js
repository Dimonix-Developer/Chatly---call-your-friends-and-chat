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

    if (appWindow && typeof appWindow.navigate === "function") {
      try {
        const navigatedWindow = await appWindow.navigate(target.href);
        if (navigatedWindow) {
          await navigatedWindow.focus();
          return;
        }
      } catch (error) {
        // Если существующее окно не удалось перенаправить, открываем чат отдельно.
      }
    }

    // Надёжный fallback: не оставляем пользователя на главной странице,
    // если переход через WindowClient.navigate не удался.
    await self.clients.openWindow(target.href);
  })());
});
