import type { Reminder } from '../types';

export function isNotificationSupported(): boolean {
  return typeof window !== 'undefined' && 'Notification' in window;
}

export function getNotificationPermission(): NotificationPermission | 'unsupported' {
  if (!isNotificationSupported()) return 'unsupported';
  return Notification.permission;
}

export async function requestNotificationPermission(): Promise<NotificationPermission | 'unsupported'> {
  if (!isNotificationSupported()) return 'unsupported';
  try {
    return await Notification.requestPermission();
  } catch {
    return Notification.permission;
  }
}

export function showBrowserNotification(title: string, body: string): boolean {
  if (!isNotificationSupported() || Notification.permission !== 'granted') {
    return false;
  }
  try {
    new Notification(title, {
      body,
      icon: '/icons/gopal-icon.svg',
      tag: `gopal-reminder-${title}`,
    });
    return true;
  } catch {
    return false;
  }
}

export function findDueReminders(reminders: Reminder[], nowMs = Date.now()): Reminder[] {
  return reminders.filter((r) => {
    if (r.completed || r.notified) return false;
    const dueMs = new Date(r.dueAt).getTime();
    return Number.isFinite(dueMs) && dueMs <= nowMs;
  });
}

export function computeNextOccurrence(reminder: Reminder): Reminder {
  const currentDue = new Date(reminder.dueAt);
  if (reminder.repeat === 'daily') {
    currentDue.setDate(currentDue.getDate() + 1);
    return { ...reminder, dueAt: currentDue.toISOString(), completed: false, notified: false };
  }
  if (reminder.repeat === 'weekly') {
    currentDue.setDate(currentDue.getDate() + 7);
    return { ...reminder, dueAt: currentDue.toISOString(), completed: false, notified: false };
  }
  return { ...reminder, completed: true };
}
