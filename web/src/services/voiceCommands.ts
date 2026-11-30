import type { Contact, ReminderCategory } from '../types';
import { buildMapsUrl, buildPhoneUrl, buildWhatsAppUrl } from './quickActions';

export type AppTabId =
  | 'dashboard'
  | 'android'
  | 'about'
  | 'contacts'
  | 'reminders'
  | 'ocr'
  | 'settings';

export type VoiceAction =
  | { type: 'navigate'; tab: AppTabId; spokenReply: string }
  | {
      type: 'whatsapp';
      contactName?: string;
      phone: string;
      message: string;
      url: string;
      spokenReply: string;
    }
  | {
      type: 'whatsapp-missing-contact';
      target: string;
      message: string;
      spokenReply: string;
    }
  | { type: 'call'; contactName?: string; phone: string; url: string; spokenReply: string }
  | { type: 'maps'; query: string; url: string; spokenReply: string }
  | { type: 'setting'; key: 'largeText' | 'highContrast'; value: boolean; spokenReply: string }
  | {
      type: 'create-reminder';
      title: string;
      dueAt: string;
      category: ReminderCategory;
      spokenReply: string;
    }
  | { type: 'assistant'; prompt: string };

const TAB_ROUTES: Array<{ tab: AppTabId; label: string; patterns: RegExp[] }> = [
  {
    tab: 'contacts',
    label: 'Emergency & Local Contacts',
    patterns: [
      /\b(emergency\s+contacts?|family\s+contacts?|contacts?\s+page|contacts?)\b/i,
    ],
  },
  {
    tab: 'android',
    label: 'GOPAL Android APK',
    patterns: [
      /\b(android\s+apk|apk\s+page|apk\s+features?|get\s+gopal|download\s+android|android\s+app|features?\s+list)\b/i,
    ],
  },
  {
    tab: 'about',
    label: 'About GOPAL',
    patterns: [
      /\b(about\s+page|about\s+gopal|about|problem\s+statement|creators?|who\s+made)\b/i,
    ],
  },
  {
    tab: 'reminders',
    label: 'Reminders',
    patterns: [/\b(reminders?\s+page|my\s+reminders?|reminders?)\b/i],
  },
  {
    tab: 'ocr',
    label: 'Medicine OCR',
    patterns: [/\b(medicine\s+ocr|prescription\s+ocr|scan\s+medicine|ocr\s+page|ocr)\b/i],
  },
  {
    tab: 'settings',
    label: 'Privacy & Settings',
    patterns: [/\b(settings?\s+page|privacy\s+settings?|settings?)\b/i],
  },
  {
    tab: 'dashboard',
    label: 'Dashboard',
    patterns: [/\b(dashboard|home\s+page|main\s+page|home|assistant\s+dashboard)\b/i],
  },
];

export function findContactMatch(target: string, contacts: Contact[]): Contact | undefined {
  const q = target.trim().toLowerCase();
  if (!q) return undefined;

  const exact = contacts.find(
    (c) =>
      c.name.toLowerCase() === q ||
      (c.relationship && c.relationship.toLowerCase() === q)
  );
  if (exact) return exact;

  return contacts.find(
    (c) =>
      c.name.toLowerCase().includes(q) ||
      q.includes(c.name.toLowerCase()) ||
      (c.relationship && q.includes(c.relationship.toLowerCase()))
  );
}

function extractPhoneDigits(raw: string): string {
  const digits = raw.replace(/\D/g, '');
  return digits.length >= 7 ? digits : '';
}

