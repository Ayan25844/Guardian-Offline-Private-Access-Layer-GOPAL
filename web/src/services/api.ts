import type { AssistantMessage } from '../types';

export interface HealthStatus {
  status: string;
  geminiConfigured: boolean;
  model: string | null;
}

export async function fetchHealthStatus(): Promise<HealthStatus | null> {
  try {
    const res = await fetch('/api/health');
    if (!res.ok) return null;
    return (await res.json()) as HealthStatus;
  } catch {
    return null;
  }
}

export async function askAssistant(
  prompt: string,
  history: AssistantMessage[]
): Promise<{ reply: string; mode: 'gemini' | 'local' | 'local-fallback' }> {
  try {
    const res = await fetch('/api/assistant', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        prompt,
        history: history.map((m) => ({ role: m.role, text: m.text })),
      }),
    });
    if (!res.ok) {
      throw new Error(`HTTP ${res.status}`);
    }
    const data = await res.json();
    return {
      reply: data.reply,
      mode: data.mode || 'local',
    };
  } catch {
    return {
      reply:
        'You appear to be offline or the companion backend is unreachable. Your local Contacts, Reminders, offline OCR, and Quick Actions continue to work in your browser.',
      mode: 'local-fallback',
    };
  }
}

export async function tryServerOcr(file: File): Promise<{ text: string | null; mode: string }> {
  try {
    const formData = new FormData();
    formData.append('image', file);
    const res = await fetch('/api/ocr', {
      method: 'POST',
      body: formData,
    });
    if (!res.ok) return { text: null, mode: 'client-only' };
    return (await res.json()) as { text: string | null; mode: string };
  } catch {
    return { text: null, mode: 'client-only' };
  }
}

export async function transcribeAudio(
  audioBlob: Blob
): Promise<{ transcript: string | null; error?: string }> {
  try {
    const formData = new FormData();
    formData.append('audio', audioBlob, 'voice-command.webm');
    const res = await fetch('/api/transcribe', {
      method: 'POST',
      body: formData,
    });
    const data = await res.json();
    if (!res.ok) {
      return { transcript: null, error: data?.error || `HTTP ${res.status}` };
    }
    return { transcript: data?.transcript || '' };
  } catch {
    return { transcript: null, error: 'Network error contacting /api/transcribe.' };
  }
}
