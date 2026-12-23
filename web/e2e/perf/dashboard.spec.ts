import { expect, test, type Page } from '@playwright/test';

const WEB_URL = process.env.WEB_URL ?? 'http://localhost:5173';
const MEMBER_EMAIL = process.env.PERF_MEMBER_EMAIL ?? 'perf.eleve@example.test';
const PASSWORD = process.env.PERF_PASSWORD ?? 'Phrase-de-passe-Unify-2026!';
const THRESHOLD_MS = 2000;
const MEASURES = 3;

async function prepareAnonymousSession(page: Page): Promise<void> {
  await page.context().clearCookies();
  await page.goto(WEB_URL);
  await page.evaluate(() => {
    window.sessionStorage.clear();
  });
  await page.reload();
  await expect(page.getByRole('button', { name: 'Se connecter' })).toBeVisible();
}

async function measureDashboardDisplay(page: Page): Promise<number> {
  await prepareAnonymousSession(page);
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await page.waitForURL((url) => url.port === '8180', { timeout: 30_000 });
  await expect(page.locator('#username')).toBeVisible();
  await page.fill('#username', MEMBER_EMAIL);
  await page.fill('#password', PASSWORD);

  const startedAt = Date.now();
  await page.click('#kc-login');
  await expect(page.getByRole('heading', { name: 'Tableau de bord', level: 2 })).toBeVisible();
  return Date.now() - startedAt;
}

test('affiche le tableau de bord en moins de 2 s (ADR 0026)', async ({ page }) => {
  const timings: number[] = [];
  for (let attempt = 1; attempt <= MEASURES; attempt += 1) {
    const elapsed = await measureDashboardDisplay(page);
    timings.push(elapsed);
    console.log(`Affichage du tableau de bord (essai ${String(attempt)}) : ${String(elapsed)} ms`);
  }

  const sorted = [...timings].sort((left, right) => left - right);
  const median = sorted[Math.floor(sorted.length / 2)] ?? Number.POSITIVE_INFINITY;
  expect(
    median,
    `Mesures d'affichage (ms) : ${timings.join(', ')} — médiane ${String(median)} ms`,
  ).toBeLessThan(THRESHOLD_MS);
});
