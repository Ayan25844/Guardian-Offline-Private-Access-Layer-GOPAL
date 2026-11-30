import { describe, expect, it } from 'vitest';
import {
  buildEmailUrl,
  buildMapsUrl,
  buildPhoneUrl,
  buildWhatsAppUrl,
} from '../src/services/quickActions';
import { computeNextOccurrence, findDueReminders } from '../src/services/notifications';
import type { Reminder } from '../src/types';

describe('Quick Actions URL builders', () => {
  it('builds sanitized tel, WhatsApp, Maps, and mailto URLs', () => {
    expect(buildPhoneUrl('+91 98765-43210')).toBe('tel:+919876543210');
    expect(buildWhatsAppUrl('+91 98765 43210', 'Hi there')).toBe(
      'https://wa.me/919876543210?text=Hi%20there'
    );
    expect(buildMapsUrl('pharmacy near me')).toBe(
      'https://www.google.com/maps/search/?api=1&query=pharmacy%20near%20me'
    );
    expect(buildEmailUrl('doc@example.com', 'Follow up')).toBe(
      'mailto:doc%40example.com?subject=Follow+up'
    );
  });
});

describe('Reminder notification helpers', () => {
  it('detects due unnotified reminders and computes next occurrence', () => {
    const past = new Date(Date.now() - 10_000).toISOString();
    const future = new Date(Date.now() + 60_000).toISOString();

    const rPast: Reminder = {
      id: '1',
      title: 'Past Med',
      dueAt: past,
      category: 'medicine',
      repeat: 'daily',
      completed: false,
      notified: false,
      createdAt: past,
    };
    const rFuture: Reminder = {
      ...rPast,
      id: '2',
      dueAt: future,
    };

    const due = findDueReminders([rPast, rFuture]);
    expect(due).toHaveLength(1);
    expect(due[0].id).toBe('1');

    const next = computeNextOccurrence(rPast);
    expect(next.completed).toBe(false);
    expect(new Date(next.dueAt).getTime()).toBeGreaterThan(new Date(past).getTime());
  });
});
