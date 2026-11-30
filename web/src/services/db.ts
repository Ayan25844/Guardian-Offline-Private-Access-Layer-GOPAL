import type { AppSettings, Contact, Reminder } from '../types';

const DB_NAME = 'gopal-web-companion';
const DB_VERSION = 1;
const STORE_CONTACTS = 'contacts';
const STORE_REMINDERS = 'reminders';
const STORE_SETTINGS = 'settings';

export const DEFAULT_SETTINGS: AppSettings = {
  largeText: false,
  highContrast: false,
  voiceOutput: false,
  notificationsEnabled: true,
};

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB is not supported in this browser.'));
      return;
    }

    const request = indexedDB.open(DB_NAME, DB_VERSION);

    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_CONTACTS)) {
        const contactStore = db.createObjectStore(STORE_CONTACTS, { keyPath: 'id' });
        contactStore.createIndex('name', 'name', { unique: false });
      }
      if (!db.objectStoreNames.contains(STORE_REMINDERS)) {
        const reminderStore = db.createObjectStore(STORE_REMINDERS, { keyPath: 'id' });
        reminderStore.createIndex('dueAt', 'dueAt', { unique: false });
      }
      if (!db.objectStoreNames.contains(STORE_SETTINGS)) {
        db.createObjectStore(STORE_SETTINGS, { keyPath: 'key' });
      }
    };

    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('Failed to open IndexedDB.'));
  });
}

function runTx<T>(
  storeName: string,
  mode: IDBTransactionMode,
  executor: (store: IDBObjectStore) => IDBRequest<T>
): Promise<T> {
  return openDb().then(
    (db) =>
      new Promise<T>((resolve, reject) => {
        const tx = db.transaction(storeName, mode);
        const store = tx.objectStore(storeName);
        const req = executor(store);
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error ?? new Error('IndexedDB transaction failed.'));
        tx.oncomplete = () => db.close();
      })
  );
}

// Contacts
export async function listContacts(): Promise<Contact[]> {
  const items = await runTx<Contact[]>(STORE_CONTACTS, 'readonly', (s) => s.getAll());
  return items.sort((a, b) => {
    if (a.isFavorite !== b.isFavorite) return a.isFavorite ? -1 : 1;
    return a.name.localeCompare(b.name);
  });
}

export async function saveContact(contact: Contact): Promise<Contact> {
  await runTx(STORE_CONTACTS, 'readwrite', (s) => s.put(contact));
  return contact;
}

export async function deleteContact(id: string): Promise<void> {
  await runTx(STORE_CONTACTS, 'readwrite', (s) => s.delete(id));
}

// Reminders
export async function listReminders(): Promise<Reminder[]> {
  const items = await runTx<Reminder[]>(STORE_REMINDERS, 'readonly', (s) => s.getAll());
  return items.sort((a, b) => new Date(a.dueAt).getTime() - new Date(b.dueAt).getTime());
}

export async function saveReminder(reminder: Reminder): Promise<Reminder> {
  await runTx(STORE_REMINDERS, 'readwrite', (s) => s.put(reminder));
  return reminder;
}

export async function deleteReminder(id: string): Promise<void> {
  await runTx(STORE_REMINDERS, 'readwrite', (s) => s.delete(id));
}

// Settings
export async function loadSettings(): Promise<AppSettings> {
  try {
    const record = await runTx<{ key: string; value: AppSettings } | undefined>(
      STORE_SETTINGS,
      'readonly',
      (s) => s.get('preferences')
    );
    return record?.value ? { ...DEFAULT_SETTINGS, ...record.value } : DEFAULT_SETTINGS;
  } catch {
    return DEFAULT_SETTINGS;
  }
}

export async function saveSettings(settings: AppSettings): Promise<void> {
  await runTx(STORE_SETTINGS, 'readwrite', (s) =>
    s.put({ key: 'preferences', value: settings })
  );
}

// Backup & Clear
export async function exportLocalData(): Promise<{
  exportedAt: string;
  contacts: Contact[];
  reminders: Reminder[];
  settings: AppSettings;
}> {
  const [contacts, reminders, settings] = await Promise.all([
    listContacts(),
    listReminders(),
    loadSettings(),
  ]);
  return {
    exportedAt: new Date().toISOString(),
    contacts,
    reminders,
    settings,
  };
}

export async function clearAllLocalData(): Promise<void> {
  const db = await openDb();
  await Promise.all([
    new Promise<void>((resolve, reject) => {
      const tx = db.transaction([STORE_CONTACTS, STORE_REMINDERS, STORE_SETTINGS], 'readwrite');
      tx.objectStore(STORE_CONTACTS).clear();
      tx.objectStore(STORE_REMINDERS).clear();
      tx.objectStore(STORE_SETTINGS).clear();
      tx.oncomplete = () => {
        db.close();
        resolve();
      };
      tx.onerror = () => {
        db.close();
        reject(tx.error ?? new Error('Failed to clear IndexedDB.'));
      };
    }),
  ]);
}
