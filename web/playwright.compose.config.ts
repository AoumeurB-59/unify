import { defineConfig, devices } from '@playwright/test';

/**
 * Configuration Playwright du parcours E2E sur la pile Docker Compose réelle
 * (Keycloak + Mailpit + backend + worker + web). La pile est préparée par
 * `npm run test:e2e:compose` ; aucun serveur n'est lancé par Playwright.
 */
export default defineConfig({
  testDir: './e2e/compose',
  fullyParallel: false,
  workers: 1,
  // Parcours sérial sur un état de pile fraîche : pas de relance automatique.
  retries: 0,
  forbidOnly: process.env.CI !== undefined,
  reporter: process.env.CI === undefined ? 'list' : 'github',
  timeout: 300_000,
  expect: { timeout: 20_000 },
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
