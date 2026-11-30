import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bell,
  Download,
  ExternalLink,
  Info,
  LayoutDashboard,
  Mic,
  MicOff,
  ScanText,
  Settings,
  Smartphone,
  Users,
  Wifi,
  WifiOff,
} from 'lucide-react';
import { AboutPanel } from './components/AboutPanel';
import { AndroidApkPanel } from './components/AndroidApkPanel';
import { AssistantPanel } from './components/AssistantPanel';
import { ContactsPanel } from './components/ContactsPanel';
import { OcrPanel } from './components/OcrPanel';
import { RemindersPanel } from './components/RemindersPanel';
import { SettingsAndAndroidPanel } from './components/SettingsAndAndroidPanel';
import { askAssistant, fetchHealthStatus, transcribeAudio } from './services/api';
import {
  DEFAULT_SETTINGS,
  deleteContact,
  deleteReminder,
  listContacts,
  listReminders,
  loadSettings,
  saveContact,
  saveReminder,
  saveSettings,
} from './services/db';
import {
  computeNextOccurrence,
  findDueReminders,
  showBrowserNotification,
} from './services/notifications';
import { parseVoiceCommand, type AppTabId } from './services/voiceCommands';
import type { AppSettings, AssistantMessage, Contact, Reminder } from './types';

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

