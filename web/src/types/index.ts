export interface Contact {
  id: string;
  name: string;
  phone: string;
  email?: string;
  relationship?: string;
  notes?: string;
  isFavorite: boolean;
  createdAt: string;
  updatedAt: string;
}

export type ReminderCategory = 'medicine' | 'appointment' | 'task' | 'general';
export type ReminderRepeat = 'none' | 'daily' | 'weekly';

export interface Reminder {
  id: string;
  title: string;
  dueAt: string; // ISO string
  category: ReminderCategory;
  repeat: ReminderRepeat;
  notes?: string;
  completed: boolean;
  notified?: boolean;
  createdAt: string;
}

export interface AssistantMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  mode?: 'gemini' | 'local' | 'local-fallback';
  timestamp: string;
}

export interface AppSettings {
  largeText: boolean;
  highContrast: boolean;
  voiceOutput: boolean;
  notificationsEnabled: boolean;
}

export interface OcrScanResult {
  text: string;
  engine: 'gemini-vision' | 'tesseract-offline';
  confidence?: number;
  scannedAt: string;
}
