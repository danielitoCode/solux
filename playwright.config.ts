import { execFileSync } from 'node:child_process';
import { defineConfig, devices } from '@playwright/test';
import { loadEnv } from 'vite';

// Resolve the local Supabase credential set inside the Playwright process.
// This avoids depending on variables exported by a particular terminal or IDE.
const fileEnv = loadEnv('development', process.cwd(), '');
for (const [key, value] of Object.entries(fileEnv)) {
  if (process.env[key] === undefined) process.env[key] = value;
}

let localEnv: string;
try {
  // Windows installs the Supabase CLI as supabase.cmd; CreateProcess cannot
  // launch .cmd files directly, so invoke the shim through cmd.exe.
  localEnv = process.platform === 'win32'
    ? execFileSync(process.env.ComSpec ?? 'cmd.exe', ['/d', '/s', '/c', 'supabase.cmd status -o env'], {
        cwd: process.cwd(),
        encoding: 'utf8',
        stdio: ['ignore', 'pipe', 'pipe']
      })
    : execFileSync('supabase', ['status', '-o', 'env'], {
        cwd: process.cwd(),
        encoding: 'utf8',
        stdio: ['ignore', 'pipe', 'pipe']
      });
} catch (error) {
  const detail = error instanceof Error ? error.message : String(error);
  throw new Error(
    `E2E no pudo obtener credenciales de Supabase local. Inicia el proyecto y verifica que Supabase CLI esté en PATH. Detalle: ${detail}`
  );
}

const localValues: Record<string, string> = {};
for (const line of localEnv.split(/\r?\n/)) {
  const match = line.match(/^(API_URL|ANON_KEY|SERVICE_ROLE_KEY)=(.*)$/);
  if (match) localValues[match[1]] = match[2].trim().replace(/^["']|["']$/g, '');
}

const requiredKeys = ['API_URL', 'ANON_KEY', 'SERVICE_ROLE_KEY'] as const;
const missing = requiredKeys.filter((key) => !localValues[key]);
if (missing.length) {
  throw new Error(
    `E2E: Supabase CLI no devolvió variables requeridas: ${missing.join(', ')}. Ejecuta supabase start y revisa supabase status -o env.`
  );
}

// Supabase CLI is the single source of truth; never mix local and .env credentials.
for (const key of requiredKeys) process.env[key] = localValues[key];

const apiUrl = localValues.API_URL;
const apiHost = new URL(apiUrl).hostname;
if (!['127.0.0.1', 'localhost', '[::1]', '::1'].includes(apiHost)) {
  throw new Error(`E2E bloqueado: API_URL no apunta a Supabase local (${apiHost}).`);
}

process.env.VITE_SUPABASE_URL = apiUrl;
process.env.VITE_SUPABASE_ANON_KEY = localValues.ANON_KEY;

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
    reuseExistingServer: false,
    timeout: 120_000
  }
});
