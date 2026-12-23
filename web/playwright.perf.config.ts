import { defineConfig, devices } from '@playwright/test';

/**
 * Configuration Playwright de la mesure de performance d'affichage du tableau de bord sur la pile
 * Docker Compose réelle, après le seed de performance et l'échauffement k6.
 */
export default defineConfig({
  testDir: './e2e/perf',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  forbidOnly: process.env.CI !== undefined,
  reporter: process.env.CI === undefined ? 'list' : 'github',
  timeout: 120_000,
  expect: { timeout: 30_000 },
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
