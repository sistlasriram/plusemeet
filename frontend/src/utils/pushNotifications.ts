import { chatApi } from '../api/chatApi';

export async function registerWebPushNotifications(): Promise<{
  status: 'granted' | 'denied' | 'unsupported';
  message: string;
}> {
  if (typeof window === 'undefined' || !('Notification' in window) || !('serviceWorker' in navigator)) {
    return { status: 'unsupported', message: 'Browser notifications are not supported here' };
  }

  const permission = await Notification.requestPermission();
  if (permission !== 'granted') {
    return { status: 'denied', message: 'Notification permission was denied' };
  }

  try {
    const registration = await navigator.serviceWorker.register('/firebase-messaging-sw.js');
    const vapidKey = import.meta.env.VITE_FIREBASE_VAPID_KEY as string | undefined;

    if (vapidKey && 'pushManager' in registration) {
      const existingSub = await registration.pushManager.getSubscription();
      const sub =
        existingSub ??
        (await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: vapidKey,
        }));
      await chatApi.registerFcmToken(JSON.stringify(sub.toJSON()));
      return { status: 'granted', message: 'Web push notifications enabled' };
    }

    const fallbackToken = `sw-ready-${registration.scope}`;
    await chatApi.registerFcmToken(fallbackToken);
    return { status: 'granted', message: 'Service worker registered for push alerts' };
  } catch {
    return { status: 'granted', message: 'Browser notifications enabled' };
  }
}
