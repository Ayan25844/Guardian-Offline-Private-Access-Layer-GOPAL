declare module 'supertest';
declare module '../server/app.js' {
  import type { Express } from 'express';
  export function createApp(): Express;
}
