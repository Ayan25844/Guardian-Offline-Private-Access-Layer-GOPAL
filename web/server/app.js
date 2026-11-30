import express from 'express';
import cors from 'cors';
import multer from 'multer';
import path from 'node:path';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const distDir = path.resolve(__dirname, '../dist');

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 10 * 1024 * 1024 },
  fileFilter: (_req, file, cb) => {
    if (file.mimetype && file.mimetype.startsWith('image/')) {
      cb(null, true);
    } else {
      cb(new Error('Only image files are supported for prescription OCR.'));
    }
  },
});

const audioUpload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 10 * 1024 * 1024 },
  fileFilter: (_req, file, cb) => {
    if (file.mimetype && file.mimetype.startsWith('audio/')) {
      cb(null, true);
    } else {
      cb(new Error('Only audio files are supported for voice transcription.'));
    }
  },
});

const SYSTEM_INSTRUCTION = [
  'You are GOPAL Web Companion, a calm, clear, and helpful everyday assistant running in a web browser.',
  'Keep answers concise, practical, and easy to read.',
  'Do not claim to access the user’s Android phone, SMS, contacts, or system settings directly — remind them if needed that contacts and reminders are stored locally in their browser.',
  'For medical or prescription questions, provide clear informational help and remind the user to verify dosages with their doctor or pharmacist.',
].join(' ');

function buildLocalFallbackReply(prompt) {
  const q = String(prompt || '').toLowerCase();

  if (q.includes('remind') || q.includes('medicine') || q.includes('pill')) {
    return 'You can add a medicine or task reminder in the Reminders tab. GOPAL stores your reminders locally in your browser and can alert you with browser notifications while this tab is open.';
  }
  if (q.includes('contact') || q.includes('call') || q.includes('whatsapp') || q.includes('email')) {
    return 'You can save emergency or everyday contacts in the Contacts tab, or use Quick Actions to start a Phone call, WhatsApp message, Maps search, or Email right from your browser.';
  }
  if (q.includes('prescription') || q.includes('ocr') || q.includes('scan') || q.includes('label')) {
    return 'Open the Medicine OCR tab to upload or take a photo of a prescription or medicine label. Text extraction runs directly in your browser using offline-capable OCR.';
  }
  if (q.includes('android') || q.includes('apk') || q.includes('app')) {
    return 'The GOPAL Android app is the primary product. Download links in the "Get GOPAL for Android" section are currently reserved and coming soon.';
  }

  return 'I am currently running in Offline / Local Assistant mode (no Gemini API key configured on the server). You can still manage local Contacts, set Reminders, scan prescriptions with offline OCR, and launch Quick Actions for Phone, WhatsApp, Maps, and Email.';
}

function getModelCandidates(preferredModel) {
  return Array.from(
    new Set(
      [
        preferredModel,
        'gemini-3.5-flash-lite',
        'gemini-3.5-flash',
        'gemini-2.5-flash',
        'gemini-2.0-flash',
      ].filter(Boolean)
    )
  );
}

async function callGeminiWithFallback(apiKey, preferredModel, buildBody) {
  const candidates = getModelCandidates(preferredModel);
  let lastError = null;

  for (const model of candidates) {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;
    const response = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(buildBody()),
    });

    if (response.ok) {
      const data = await response.json();
      return { data, model };
    }

    const errText = await response.text().catch(() => '');
    lastError = new Error(`Gemini API error (${response.status} on ${model}): ${errText.slice(0, 200)}`);

    // Retry next model on transient capacity/rate-limit or retired model (404) errors
    if (response.status !== 503 && response.status !== 429 && response.status !== 404) {
      throw lastError;
    }
  }

  throw lastError ?? new Error('All Gemini models are currently unavailable.');
}

async function callGeminiText({ apiKey, model, prompt, history = [] }) {
  const contents = [];

  for (const turn of history.slice(-6)) {
    if (!turn || !turn.text) continue;
    contents.push({
      role: turn.role === 'assistant' ? 'model' : 'user',
      parts: [{ text: String(turn.text).slice(0, 2000) }],
    });
  }

  contents.push({
    role: 'user',
    parts: [{ text: String(prompt).slice(0, 4000) }],
  });

  const { data } = await callGeminiWithFallback(apiKey, model, () => ({
    systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] },
    contents,
    generationConfig: {
      temperature: 0.4,
      maxOutputTokens: 600,
    },
  }));

  const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text).filter(Boolean).join('\n');
  if (!text) {
    throw new Error('Empty response from Gemini API.');
  }
  return text;
}