interface SpeechRecognitionInstance {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  onresult: ((event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: ((event: { error?: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

function getSpeechRecognitionCtor(): (new () => SpeechRecognitionInstance) | null {
  if (typeof window === 'undefined') return null;
  const w = window as unknown as Record<string, unknown>;
  return (w.SpeechRecognition || w.webkitSpeechRecognition || null) as
    | (new () => SpeechRecognitionInstance)
    | null;
}

export const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<AppTabId>('dashboard');
  const [contacts, setContacts] = useState<Contact[]>([]);
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [geminiConfigured, setGeminiConfigured] = useState(false);
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [installPrompt, setInstallPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [dueAlert, setDueAlert] = useState<Reminder | null>(null);
  const [prefillReminderTitle, setPrefillReminderTitle] = useState<string>('');
  const [listening, setListening] = useState(false);
  const [voiceBanner, setVoiceBanner] = useState<{ text: string; actionUrl?: string; actionLabel?: string } | null>(null);
  const [assistantLoading, setAssistantLoading] = useState(false);
  const [messages, setMessages] = useState<AssistantMessage[]>([
    {
      id: 'welcome',
      role: 'assistant',
      text: 'Hello! I am GOPAL Web Companion. Speak or type commands like "Go to emergency contacts", "WhatsApp Mom saying I reached safely", or "Go to Android APK".',
      mode: 'local',
      timestamp: new Date().toISOString(),
    },
  ]);

  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const mediaTimerRef = useRef<number | null>(null);

  const mediaRecorderSupported =
    typeof navigator !== 'undefined' &&
    Boolean(navigator.mediaDevices?.getUserMedia) &&
    typeof MediaRecorder !== 'undefined';
  const speechSupported = Boolean(getSpeechRecognitionCtor()) || mediaRecorderSupported;

  const speakText = useCallback(
    (text: string, force = false) => {
      if ((!settings.voiceOutput && !force) || typeof window === 'undefined' || !('speechSynthesis' in window)) {
        return;
      }
      try {
        window.speechSynthesis.cancel();
        window.speechSynthesis.speak(new SpeechSynthesisUtterance(text));
      } catch {
        // Ignore speech synthesis errors on restricted browsers
      }
    },
    [settings.voiceOutput]
  );

  const refreshData = useCallback(async () => {
    try {
      const [c, r, s] = await Promise.all([listContacts(), listReminders(), loadSettings()]);
      setContacts(c);
      setReminders(r);
      setSettings(s);
    } catch {
      // IndexedDB unavailable in restricted environments
    }
  }, []);

  useEffect(() => {
    refreshData();
    fetchHealthStatus().then((health) => {
      if (health) setGeminiConfigured(health.geminiConfigured);
    });
  }, [refreshData]);

  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('large-text', settings.largeText);
    root.classList.toggle('high-contrast', settings.highContrast);
  }, [settings.largeText, settings.highContrast]);

  useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);
    const handleBeforeInstall = (e: Event) => {
      e.preventDefault();
      setInstallPrompt(e as BeforeInstallPromptEvent);
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    window.addEventListener('beforeinstallprompt', handleBeforeInstall);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
      window.removeEventListener('beforeinstallprompt', handleBeforeInstall);
    };
  }, []);

  useEffect(() => {
    const checkDue = async () => {
      const due = findDueReminders(reminders);
      if (due.length === 0) return;

      const first = due[0];
      setDueAlert(first);
      showBrowserNotification(`GOPAL Reminder: ${first.title}`, first.notes || 'Due now');

      const updated = { ...first, notified: true };
      await saveReminder(updated);
      await refreshData();
    };

    checkDue();
    const timer = window.setInterval(checkDue, 30_000);
    return () => window.clearInterval(timer);
  }, [reminders, refreshData]);

  const handleVoiceOrTextCommand = useCallback(
    async (rawText: string, fromVoice = false) => {
      const trimmed = rawText.trim();
      if (!trimmed) return;

      const userMsg: AssistantMessage = {
        id: crypto.randomUUID(),
        role: 'user',
        text: trimmed,
        timestamp: new Date().toISOString(),
      };
      setMessages((prev) => [...prev, userMsg]);

      const action = parseVoiceCommand(trimmed, contacts);

      if (action.type === 'navigate') {
        setActiveTab(action.tab);
        setVoiceBanner({ text: action.spokenReply });
        setMessages((prev) => [
          ...prev,
          {
            id: crypto.randomUUID(),
            role: 'assistant',
            text: action.spokenReply,
            mode: 'local',
            timestamp: new Date().toISOString(),
          },
        ]);
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'whatsapp') {
        window.open(action.url, '_blank', 'noopener,noreferrer');
        setVoiceBanner({
          text: action.spokenReply,
          actionUrl: action.url,
          actionLabel: 'Open WhatsApp Now',
        });
        setMessages((prev) => [
          ...prev,
          {
            id: crypto.randomUUID(),
            role: 'assistant',
            text: action.spokenReply,
            mode: 'local',
            timestamp: new Date().toISOString(),
          },
        ]);
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'whatsapp-missing-contact') {
        setActiveTab('contacts');
        setVoiceBanner({ text: action.spokenReply });
        setMessages((prev) => [
          ...prev,
          {
            id: crypto.randomUUID(),
            role: 'assistant',
            text: action.spokenReply,
            mode: 'local',
            timestamp: new Date().toISOString(),
          },
        ]);
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'call') {
        window.location.href = action.url;
        setVoiceBanner({ text: action.spokenReply, actionUrl: action.url, actionLabel: 'Dial Now' });
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'maps') {
        window.open(action.url, '_blank', 'noopener,noreferrer');
        setVoiceBanner({
          text: action.spokenReply,
          actionUrl: action.url,
          actionLabel: 'Open Google Maps',
        });
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'setting') {
        const next = { ...settings, [action.key]: action.value };
        setSettings(next);
        await saveSettings(next);
        setVoiceBanner({ text: action.spokenReply });
        speakText(action.spokenReply, fromVoice);
        return;
      }

      if (action.type === 'create-reminder') {
        await saveReminder({
          id: crypto.randomUUID(),
          title: action.title,
          dueAt: action.dueAt,
          category: action.category,
          repeat: 'none',
          completed: false,
          notified: false,
          createdAt: new Date().toISOString(),
        });
        await refreshData();
        setActiveTab('reminders');
        setVoiceBanner({ text: action.spokenReply });
        setMessages((prev) => [
          ...prev,
          {
            id: crypto.randomUUID(),
            role: 'assistant',
            text: action.spokenReply,
            mode: 'local',
            timestamp: new Date().toISOString(),
          },
        ]);
        speakText(action.spokenReply, fromVoice);
        return;
      }

      // General AI Assistant query
      setAssistantLoading(true);
      const reply = await askAssistant(action.prompt, [...messages, userMsg]);
      setAssistantLoading(false);
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          role: 'assistant',
          text: reply.reply,
          mode: reply.mode,
          timestamp: new Date().toISOString(),
        },
      ]);
      speakText(reply.reply, fromVoice);
    },
    [contacts, messages, settings, speakText]
  );

  const startMediaRecorderVoice = async () => {
    if (!mediaRecorderSupported) {
      setVoiceBanner({
        text: 'Microphone recording is not supported in this browser. Please type your command below.',
      });
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const chunks: BlobPart[] = [];
      const recorder = new MediaRecorder(stream);
      mediaRecorderRef.current = recorder;
      setListening(true);
      setVoiceBanner({
        text: 'Recording voice command (speak now — click Voice button again to stop, or wait 5s)...',
      });

      recorder.ondataavailable = (e) => {
        if (e.data && e.data.size > 0) chunks.push(e.data);
      };

      recorder.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop());
        mediaRecorderRef.current = null;
        if (mediaTimerRef.current) {
          window.clearTimeout(mediaTimerRef.current);
          mediaTimerRef.current = null;
        }
        setListening(false);

        const blob = new Blob(chunks, { type: recorder.mimeType || 'audio/webm' });
        if (blob.size === 0) {
          setVoiceBanner({ text: 'No audio was captured. Please try again.' });
          return;
        }

        setVoiceBanner({ text: 'Transcribing your voice command...' });
        const result = await transcribeAudio(blob);
        if (result.transcript && result.transcript.trim()) {
          await handleVoiceOrTextCommand(result.transcript.trim(), true);
        } else {
          setVoiceBanner({
            text:
              result.error ||
              'Could not transcribe audio. Ensure GEMINI_API_KEY is set in web/.env or use Chrome/Edge for built-in browser speech recognition.',
          });
        }
      };

      recorder.start();
      mediaTimerRef.current = window.setTimeout(() => {
        if (recorder.state === 'recording') {
          recorder.stop();
        }
      }, 5000);
    } catch {
      setListening(false);
      setVoiceBanner({
        text: 'Microphone access was denied or unavailable. Please allow microphone permission in your browser.',
      });
    }
  };

  const startGlobalVoice = () => {
    // Allow clicking again to stop an active MediaRecorder session immediately
    if (mediaRecorderRef.current && mediaRecorderRef.current.state === 'recording') {
      mediaRecorderRef.current.stop();
      return;
    }

    if (listening) return;

    const Ctor = getSpeechRecognitionCtor();
    if (!Ctor) {
      void startMediaRecorderVoice();
      return;
    }

    const recognition = new Ctor();
    recognition.lang = 'en-US';
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;

    let handledError = false;
    setListening(true);
    setVoiceBanner({ text: 'Listening... Speak your command now.' });

    recognition.onresult = (event) => {
      const transcript = event.results?.[0]?.[0]?.transcript;
      if (transcript) {
        void handleVoiceOrTextCommand(transcript, true);
      }
    };

    recognition.onerror = (event) => {
      handledError = true;
      setListening(false);
      const code = event?.error || 'unknown';

      if (code === 'network' || code === 'service-not-allowed') {
        // Brave and privacy-hardened browsers block Google's Web Speech endpoint -> fall back to MediaRecorder + /api/transcribe
        void startMediaRecorderVoice();
        return;
      }

      if (code === 'not-allowed') {
        setVoiceBanner({
          text: 'Microphone permission was denied. Please allow microphone access in your browser site settings.',
        });
      } else if (code === 'no-speech') {
        setVoiceBanner({
          text: 'No speech detected. Please tap Voice Navigate and speak clearly.',
        });
      } else if (code === 'audio-capture') {
        setVoiceBanner({
          text: 'No microphone was found on this device.',
        });
      } else {
        setVoiceBanner({
          text: `Browser speech recognition stopped (${code}). Try typing your command or using Chrome/Edge.`,
        });
      }
    };

    recognition.onend = () => {
      if (!handledError) {
        setListening(false);
      }
    };

    try {
      recognition.start();
    } catch {
      setListening(false);
      void startMediaRecorderVoice();
    }
  };

  const handleInstallClick = async () => {
    if (!installPrompt) return;
    await installPrompt.prompt();
    await installPrompt.userChoice;
    setInstallPrompt(null);
  };

  const handleSaveContact = async (c: Contact) => {
    await saveContact(c);
    await refreshData();
  };

  const handleDeleteContact = async (id: string) => {
    await deleteContact(id);
    await refreshData();
  };

  const handleSaveReminder = async (r: Reminder) => {
    await saveReminder(r);
    await refreshData();
  };

  const handleDeleteReminder = async (id: string) => {
    await deleteReminder(id);
    await refreshData();
  };

  const handleCompleteAlert = async (rem: Reminder) => {
    const next = computeNextOccurrence(rem);
    await saveReminder(next);
    setDueAlert(null);
    await refreshData();
  };

  const handleUpdateSettings = async (next: AppSettings) => {
    setSettings(next);
    await saveSettings(next);
  };

  const tabs: { id: AppTabId; label: string; icon: React.ReactNode }[] = [
    { id: 'dashboard', label: 'Dashboard', icon: <LayoutDashboard size={17} aria-hidden="true" /> },
    { id: 'android', label: 'Android APK', icon: <Smartphone size={17} aria-hidden="true" /> },
    { id: 'about', label: 'About', icon: <Info size={17} aria-hidden="true" /> },
    { id: 'contacts', label: `Emergency Contacts (${contacts.length})`, icon: <Users size={17} aria-hidden="true" /> },
    { id: 'reminders', label: `Reminders (${reminders.filter((r) => !r.completed).length})`, icon: <Bell size={17} aria-hidden="true" /> },
    { id: 'ocr', label: 'Medicine OCR', icon: <ScanText size={17} aria-hidden="true" /> },
    { id: 'settings', label: 'Settings', icon: <Settings size={17} aria-hidden="true" /> },
  ];

  return (
    <div className="app-shell">
      <a href="#main-content" className="skip-link">
        Skip to main content
      </a>

      <header className="app-header">
        <div className="header-inner">
          <div className="brand">
            <div className="brand-mark" aria-hidden="true">
              G
            </div>
            <div>
              <h1>GOPAL Web Companion</h1>
              <p>Voice-First Companion for Elderly & Differently-Abled Users</p>
            </div>
          </div>

          <div className="header-actions">
            <span className={`status-pill ${isOnline ? 'ok' : ''}`}>
              {isOnline ? <Wifi size={14} aria-hidden="true" /> : <WifiOff size={14} aria-hidden="true" />}
              {isOnline ? 'Online' : 'Offline Mode'}
            </span>
            {installPrompt && (
              <button type="button" className="btn btn-sm btn-primary" onClick={handleInstallClick}>
                <Download size={15} aria-hidden="true" />
                Install App
              </button>
            )}
          </div>
        </div>
      </header>

      <div className="voice-command-bar" role="region" aria-label="Global Voice Navigation">
        <div className="voice-command-inner">
          {speechSupported ? (
            <button
              type="button"
              className={`voice-mic-btn ${listening ? 'listening' : ''}`}
              onClick={startGlobalVoice}
            >
              {listening ? <MicOff size={18} aria-hidden="true" /> : <Mic size={18} aria-hidden="true" />}
              {listening ? 'Listening... (Tap to Stop)' : 'Voice Navigate'}
            </button>
          ) : (
            <span className="status-pill">Voice Navigation (Use Chrome/Edge Mic or Console)</span>
          )}
          <span style={{ fontSize: '0.88rem', color: 'var(--text-secondary)' }}>
            Try saying: <strong>“Go to emergency contacts”</strong>,{' '}
            <strong>“WhatsApp Mom saying I am fine”</strong>, or <strong>“Go to Android APK”</strong>
          </span>
        </div>
      </div>

      <nav className="nav-bar" aria-label="Primary sections">
        <div className="nav-tabs" role="tablist">
          {tabs.map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={activeTab === tab.id}
              className="nav-tab"
              onClick={() => setActiveTab(tab.id)}
            >
              {tab.icon}
              {tab.label}
            </button>
          ))}
        </div>
      </nav>

      <main id="main-content" className="main-content">
        {voiceBanner && (
          <div className="banner info" role="status" aria-live="polite">
            <span>{voiceBanner.text}</span>
            <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
              {voiceBanner.actionUrl && (
                <a
                  className="btn btn-sm btn-primary"
                  href={voiceBanner.actionUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <ExternalLink size={14} aria-hidden="true" />
                  {voiceBanner.actionLabel || 'Open'}
                </a>
              )}
              <button type="button" className="btn btn-sm" onClick={() => setVoiceBanner(null)}>
                Dismiss
              </button>
            </div>
          </div>
        )}

        {dueAlert && (
          <div className="banner" role="alert">
            <div>
              <strong>Reminder Due:</strong> {dueAlert.title}
              {dueAlert.notes ? ` — ${dueAlert.notes}` : ''}
            </div>
            <div style={{ display: 'flex', gap: '0.5rem' }}>
              <button
                type="button"
                className="btn btn-sm btn-primary"
                onClick={() => handleCompleteAlert(dueAlert)}
              >
                Mark Done
              </button>
              <button type="button" className="btn btn-sm" onClick={() => setDueAlert(null)}>
                Dismiss
              </button>
            </div>
          </div>
        )}

        {activeTab === 'dashboard' && (
          <AssistantPanel
            geminiConfigured={geminiConfigured}
            messages={messages}
            loading={assistantLoading}
            onSendCommandOrPrompt={(txt) => handleVoiceOrTextCommand(txt, false)}
            onNavigate={setActiveTab}
            onStartVoice={startGlobalVoice}
            listening={listening}
            speechSupported={speechSupported}
          />
        )}
        {activeTab === 'android' && <AndroidApkPanel />}
        {activeTab === 'about' && <AboutPanel onNavigateAndroid={() => setActiveTab('android')} />}
        {activeTab === 'contacts' && (
          <ContactsPanel
            contacts={contacts}
            onSave={handleSaveContact}
            onDelete={handleDeleteContact}
          />
        )}
        {activeTab === 'reminders' && (
          <RemindersPanel
            reminders={reminders}
            prefillTitle={prefillReminderTitle}
            onSave={handleSaveReminder}
            onDelete={handleDeleteReminder}
          />
        )}
        {activeTab === 'ocr' && (
          <OcrPanel
            onCreateReminderFromText={(title) => {
              setPrefillReminderTitle(title);
              setActiveTab('reminders');
            }}
          />
        )}
        {activeTab === 'settings' && (
          <SettingsAndAndroidPanel
            settings={settings}
            onUpdateSettings={handleUpdateSettings}
            onDataCleared={refreshData}
          />
        )}
      </main>

      <footer className="app-footer">
        GOPAL Web Companion • Created by <strong>Anisha Chakraborty</strong> &{' '}
        <strong>Ayan Chatterjee</strong> • Independent Browser Companion (Android app download coming soon).
      </footer>
    </div>
  );
};
