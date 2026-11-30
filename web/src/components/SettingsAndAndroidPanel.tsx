import React, { useState } from 'react';
import { Download, ShieldCheck, Smartphone, Trash2 } from 'lucide-react';
import { clearAllLocalData, exportLocalData } from '../services/db';
import type { AppSettings } from '../types';

interface SettingsAndAndroidPanelProps {
  settings: AppSettings;
  onUpdateSettings: (next: AppSettings) => Promise<void>;
  onDataCleared: () => Promise<void>;
}

export const SettingsAndAndroidPanel: React.FC<SettingsAndAndroidPanelProps> = ({
  settings,
  onUpdateSettings,
  onDataCleared,
}) => {
  const [statusMsg, setStatusMsg] = useState('');

  const handleExport = async () => {
    const data = await exportLocalData();
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `gopal-web-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(url);
    setStatusMsg('Local backup exported.');
  };

  const handleClear = async () => {
    if (!window.confirm('Clear all local contacts, reminders, and settings from this browser?')) {
      return;
    }
    await clearAllLocalData();
    await onDataCleared();
    setStatusMsg('All local browser data cleared.');
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
      <section className="card" aria-labelledby="settings-heading">
        <h2 id="settings-heading">Privacy & Accessibility Settings</h2>
        <p className="card-subtitle">
          Customize readability, voice playback, and manage your local IndexedDB data.
        </p>

        <div className="list-stack" style={{ marginTop: 0 }}>
          <label className="item-row" style={{ cursor: 'pointer' }}>
            <span>
              <strong>Large Text Mode</strong>
              <br />
              <small style={{ color: 'var(--text-secondary)' }}>
                Increases base font size across the entire web companion.
              </small>
            </span>
            <input
              type="checkbox"
              checked={settings.largeText}
              onChange={(e) => onUpdateSettings({ ...settings, largeText: e.target.checked })}
              style={{ width: '22px', height: '22px', minHeight: 'auto' }}
            />
          </label>

          <label className="item-row" style={{ cursor: 'pointer' }}>
            <span>
              <strong>High Contrast Theme</strong>
              <br />
              <small style={{ color: 'var(--text-secondary)' }}>
                Maximizes text and border contrast for low-vision accessibility.
              </small>
            </span>
            <input
              type="checkbox"
              checked={settings.highContrast}
              onChange={(e) => onUpdateSettings({ ...settings, highContrast: e.target.checked })}
              style={{ width: '22px', height: '22px', minHeight: 'auto' }}
            />
          </label>

          <label className="item-row" style={{ cursor: 'pointer' }}>
            <span>
              <strong>Auto-Read Assistant Replies</strong>
              <br />
              <small style={{ color: 'var(--text-secondary)' }}>
                Uses browser speech synthesis to read assistant answers aloud.
              </small>
            </span>
            <input
              type="checkbox"
              checked={settings.voiceOutput}
              onChange={(e) => onUpdateSettings({ ...settings, voiceOutput: e.target.checked })}
              style={{ width: '22px', height: '22px', minHeight: 'auto' }}
            />
          </label>
        </div>

        <div className="banner info" style={{ marginTop: '1rem' }}>
          <div style={{ display: 'flex', alignItems: 'flex-start', gap: '0.6rem' }}>
            <ShieldCheck size={22} aria-hidden="true" style={{ flexShrink: 0, marginTop: '2px' }} />
            <div>
              <strong>Privacy Guarantee:</strong> Your Contacts and Reminders are stored solely in your browser’s IndexedDB. GOPAL Web Companion does not access your Android phone, SMS, or device contacts, and never exposes API keys to the browser.
            </div>
          </div>
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.65rem', marginTop: '1rem' }}>
          <button type="button" className="btn" onClick={handleExport}>
            <Download size={18} aria-hidden="true" />
            Export Local Backup (JSON)
          </button>
          <button type="button" className="btn btn-danger" onClick={handleClear}>
            <Trash2 size={18} aria-hidden="true" />
            Clear All Local Data
          </button>
        </div>
        {statusMsg && (
          <p role="status" style={{ marginTop: '0.75rem', fontWeight: 600 }}>
            {statusMsg}
          </p>
        )}
      </section>

      <section className="card" aria-labelledby="android-reserved-heading">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.35rem' }}>
          <Smartphone size={22} aria-hidden="true" />
          <h2 id="android-reserved-heading" style={{ margin: 0 }}>
            Get GOPAL for Android
          </h2>
        </div>
        <div className="reserved-box">
          <p style={{ margin: '0 0 0.35rem', fontWeight: 700 }}>
            Android app download coming soon.
          </p>
          <p style={{ margin: 0, color: 'var(--text-secondary)', fontSize: '0.92rem' }}>
            The native GOPAL Android application is the primary offline product and is currently in active development. This section is reserved for the official signed release APK once approved.
          </p>
        </div>
      </section>
    </div>
  );
};
