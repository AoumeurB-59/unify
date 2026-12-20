import { expect, test } from '@playwright/test';

test('affiche la page d’accueil du socle', async ({ page }) => {
  await page.goto('/');

  await expect(page.getByRole('heading', { level: 1, name: 'Gestion associative' })).toBeVisible();
});