async function callGeminiVisionOcr({ apiKey, model, buffer, mimeType }) {
  const base64 = buffer.toString('base64');
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;

  const prompt = [
    'Transcribe all readable text from this medicine label or prescription image.',
    'Then provide a brief, structured summary with:',
    '- Medicine names (if visible)',
    '- Dosage / strength (if visible)',
    '- Timing / instructions (if visible)',
    'Remind the user to confirm with their pharmacist or doctor.',
  ].join('\n');

  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      contents: [
        {
          role: 'user',
          parts: [
            { text: prompt },
            { inlineData: { mimeType, data: base64 } },
          ],
        },
      ],
      generationConfig: {
        temperature: 0.2,
        maxOutputTokens: 700,
      },
    }),
  });

  if (!response.ok) {
    const errText = await response.text().catch(() => '');
    throw new Error(`Gemini Vision error (${response.status}): ${errText.slice(0, 200)}`);
  }

  const data = await response.json();
  const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text).filter(Boolean).join('\n');
  if (!text) {
    throw new Error('Empty OCR response from Gemini Vision.');
  }
  return text;
}

export function createApp() {
  const app = express();
  const corsOrigin = process.env.CORS_ORIGIN || true;

  app.use(cors({ origin: corsOrigin }));
  app.use(express.json({ limit: '1mb' }));

  app.get('/api/health', (_req, res) => {
    const geminiConfigured = Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim());
    const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash';
    res.json({
      status: 'ok',
      service: 'gopal-web-companion',
      geminiConfigured,
      model: geminiConfigured ? model : null,
      timestamp: new Date().toISOString(),
    });
  });

  app.post('/api/assistant', async (req, res) => {
    const { prompt, history } = req.body || {};
    if (!prompt || typeof prompt !== 'string' || !prompt.trim()) {
      return res.status(400).json({ error: 'Prompt is required.' });
    }

    const apiKey = process.env.GEMINI_API_KEY?.trim();
    const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash';

    if (!apiKey) {
      return res.json({
        mode: 'local',
        reply: buildLocalFallbackReply(prompt),
      });
    }

    try {
      const reply = await callGeminiText({
        apiKey,
        model,
        prompt: prompt.trim(),
        history: Array.isArray(history) ? history : [],
      });
      return res.json({
        mode: 'gemini',
        model,
        reply,
      });
    } catch (error) {
      return res.json({
        mode: 'local-fallback',
        warning: error instanceof Error ? error.message : 'Gemini request failed.',
        reply: buildLocalFallbackReply(prompt),
      });
    }
  });

  app.post('/api/ocr', upload.single('image'), async (req, res) => {
    if (!req.file) {
      return res.status(400).json({ error: 'An image file field named "image" is required.' });
    }

    const apiKey = process.env.GEMINI_API_KEY?.trim();
    const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash';

    if (!apiKey) {
      return res.json({
        mode: 'client-only',
        text: null,
        message: 'Server Gemini Vision is not configured. Using browser-based Tesseract OCR.',
      });
    }

    try {
      const text = await callGeminiVisionOcr({
        apiKey,
        model,
        buffer: req.file.buffer,
        mimeType: req.file.mimetype,
      });
      return res.json({
        mode: 'gemini-vision',
        model,
        text,
      });
    } catch (error) {
      return res.json({
        mode: 'client-only',
        text: null,
        warning: error instanceof Error ? error.message : 'Gemini Vision failed.',
      });
    }
  });

  app.post('/api/transcribe', audioUpload.single('audio'), async (req, res) => {
    if (!req.file) {
      return res.status(400).json({ error: 'An audio file field named "audio" is required.' });
    }

    const apiKey = process.env.GEMINI_API_KEY?.trim();
    const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash';

    if (!apiKey) {
      return res.status(503).json({
        error: 'GEMINI_API_KEY is not configured on the server for fallback audio transcription.',
      });
    }

    try {
      const base64 = req.file.buffer.toString('base64');
      const mimeType = req.file.mimetype.split(';')[0] || 'audio/webm';

      const { data, model: usedModel } = await callGeminiWithFallback(apiKey, model, () => ({
        contents: [
          {
            role: 'user',
            parts: [
              {
                text: 'Transcribe the exact spoken words in this audio clip. Output ONLY the plain transcript text with no quotes or extra commentary.',
              },
              { inlineData: { mimeType, data: base64 } },
            ],
          },
        ],
        generationConfig: { temperature: 0.1, maxOutputTokens: 200 },
      }));

      const transcript = data?.candidates?.[0]?.content?.parts
        ?.map((p) => p.text)
        .filter(Boolean)
        .join(' ')
        .trim();

      return res.json({ transcript: transcript || '', model: usedModel });
    } catch (error) {
      return res.status(502).json({
        error: error instanceof Error ? error.message : 'Audio transcription failed.',
      });
    }
  });

  app.use((err, _req, res, _next) => {
    if (
      err instanceof multer.MulterError ||
      err?.message?.includes('Only image files') ||
      err?.message?.includes('Only audio files')
    ) {
      return res.status(400).json({ error: err.message });
    }
    return res.status(500).json({ error: 'Internal server error.' });
  });

  if (fs.existsSync(distDir)) {
    app.use(express.static(distDir));
    app.get('*', (req, res, next) => {
      if (req.path.startsWith('/api/')) return next();
      return res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  return app;
}
