import { describe, expect, it } from 'vitest';
import { parseVoiceCommand } from '../src/services/voiceCommands';
import type { Contact } from '../src/types';

const SAMPLE_CONTACTS: Contact[] = [
  {
    id: 'c1',
    name: 'Mom',
    phone: '+91 98765 43210',
    relationship: 'Mother',
    isFavorite: true,
    createdAt: '2026-01-01T00:00:00.000Z',
    updatedAt: '2026-01-01T00:00:00.000Z',
  },
];

describe('Voice-first command router', () => {
  it('navigates to emergency contacts, android apk, and about pages via voice', () => {
    const navContacts = parseVoiceCommand('Go to emergency contacts', SAMPLE_CONTACTS);
    expect(navContacts.type).toBe('navigate');
    if (navContacts.type === 'navigate') {
      expect(navContacts.tab).toBe('contacts');
    }

    const navAndroid = parseVoiceCommand('Open Android APK page', SAMPLE_CONTACTS);
    expect(navAndroid.type).toBe('navigate');
    if (navAndroid.type === 'navigate') {
      expect(navAndroid.tab).toBe('android');
    }

    const navAbout = parseVoiceCommand('Go to about page', SAMPLE_CONTACTS);
    expect(navAbout.type).toBe('navigate');
    if (navAbout.type === 'navigate') {
      expect(navAbout.tab).toBe('about');
    }
  });

  it('builds direct WhatsApp handoff URL from voice without typing or clicks', () => {
    const action = parseVoiceCommand('WhatsApp Mom saying I reached safely', SAMPLE_CONTACTS);
    expect(action.type).toBe('whatsapp');
    if (action.type === 'whatsapp') {
      expect(action.url).toBe('https://wa.me/919876543210?text=I%20reached%20safely');
    }
  });

  it('reports missing contact cleanly when target is not saved', () => {
    const action = parseVoiceCommand('WhatsApp Uncle saying hello', SAMPLE_CONTACTS);
    expect(action.type).toBe('whatsapp-missing-contact');
  });

  it('creates reminders from natural-language voice commands', () => {
    const dur = parseVoiceCommand('Remind me in 20 minutes to take medicine', SAMPLE_CONTACTS);
    expect(dur.type).toBe('create-reminder');
    if (dur.type === 'create-reminder') {
      expect(dur.title).toBe('Take medicine');
      expect(dur.category).toBe('medicine');
    }

    const atTime = parseVoiceCommand('Set a reminder at 8:30 PM to call Mom', SAMPLE_CONTACTS);
    expect(atTime.type).toBe('create-reminder');
    if (atTime.type === 'create-reminder') {
      expect(atTime.title).toBe('Call Mom');
    }
  });
});
