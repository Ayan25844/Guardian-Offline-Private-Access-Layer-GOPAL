# GOPAL Web Companion

An independent, globally accessible browser-based companion to the primary **GOPAL** Android application. Built with React, TypeScript, Vite, IndexedDB, and an optional Express + Gemini backend, contained entirely inside `web/`.

## Independence & Privacy

- **Zero Android Dependencies:** Runs completely standalone in any modern browser without requiring the GOPAL Android app to be installed or running.
- **Local-First Storage:** Contacts and Reminders are stored solely in your browser's **IndexedDB** (`gopal-web-companion`).
- **Server-Side Keys:** If `GEMINI_API_KEY` is configured, it stays strictly on the Express backend (`web/server/`), never exposed to the browser. Without a key, the app seamlessly runs in **Offline / Local Mode** with browser-based Tesseract OCR.
- **Reserved Android Section:** Includes the *"Get GOPAL for Android"* section displaying *"Android app download coming soon."* with no APK hosted.

## Features

1. **Assistant Dashboard** — Text input + optional user-initiated Web Speech API voice input and text-to-speech playback, backed by `/api/assistant` (Gemini when configured, local fallback otherwise).
2. **Local Contacts (IndexedDB)** — Add, search, pin priority contacts, delete, and trigger Call / WhatsApp / Email actions.
3. **Reminders (IndexedDB)** — Schedule medicine, appointment, or everyday task reminders with repeat options and browser `Notification` alerts.
4. **Medicine & Prescription OCR** — Upload or capture a photo; uses optional server-side Gemini Vision when configured or offline-capable browser Tesseract OCR, with one-click *"Create Medicine Reminder"*.
5. **Quick Actions** — Direct external links for Phone (`tel:`), WhatsApp (`https://wa.me/`), Google Maps (`search/?api=1&query=`), and Email (`mailto:`).
6. **PWA & Offline Support** — Web App Manifest, Service Worker caching, install prompt support, and `/offline.html` fallback.
7. **Accessibility & Privacy Settings** — Large Text mode, High Contrast theme, JSON backup export, and Clear All Local Data.

## Quick Start (Local Development)

All commands run from the `web/` directory:

```bash
cd web
cp .env.example .env
npm install
npm run dev
```

- Frontend (Vite): `http://localhost:5173`
- Backend API (Express): `http://localhost:3001` (proxied at `/api/*`)

## Production Build & Run

```bash
cd web
npm run build
npm start
```

The Express server serves both `/api/*` and the built `dist/` frontend on `http://localhost:3001`.

## Docker & Docker Compose

```bash
cd web
cp .env.example .env
docker compose up --build
```

Then open `http://localhost:3001`.

## Testing & Type-Checking

```bash
cd web
npm run lint
npm test
```
