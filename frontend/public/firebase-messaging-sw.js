/* PulseMeet Web Push / FCM Service Worker */
self.addEventListener('push', (event) => {
  let payload = {};
  try {
    payload = event.data ? event.data.json() : {};
  } catch (_err) {
    payload = { notification: { title: 'PulseMeet', body: 'New message received' } };
  }

  const notification = payload.notification || {};
  const data = payload.data || {};
  const title = notification.title || 'PulseMeet';
  const options = {
    body: notification.body || 'You have a new message',
    icon: '/vite.svg',
    data: {
      chatId: data.chatId || '',
      url: data.url || (data.chatId ? `/?chatId=${encodeURIComponent(data.chatId)}` : '/'),
    },
  };

  event.waitUntil(self.registration.showNotification(title, options));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const targetUrl = (event.notification.data && event.notification.data.url) || '/';

  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clientList) => {
      for (const client of clientList) {
        if ('focus' in client) {
          client.navigate(targetUrl);
          return client.focus();
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    })
  );
});
