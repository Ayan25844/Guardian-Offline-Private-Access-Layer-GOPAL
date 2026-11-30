import { beforeEach, describe, expect, it } from 'vitest';
import {
  clearAllLocalData,
  deleteContact,
  deleteReminder,
  exportLocalData,
  listContacts,
  listReminders,
  saveContact,
  saveReminder,
} from '../src/services/db';

describe('IndexedDB local storage', () => {
  beforeEach(async () => {
    await clearAllLocalData();
  });

  it('saves, sorts priority contacts first, and deletes contacts', async () => {
    const now = new Date().toISOString();
    await saveContact({
      id: 'c1',
      name: 'Zara',
      phone: '+911111111111',
      isFavorite: false,
      createdAt: now,
      updatedAt: now,
    });
    await saveContact({
      id: 'c2',
      name: 'Dr. Rao',
      phone: '+912222222222',
      isFavorite: true,
      createdAt: now,
      updatedAt: now,
    });

    const all = await listContacts();
    expect(all).toHaveLength(2);
    expect(all[0].id).toBe('c2');

    await deleteContact('c2');
    const afterDelete = await listContacts();
    expect(afterDelete).toHaveLength(1);
    expect(afterDelete[0].id).toBe('c1');
  });

  it('saves, lists, exports, and deletes reminders', async () => {
    const due = new Date(Date.now() + 60_000).toISOString();
    await saveReminder({
      id: 'r1',
      title: 'Take Blood Pressure Pill',
      dueAt: due,
      category: 'medicine',
      repeat: 'daily',
      completed: false,
      createdAt: new Date().toISOString(),
    });

    const reminders = await listReminders();
    expect(reminders).toHaveLength(1);
    expect(reminders[0].title).toBe('Take Blood Pressure Pill');

    const exported = await exportLocalData();
    expect(exported.reminders).toHaveLength(1);

    await deleteReminder('r1');
    expect(await listReminders()).toHaveLength(0);
  });
});
