import React, { useEffect, useState } from 'react';
import { Bell, BellRing, CheckCircle2, Circle, PlusCircle, Trash2 } from 'lucide-react';
import {
  getNotificationPermission,
  requestNotificationPermission,
} from '../services/notifications';
import type { Reminder, ReminderCategory, ReminderRepeat } from '../types';

interface RemindersPanelProps {
  reminders: Reminder[];
  prefillTitle?: string;
  onSave: (reminder: Reminder) => Promise<void>;
  onDelete: (id: string) => Promise<void>;
}

function defaultDateTimeLocal(): string {
  const d = new Date(Date.now() + 15 * 60 * 1000);
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 16);
}

export const RemindersPanel: React.FC<RemindersPanelProps> = ({
  reminders,
  prefillTitle,
  onSave,
  onDelete,
}) => {
  const [title, setTitle] = useState(prefillTitle || '');
  const [dueAt, setDueAt] = useState(defaultDateTimeLocal());
  const [category, setCategory] = useState<ReminderCategory>(prefillTitle ? 'medicine' : 'task');
  const [repeat, setRepeat] = useState<ReminderRepeat>('none');
  const [notes, setNotes] = useState('');
  const [permission, setPermission] = useState(getNotificationPermission());

  useEffect(() => {
    if (prefillTitle) {
      setTitle(prefillTitle);
      setCategory('medicine');
    }
  }, [prefillTitle]);

  const handleRequestNotifications = async () => {
    const result = await requestNotificationPermission();
    setPermission(result);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !dueAt) return;

    await onSave({
      id: crypto.randomUUID(),
      title: title.trim(),
      dueAt: new Date(dueAt).toISOString(),
      category,
      repeat,
      notes: notes.trim() || undefined,
      completed: false,
      notified: false,
      createdAt: new Date().toISOString(),
    });

    setTitle('');
    setNotes('');
    setDueAt(defaultDateTimeLocal());
  };

  return (
    <section className="card" aria-labelledby="reminders-heading">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
        <div>
          <h2 id="reminders-heading">Reminders (IndexedDB)</h2>
          <p className="card-subtitle">
            Local browser reminders with optional desktop/browser notifications while open.
          </p>
        </div>
        {permission === 'default' && (
          <button type="button" className="btn" onClick={handleRequestNotifications}>
            <BellRing size={18} aria-hidden="true" />
            Enable Browser Notifications
          </button>
        )}
        {permission === 'granted' && (
          <span className="status-pill ok">
            <Bell size={14} aria-hidden="true" />
            Notifications Allowed
          </span>
        )}
        {permission === 'denied' && (
          <span className="status-pill">Notifications Blocked in Browser</span>
        )}
        {permission === 'unsupported' && (
          <span className="status-pill">In-App Alerts Only</span>
        )}
      </div>

      <form onSubmit={handleSubmit} className="form-grid" aria-label="Add reminder">
        <div className="field">
          <label htmlFor="rem-title">Reminder Title *</label>
          <input
            id="rem-title"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="e.g. Take Vitamin D after lunch"
            required
          />
        </div>
        <div className="field">
          <label htmlFor="rem-due">Date & Time *</label>
          <input
            id="rem-due"
            type="datetime-local"
            value={dueAt}
            onChange={(e) => setDueAt(e.target.value)}
            required
          />
        </div>
        <div className="field">
          <label htmlFor="rem-cat">Category</label>
          <select
            id="rem-cat"
            value={category}
            onChange={(e) => setCategory(e.target.value as ReminderCategory)}
          >
            <option value="medicine">Medicine</option>
            <option value="appointment">Appointment</option>
            <option value="task">Everyday Task</option>
            <option value="general">General</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="rem-repeat">Repeat</label>
          <select
            id="rem-repeat"
            value={repeat}
            onChange={(e) => setRepeat(e.target.value as ReminderRepeat)}
          >
            <option value="none">Once</option>
            <option value="daily">Daily</option>
            <option value="weekly">Weekly</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="rem-notes">Notes</label>
          <input
            id="rem-notes"
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Dosage or location"
          />
        </div>
        <div className="field" style={{ justifyContent: 'flex-end' }}>
          <button type="submit" className="btn btn-primary">
            <PlusCircle size={18} aria-hidden="true" />
            Save Reminder
          </button>
        </div>
      </form>

      <div className="list-stack" role="list" aria-label="Saved reminders">
        {reminders.length === 0 ? (
          <p style={{ color: 'var(--text-secondary)' }}>
            No reminders scheduled yet.
          </p>
        ) : (
          reminders.map((rem) => (
            <div
              key={rem.id}
              className={`item-row ${rem.completed ? 'completed' : ''}`}
              role="listitem"
            >
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', fontWeight: 700 }}>
                  <span style={{ textDecoration: rem.completed ? 'line-through' : 'none' }}>
                    {rem.title}
                  </span>
                  <span className="status-pill">{rem.category}</span>
                  {rem.repeat !== 'none' && <span className="status-pill">{rem.repeat}</span>}
                </div>
                <div style={{ color: 'var(--text-secondary)', fontSize: '0.88rem' }}>
                  {new Date(rem.dueAt).toLocaleString()}
                  {rem.notes ? ` • ${rem.notes}` : ''}
                </div>
              </div>
              <div className="item-actions">
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => onSave({ ...rem, completed: !rem.completed })}
                >
                  {rem.completed ? (
                    <>
                      <Circle size={15} aria-hidden="true" />
                      Reopen
                    </>
                  ) : (
                    <>
                      <CheckCircle2 size={15} aria-hidden="true" />
                      Complete
                    </>
                  )}
                </button>
                <button
                  type="button"
                  className="btn btn-sm btn-danger"
                  onClick={() => onDelete(rem.id)}
                  aria-label={`Delete reminder ${rem.title}`}
                >
                  <Trash2 size={15} aria-hidden="true" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </section>
  );
};
