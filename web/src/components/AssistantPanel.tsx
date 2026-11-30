import React, { useState } from 'react';
import { ArrowRight, Mic, Send, Smartphone, Sparkles, Volume2 } from 'lucide-react';
import type { AssistantMessage } from '../types';
import type { AppTabId } from '../services/voiceCommands';

interface AssistantPanelProps {
  geminiConfigured: boolean;
  messages: AssistantMessage[];
  loading: boolean;
  onSendCommandOrPrompt: (text: string) => Promise<void>;
  onNavigate: (tab: AppTabId) => void;
  onStartVoice: () => void;
  listening: boolean;
  speechSupported: boolean;
}

const VOICE_EXAMPLES = [
  'Go to emergency contacts',
  'WhatsApp Mom saying I reached safely',
  'Go to Android APK',
  'Go to About page',
  'Open maps to pharmacy near me',
];

export const AssistantPanel: React.FC<AssistantPanelProps> = ({
  geminiConfigured,
  messages,
  loading,
  onSendCommandOrPrompt,
  onNavigate,
  onStartVoice,
  listening,
  speechSupported,
}) => {
  const [input, setInput] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || loading) return;
    setInput('');
    await onSendCommandOrPrompt(trimmed);
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
      <section className="card hero-card" aria-labelledby="dashboard-hero-heading">
        <div className="hero-grid">
          <div>
            <span className="eyebrow-badge">Voice-First Global Web Companion</span>
            <h2 id="dashboard-hero-heading" style={{ fontSize: '1.7rem', marginTop: '0.5rem' }}>
              Your Voice-Guided Companion to the GOPAL Android App
            </h2>
            <p className="lead-text">
              Built for <strong>elderly people and people with disabilities</strong>, GOPAL lets you navigate apps, call family, send WhatsApp messages, and manage medicine reminders using natural voice. This website is the global companion for exploring GOPAL, trying voice-first navigation, and accessing the upcoming Android APK.
            </p>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.65rem' }}>
              {speechSupported && (
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={onStartVoice}
                >
                  <Mic size={19} aria-hidden="true" />
                  {listening ? 'Listening... (Tap to Stop)' : 'Speak a Voice Command'}
                </button>
              )}
              <button
                type="button"
                className="btn"
                onClick={() => onNavigate('android')}
              >
                <Smartphone size={18} aria-hidden="true" />
                GOPAL Android APK & 82 Features
                <ArrowRight size={16} aria-hidden="true" />
              </button>
              <button type="button" className="btn" onClick={() => onNavigate('about')}>
                About & Problem Statement
              </button>
            </div>
          </div>

          <div className="hero-media">
            <img
              src="/images/hero-companion.jpg"
              alt="Smiling elderly grandmother sitting comfortably at home using voice commands on her smartphone"
              className="feature-image"
            />
          </div>
        </div>
      </section>

      <section className="card" aria-labelledby="assistant-heading">
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '0.5rem',
          }}
        >
          <div>
            <h2 id="assistant-heading">Voice & Assistant Console</h2>
            <p className="card-subtitle">
              Say or type a command to navigate pages, send a direct WhatsApp message, or ask GOPAL anything.
            </p>
          </div>
          <span className={`status-pill ${geminiConfigured ? 'ok' : ''}`}>
            <Sparkles size={14} aria-hidden="true" />
            {geminiConfigured ? 'Gemini Backend Ready' : 'Local / Offline Mode'}
          </span>
        </div>

        <div className="chips" role="group" aria-label="Try voice commands">
          {VOICE_EXAMPLES.map((cmd) => (
            <button
              key={cmd}
              type="button"
              className="chip"
              onClick={() => onSendCommandOrPrompt(cmd)}
            >
              “{cmd}”
            </button>
          ))}
        </div>

        <div className="chat-log" role="log" aria-live="polite" aria-label="Assistant conversation">
          {messages.map((msg) => (
            <div key={msg.id} className={`chat-bubble ${msg.role}`}>
              <div>{msg.text}</div>
              <div className="chat-meta">
                {msg.role === 'user' ? 'You' : `GOPAL (${msg.mode ?? 'local'})`}
                {msg.role === 'assistant' &&
                  typeof window !== 'undefined' &&
                  'speechSynthesis' in window && (
                    <button
                      type="button"
                      onClick={() => {
                        window.speechSynthesis.cancel();
                        window.speechSynthesis.speak(new SpeechSynthesisUtterance(msg.text));
                      }}
                      aria-label="Read response aloud"
                      style={{
                        marginLeft: '0.5rem',
                        background: 'none',
                        border: 'none',
                        color: 'inherit',
                        cursor: 'pointer',
                        padding: 0,
                        verticalAlign: 'middle',
                      }}
                    >
                      <Volume2 size={14} aria-hidden="true" />
                    </button>
                  )}
              </div>
            </div>
          ))}
          {loading && <div className="chat-bubble assistant">Thinking...</div>}
        </div>

        <form onSubmit={handleSubmit} style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
          <label htmlFor="assistant-input" className="skip-link">
            Type a voice command or question
          </label>
          <input
            id="assistant-input"
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder='Try "Go to emergency contacts" or "WhatsApp Mom saying hello"...'
            style={{ flex: '1 1 240px' }}
          />
          <button type="submit" className="btn btn-primary" disabled={loading || !input.trim()}>
            <Send size={18} aria-hidden="true" />
            Run / Send
          </button>
        </form>
      </section>
    </div>
  );
};
