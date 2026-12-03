self.addEventListener("install", event => {
  self.skipWaiting();
});

self.addEventListener("activate", event => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("notificationclick", event => {
  event.notification.close();

  const data = event.notification.data || {};
  const target = new URL(data.url || "./", self.registration.scope);

  // Кнопки звонка и ответа передают действие в страницу чата.
  if (data.callId && (event.action === "accept" || event.action === "reject")) {
    target.searchParams.set("incomingCall", data.callId);
    target.searchParams.set("callAction", event.action);
  }
  if (data.messageId && event.action === "reply") {
    target.searchParams.set("reply", "1");
  }

  const targetUrl = target.href;

  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({
      type: "window",
      includeUncontrolled: true
    });

    // Сначала используем уже открытое окно Chatly, чтобы не создавать
    // лишнюю вкладку браузера при нажатии на уведомление.
    const appWindows = windows.filter(client => {
      try {
        return new URL(client.url).origin === self.location.origin;
      } catch {
        return false;
      }
    });

    const client = appWindows.find(item => {
      try {
        return new URL(item.url).pathname === target.pathname;
      } catch {
        return false;
      }
    }) || appWindows[0];

    if (client) {
      try {
        if (client.url !== targetUrl && "navigate" in client) {
          await client.navigate(targetUrl);
        }
        return await client.focus();
      } catch (error) {
        // Если существующее окно нельзя переиспользовать, открываем Chatly.
      }
    }

    return self.clients.openWindow(targetUrl);
  })());
});
