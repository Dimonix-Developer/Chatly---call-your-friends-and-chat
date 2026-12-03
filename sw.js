self.addEventListener("install", event => {
  self.skipWaiting();
});

self.addEventListener("activate", event => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("notificationclick", event => {
  const data = event.notification.data || {};
  const target = new URL(data.url || "./", self.registration.scope);

  // Передаём действие странице приложения. Для ответа на звонок страница
  // попросит пользователя подтвердить действие кнопкой внутри Chatly:
  // браузер не всегда разрешает включать микрофон из фонового уведомления.
  if (data.callId && (event.action === "accept" || event.action === "reject")) {
    target.searchParams.set("incomingCall", data.callId);
    target.searchParams.set("callAction", event.action);
  }
  if (data.messageId && event.action === "reply") {
    target.searchParams.set("reply", "1");
  }

  event.notification.close();
  event.waitUntil((async () => {
    // Открываем URL с параметрами действия напрямую. Переиспользование
    // старой вкладки через navigate() на Android иногда теряло параметры.
    return await self.clients.openWindow(target.href);
  })());
});