export function parseVoiceCommand(rawInput: string, contacts: Contact[]): VoiceAction {
  const text = rawInput.trim();
  const lower = text.toLowerCase();

  // 1. Direct WhatsApp voice command (no typing or clicks required)
  // Examples:
  // - "WhatsApp Mom saying I reached safely"
  // - "Send WhatsApp message to 9876543210 saying please call me"
  // - "WhatsApp Dr Sharma Hello doctor"
  const waMatchSaying = text.match(
    /^(?:send\s+(?:a\s+)?)?whatsapp(?:\s+message)?(?:\s+to)?\s+(.+?)\s+(?:saying|that|message|:)\s+(.+)$/i
  );
  if (waMatchSaying) {
    const target = waMatchSaying[1].trim();
    const message = waMatchSaying[2].trim();
    return resolveWhatsAppAction(target, message, contacts);
  }

  const waMatchTo = text.match(
    /^(?:send\s+(?:a\s+)?)?whatsapp(?:\s+message)?\s+(.+?)\s+to\s+([a-zA-Z0-9+\s.-]+)$/i
  );
  if (waMatchTo) {
    const message = waMatchTo[1].trim();
    const target = waMatchTo[2].trim();
    return resolveWhatsAppAction(target, message, contacts);
  }

  const waMatchSimple = text.match(/^whatsapp\s+([+\d\s-]{7,}|[a-zA-Z]+)\s+(.+)$/i);
  if (waMatchSimple) {
    const target = waMatchSimple[1].trim();
    const message = waMatchSimple[2].trim();
    return resolveWhatsAppAction(target, message, contacts);
  }

  // 2. Direct Call voice command
  const callMatch = text.match(/^(?:please\s+)?call\s+(.+)$/i);
  if (callMatch) {
    const target = callMatch[1].trim();
    const contact = findContactMatch(target, contacts);
    const phone = contact?.phone || extractPhoneDigits(target);
    if (phone) {
      const url = buildPhoneUrl(phone);
      const label = contact?.name || phone;
      return {
        type: 'call',
        contactName: contact?.name,
        phone,
        url,
        spokenReply: `Calling ${label} now.`,
      };
    }
  }

  // 3. Direct Maps voice command
  const mapsMatch = text.match(/^(?:open\s+maps\s+(?:to|for)|find\s+on\s+maps|navigate\s+to)\s+(.+)$/i);
  if (mapsMatch) {
    const query = mapsMatch[1].trim();
    return {
      type: 'maps',
      query,
      url: buildMapsUrl(query),
      spokenReply: `Opening Google Maps for ${query}.`,
    };
  }

  // 4. Accessibility toggles via voice
  if (/\b(enable|turn on)\s+large\s+text\b/i.test(lower)) {
    return {
      type: 'setting',
      key: 'largeText',
      value: true,
      spokenReply: 'Large text mode enabled.',
    };
  }
  if (/\b(disable|turn off)\s+large\s+text\b/i.test(lower)) {
    return {
      type: 'setting',
      key: 'largeText',
      value: false,
      spokenReply: 'Large text mode turned off.',
    };
  }
  if (/\b(enable|turn on)\s+high\s+contrast\b/i.test(lower)) {
    return {
      type: 'setting',
      key: 'highContrast',
      value: true,
      spokenReply: 'High contrast theme enabled.',
    };
  }
  if (/\b(disable|turn off)\s+high\s+contrast\b/i.test(lower)) {
    return {
      type: 'setting',
      key: 'highContrast',
      value: false,
      spokenReply: 'High contrast theme turned off.',
    };
  }

  // 4.5. Natural-Language Reminder Creation
  const reminderAction = tryParseReminderCommand(text);
  if (reminderAction) {
    return reminderAction;
  }

  // 5. Voice Page Navigation ("go to emergency contacts", "open about", etc.)
  const isNavIntent =
    /\b(go\s+to|open|show|navigate\s+to|take\s+me\s+to|switch\s+to|view)\b/i.test(lower) ||
    TAB_ROUTES.some((r) => r.patterns.some((p) => p.test(lower)) && lower.split(/\s+/).length <= 4);

  if (isNavIntent) {
    for (const route of TAB_ROUTES) {
      if (route.patterns.some((p) => p.test(lower))) {
        return {
          type: 'navigate',
          tab: route.tab,
          spokenReply: `Opening ${route.label}.`,
        };
      }
    }
  }

  // 6. Fallback to Assistant
  return { type: 'assistant', prompt: text };
}

function resolveWhatsAppAction(
  target: string,
  message: string,
  contacts: Contact[]
): VoiceAction {
  const contact = findContactMatch(target, contacts);
  const phone = contact?.phone || extractPhoneDigits(target);

  if (!phone) {
    return {
      type: 'whatsapp-missing-contact',
      target,
      message,
      spokenReply: `I could not find a phone number for ${target}. Please add them in Emergency Contacts or speak their phone number.`,
    };
  }

  const url = buildWhatsAppUrl(phone, message);
  const label = contact?.name || phone;
  return {
    type: 'whatsapp',
    contactName: contact?.name,
    phone,
    message,
    url,
    spokenReply: `Opening WhatsApp to send "${message}" to ${label}.`,
  };
}

