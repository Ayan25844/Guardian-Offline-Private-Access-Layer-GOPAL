import 'dotenv/config';
import { createApp } from './app.js';

const PORT = Number(process.env.PORT) || 3001;
const app = createApp();

app.listen(PORT, () => {
  const hasGemini = Boolean(process.env.GEMINI_API_KEY?.trim());
  console.log(
    `[GOPAL Web Companion API] Listening on http://localhost:${PORT} (Gemini: ${hasGemini ? 'enabled' : 'local-fallback'})`
  );
});
