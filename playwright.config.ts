import { defineConfig, devices } from '@playwright/test';
import { loadEnv } from 'vite';

// Playwright and Vite must use the same local Supabase project.
// Load .env first, then override any remote VITE_* values with Supabase CLI credentials.
const fileEnv = loadEnv('development', process.cwd(), '');
for (const [key, value] of Object.entries(fileEnv)) {
  if (process.env[key] === undefined) process.env[key] = value;
}

const apiUrl = process.env.API_URL;
const anonKey = process.env.ANON_KEY;
const serviceRoleKey = process.env.SERVICE_ROLE_KEY;

if (!apiUrl || !anonKey || !serviceRoleKey) {
  throw new Error(
    'E2E requiere API_URL, ANON_KEY y SERVICE_ROLE_KEY del mismo proyecto Supabase local. Ejecuta supabase status -o env y exporta las tres variables.'
  );
}

const apiHost = new URL(apiUrl).hostname;
if (!['127.0.0.1', 'localhost', '[::1]', '::1'].includes(apiHost)) {
  throw new Error(`E2E bloqueado: API_URL debe apuntar a Supabase local, no a ${apiHost}.`);
}

// Vite client (browser) and Node tests now share one coherent local credential set.
process.env.VITE_SUPABASE_URL = apiUrl;
process.env.VITE_SUPABASE_ANON_KEY = anonKey;

const baseURL = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:4173';

export default defineConfig({
  testDir: './e2e/web',
  fullyParallel: false,
  workers: 1,
  forbidOnly: Boolean(process.env.CI),
  retries: 0,
  reporter: [['list'], ['html', { outputFolder: 'artifacts/playwright-report', open: 'never' }]],
  outputDir: 'artifacts/playwright-results',
  use: {
    baseURL,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure'
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: process.env.E2E_BASE_URL ? undefined : {
    command: 'npm run dev -- --host 127.0.0.1 --port 4173 --strictPort',
    url: baseURL,
    // Never reuse a Vite process started with stale/remote Supabase credentials.
    reuseExistingServer: false,
    timeout: 120_000
  }
});