function inferReminderCategory(title: string): ReminderCategory {
  const lower = title.toLowerCase();
  if (/\b(medicine|pill|tablet|capsule|syrup|dose|vitamin|insulin|medication)\b/.test(lower)) {
    return 'medicine';
  }
  if (/\b(doctor|clinic|hospital|appointment|checkup|dentist)\b/.test(lower)) {
    return 'appointment';
  }
  return 'task';
}

function tryParseReminderCommand(text: string): VoiceAction | null {
  const isReminderIntent =
    /^(?:please\s+)?(?:remind\s+me|set\s+(?:a\s+)?reminder|add\s+(?:a\s+)?reminder|create\s+(?:a\s+)?reminder)\b/i.test(
      text
    );
  if (!isReminderIntent) return null;

  let body = text
    .replace(
      /^(?:please\s+)?(?:remind\s+me|set\s+(?:a\s+)?reminder|add\s+(?:a\s+)?reminder|create\s+(?:a\s+)?reminder)\s*/i,
      ''
    )
    .trim();

  if (!body) return null;

  const now = new Date();
  let dueDate: Date | null = null;

  // Pattern A: "in 10 minutes" / "in 2 hours"
  const durationMatch = body.match(/\bin\s+(\d+)\s*(minutes?|mins?|hours?|hrs?)\b/i);
  if (durationMatch) {
    const amount = Number(durationMatch[1]);
    const unit = durationMatch[2].toLowerCase();
    dueDate = new Date(
      now.getTime() + (unit.startsWith('h') ? amount * 3600_000 : amount * 60_000)
    );
    body = body.replace(durationMatch[0], ' ').trim();
  }

  // Pattern B: "tomorrow"
  const hasTomorrow = /\btomorrow\b/i.test(body);
  if (hasTomorrow) {
    body = body.replace(/\btomorrow\b/i, ' ').trim();
  }

  // Pattern C: "at 8 PM" / "at 7:30 am" / "for 9:15 pm" / "at 20:00"
  const timeMatch = body.match(/\b(?:at|for)\s+(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?\b/i);
  if (!dueDate && timeMatch) {
    let hours = Number(timeMatch[1]);
    const mins = Number(timeMatch[2] ?? '0');
    const meridiem = (timeMatch[3] || '').replace(/\./g, '').toLowerCase();

    if (meridiem === 'pm' && hours < 12) hours += 12;
    if (meridiem === 'am' && hours === 12) hours = 0;

    if (hours >= 0 && hours <= 23 && mins >= 0 && mins <= 59) {
      const candidate = new Date(now);
      candidate.setHours(hours, mins, 0, 0);
      if (hasTomorrow) {
        candidate.setDate(candidate.getDate() + 1);
      } else if (candidate.getTime() <= now.getTime()) {
        // If time already passed today, schedule for tomorrow
        candidate.setDate(candidate.getDate() + 1);
      }
      dueDate = candidate;
      body = body.replace(timeMatch[0], ' ').trim();
    }
  } else if (!dueDate && hasTomorrow) {
    const candidate = new Date(now);
    candidate.setDate(candidate.getDate() + 1);
    candidate.setHours(9, 0, 0, 0);
    dueDate = candidate;
  }

  if (!dueDate) {
    // Default to 15 minutes from now if no time was spoken
    dueDate = new Date(now.getTime() + 15 * 60_000);
  }

  // Clean up leading connectors like "to ", "for ", "about ", "that "
  const cleanedTitle = body
    .replace(/^(?:to|for|about|that)\s+/i, '')
    .replace(/\s{2,}/g, ' ')
    .trim();

  if (!cleanedTitle) return null;

  const title = cleanedTitle.charAt(0).toUpperCase() + cleanedTitle.slice(1);
  const category = inferReminderCategory(title);
  const dueIso = dueDate.toISOString();
  const formatted = dueDate.toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });

  return {
    type: 'create-reminder',
    title,
    dueAt: dueIso,
    category,
    spokenReply: `Reminder set: "${title}" for ${formatted}.`,
  };
}
