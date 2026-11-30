// @vitest-environment node
import { describe, expect, it } from 'vitest';
import request from 'supertest';
// @ts-expect-error untyped JS server module
import { createApp } from '../server/app.js';

describe('Express Companion Backend', () => {
  const app = createApp();

  it('GET /api/health returns ok status', async () => {
    const res = await request(app).get('/api/health');
    expect(res.status).toBe(200);
    expect(res.body.status).toBe('ok');
    expect(res.body.service).toBe('gopal-web-companion');
  });

  it('POST /api/assistant validates prompt and returns local fallback without API key', async () => {
    const bad = await request(app).post('/api/assistant').send({});
    expect(bad.status).toBe(400);

    const oldKey = process.env.GEMINI_API_KEY;
    delete process.env.GEMINI_API_KEY;
    const res = await request(app)
      .post('/api/assistant')
      .send({ prompt: 'How do I add a medicine reminder?' });
    if (oldKey) process.env.GEMINI_API_KEY = oldKey;

    expect(res.status).toBe(200);
    expect(res.body.mode).toBe('local');
    expect(res.body.reply).toContain('Reminders');
  });

  it('POST /api/ocr requires image and returns client-only mode without API key', async () => {
    const bad = await request(app).post('/api/ocr');
    expect(bad.status).toBe(400);

    const oldKey = process.env.GEMINI_API_KEY;
    delete process.env.GEMINI_API_KEY;
    const res = await request(app)
      .post('/api/ocr')
      .attach('image', Buffer.from([137, 80, 78, 71]), {
        filename: 'test.png',
        contentType: 'image/png',
      });
    if (oldKey) process.env.GEMINI_API_KEY = oldKey;

    expect(res.status).toBe(200);
    expect(res.body.mode).toBe('client-only');
  });

  it('POST /api/transcribe validates audio and returns 503 when GEMINI_API_KEY is unset', async () => {
    const bad = await request(app).post('/api/transcribe');
    expect(bad.status).toBe(400);

    const oldKey = process.env.GEMINI_API_KEY;
    delete process.env.GEMINI_API_KEY;
    const res = await request(app)
      .post('/api/transcribe')
      .attach('audio', Buffer.from([1, 2, 3, 4]), {
        filename: 'cmd.webm',
        contentType: 'audio/webm',
      });
    if (oldKey) process.env.GEMINI_API_KEY = oldKey;

    expect(res.status).toBe(503);
  });
});
